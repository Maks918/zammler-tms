package kz.tms.order;

import kz.tms.auth.AuthUser;
import kz.tms.client.Client;
import kz.tms.client.ClientRepository;
import kz.tms.common.AlmatyTime;
import kz.tms.common.ApiError;
import kz.tms.common.ApiError.FieldError;
import kz.tms.common.ApiException;
import kz.tms.common.PageResponse;
import kz.tms.history.OrderStatusHistory;
import kz.tms.history.OrderStatusHistoryRepository;
import kz.tms.user.Role;
import kz.tms.user.User;
import kz.tms.user.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Everything that creates or changes an order. Rights and rules are checked here, not in the UI. */
@Service
public class OrderService {

    /** After this many failed attempts the order can only be returned. */
    static final int MAX_DELIVERY_ATTEMPTS = 3;
    /** History reason of a row that does not change the status. */
    static final String CODE_ATTEMPTS_RESET = "CODE_ATTEMPTS_RESET";
    private static final int MAX_COMMENT = 1000;

    private final OrderRepository orders;
    private final OrderStatusHistoryRepository history;
    private final ClientRepository clients;
    private final UserRepository users;
    private final NewOrderValidator newOrderValidator;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public OrderService(OrderRepository orders, OrderStatusHistoryRepository history, ClientRepository clients,
                        UserRepository users, NewOrderValidator newOrderValidator, Clock clock) {
        this.orders = orders;
        this.history = history;
        this.clients = clients;
        this.users = users;
        this.newOrderValidator = newOrderValidator;
        this.clock = clock;
    }

    @Transactional
    public OrderDetails create(AuthUser actor, CreateOrderRequest request) {
        requireClientOrDispatcher(actor);
        Long clientId = actor.role() == Role.CLIENT ? actor.clientId() : request.clientId();
        Client client = clientId == null ? null : clients.findById(clientId).orElse(null);
        Order order = newOrderValidator.toOrder(request, client);

        User creator = users.getReferenceById(actor.id());
        Instant now = now();
        order.setNumber("TMS-%06d".formatted(orders.nextNumberValue()));
        order.setCreatedBy(creator);
        order.setStatus(OrderStatus.CREATED);
        order.setDeliveryCode("%04d".formatted(random.nextInt(10_000)));
        order.setTrackingToken(UUID.randomUUID());
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        orders.save(order);
        history.save(new OrderStatusHistory(order, null, OrderStatus.CREATED, creator, now, null, null, null));
        return details(order);
    }

    /** A client gets only the orders of its company, whatever clientId is in the filter. */
    @Transactional(readOnly = true)
    public PageResponse<OrderListItem> list(AuthUser actor, OrderFilter filter, int page, int size) {
        requireClientOrDispatcher(actor);
        OrderFilter visible = actor.role() == Role.CLIENT ? filter.withClientId(actor.clientId()) : filter;
        var newestFirst = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        return PageResponse.of(orders.findAll(visible.toSpecification(), newestFirst).map(OrderListItem::of));
    }

    @Transactional(readOnly = true)
    public OrderDetails get(AuthUser actor, Long id) {
        requireClientOrDispatcher(actor);
        return details(findVisible(actor, id));
    }

    /** Assigns a courier to a new order or replaces the courier until the order is picked up. */
    @Transactional
    public OrderDetails assign(AuthUser actor, Long id, OrderActionRequest.Assign request) {
        requireDispatcher(actor);
        Order order = findForAction(actor, id, request.version(), OrderStatus.CREATED, OrderStatus.ASSIGNED);
        List<FieldError> errors = new ArrayList<>();
        User courier = activeCourier(request.courierId(), errors);
        if (courier != null && order.getStatus() == OrderStatus.ASSIGNED
                && courier.getId().equals(order.getCourier().getId())) {
            errors.add(new FieldError("courierId", "Этот курьер уже назначен"));
        }
        failIfAny(errors);

        order.setCourier(courier);
        return changeStatus(actor, order, OrderStatus.ASSIGNED, courier, null, null);
    }

    @Transactional
    public OrderDetails unassign(AuthUser actor, Long id, OrderActionRequest.Plain request) {
        requireDispatcher(actor);
        Order order = findForAction(actor, id, request.version(), OrderStatus.ASSIGNED);
        User removed = order.getCourier();
        order.setCourier(null);
        return changeStatus(actor, order, OrderStatus.CREATED, removed, null, null);
    }

    /** A client may cancel only until a courier is assigned, a dispatcher until the order is picked up. */
    @Transactional
    public OrderDetails cancel(AuthUser actor, Long id, OrderActionRequest.Cancel request) {
        requireClientOrDispatcher(actor);
        Order order = actor.role() == Role.CLIENT
                ? findForAction(actor, id, request.version(), OrderStatus.CREATED)
                : findForAction(actor, id, request.version(), OrderStatus.CREATED, OrderStatus.ASSIGNED);

        List<FieldError> errors = new ArrayList<>();
        String comment = request.comment() == null || request.comment().isBlank() ? null : request.comment().strip();
        if (request.reason() == null) {
            errors.add(new FieldError("reason", "Укажите причину отмены"));
        }
        if (request.reason() == CancelReason.OTHER && comment == null) {
            errors.add(new FieldError("comment", "Опишите причину в комментарии"));
        }
        if (comment != null && comment.codePointCount(0, comment.length()) > MAX_COMMENT) {
            errors.add(new FieldError("comment", "Не больше %d символов".formatted(MAX_COMMENT)));
        }
        failIfAny(errors);

        return changeStatus(actor, order, OrderStatus.CANCELLED, order.getCourier(), request.reason().name(), comment);
    }

    /** One more delivery attempt. The window and the counter of wrong codes stay as they are. */
    @Transactional
    public OrderDetails retry(AuthUser actor, Long id, OrderActionRequest.Retry request) {
        requireDispatcher(actor);
        Order order = findForAction(actor, id, request.version(), OrderStatus.DELIVERY_FAILED);
        if (order.getAttemptCount() >= MAX_DELIVERY_ATTEMPTS) {
            throw new ApiException(HttpStatus.CONFLICT, "ATTEMPTS_EXHAUSTED",
                    "Попытки доставки исчерпаны, заказ можно только вернуть отправителю");
        }
        List<FieldError> errors = new ArrayList<>();
        User courier = activeCourier(request.courierId(), errors);
        if (request.deliveryDate() == null) {
            errors.add(new FieldError("deliveryDate", "Укажите дату доставки"));
        } else if (request.deliveryDate().isBefore(AlmatyTime.today(clock))) {
            errors.add(new FieldError("deliveryDate", "Дата доставки не может быть раньше сегодняшней"));
        }
        failIfAny(errors);

        order.setCourier(courier);
        order.setDeliveryDate(request.deliveryDate());
        return changeStatus(actor, order, OrderStatus.ASSIGNED, courier, null, null);
    }

    /** The courier who has the order takes it back to the sender. */
    @Transactional
    public OrderDetails startReturn(AuthUser actor, Long id, OrderActionRequest.Plain request) {
        requireDispatcher(actor);
        Order order = findForAction(actor, id, request.version(), OrderStatus.DELIVERY_FAILED);
        return changeStatus(actor, order, OrderStatus.RETURNING, order.getCourier(), null, null);
    }

    /** The status stays the same, but history shows who unlocked the code and when. */
    @Transactional
    public OrderDetails resetCodeAttempts(AuthUser actor, Long id, OrderActionRequest.Plain request) {
        requireDispatcher(actor);
        Order order = findForAction(actor, id, request.version(), OrderStatus.PICKED_UP);
        order.setCodeAttempts(0);
        return changeStatus(actor, order, OrderStatus.PICKED_UP, order.getCourier(), CODE_ATTEMPTS_RESET, null);
    }

    /** Finds an order the actor may see and checks that it is unchanged and in one of the given statuses. */
    private Order findForAction(AuthUser actor, Long id, Integer version, OrderStatus... allowed) {
        Order order = findVisible(actor, id);
        if (version == null) {
            throw ApiException.invalidField("version", "Не указана версия заказа");
        }
        if (version != order.getVersion()) {
            throw new ApiException(HttpStatus.CONFLICT, ApiError.ORDER_CHANGED);
        }
        if (!List.of(allowed).contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_TRANSITION",
                    "Действие недоступно: заказ в статусе «%s»".formatted(order.getStatus().label()));
        }
        return order;
    }

    /** Saves the order and the history row. `courier` is the one the transition is about. */
    private OrderDetails changeStatus(AuthUser actor, Order order, OrderStatus to, User courier,
                                      String reason, String comment) {
        OrderStatus from = order.getStatus();
        Instant now = now();
        order.setStatus(to);
        order.setUpdatedAt(now);
        // Flush now: a parallel change fails here, and the answer contains the new version
        orders.saveAndFlush(order);
        history.save(new OrderStatusHistory(order, from, to, users.getReferenceById(actor.id()), now,
                reason, comment, courier));
        return details(order);
    }

    private User activeCourier(Long courierId, List<FieldError> errors) {
        User courier = courierId == null ? null : users.findById(courierId)
                .filter(user -> user.isActive() && user.getRole() == Role.COURIER)
                .orElse(null);
        if (courier == null) {
            errors.add(new FieldError("courierId", "Выберите активного курьера"));
        }
        return courier;
    }

    /** Someone else's order is "not found": a client must not learn that it exists. */
    private Order findVisible(AuthUser actor, Long id) {
        return orders.findById(id)
                .filter(order -> actor.role() == Role.DISPATCHER
                        || order.getClient().getId().equals(actor.clientId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        new ApiError("NOT_FOUND", "Заказ не найден")));
    }

    private OrderDetails details(Order order) {
        return OrderDetails.of(order, history.findByOrderIdOrderById(order.getId()));
    }

    /** PostgreSQL keeps microseconds: the answer must equal what is read later. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static void failIfAny(List<FieldError> errors) {
        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ApiError.validation(errors));
        }
    }

    private static void requireClientOrDispatcher(AuthUser actor) {
        if (actor.role() != Role.CLIENT && actor.role() != Role.DISPATCHER) {
            throw new AccessDeniedException("Only a client or a dispatcher works with this section");
        }
    }

    private static void requireDispatcher(AuthUser actor) {
        if (actor.role() != Role.DISPATCHER) {
            throw new AccessDeniedException("Only a dispatcher may do this");
        }
    }
}
