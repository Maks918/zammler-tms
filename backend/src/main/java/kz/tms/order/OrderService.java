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
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** Everything that creates or changes an order. Rights and rules are checked here, not in the UI. */
@Service
public class OrderService {

    /** After this many failed attempts the order can only be returned. */
    static final int MAX_DELIVERY_ATTEMPTS = 3;
    /** After this many wrong codes delivery is locked until a dispatcher resets the counter. */
    static final int MAX_CODE_ATTEMPTS = 5;
    /** History reason of a row that does not change the status. */
    static final String CODE_ATTEMPTS_RESET = "CODE_ATTEMPTS_RESET";
    private static final int MAX_COMMENT = 1000;
    private static final Pattern DELIVERY_CODE = Pattern.compile("[0-9]{4}");
    /** Statuses in which the courier still has something to do. */
    private static final Set<OrderStatus> COURIER_UNFINISHED =
            EnumSet.of(OrderStatus.ASSIGNED, OrderStatus.PICKED_UP, OrderStatus.RETURNING);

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
        changeStatus(actor, order, OrderStatus.ASSIGNED, courier, null, null);
        return details(order);
    }

    @Transactional
    public OrderDetails unassign(AuthUser actor, Long id, OrderActionRequest.Plain request) {
        requireDispatcher(actor);
        Order order = findForAction(actor, id, request.version(), OrderStatus.ASSIGNED);
        User removed = order.getCourier();
        order.setCourier(null);
        changeStatus(actor, order, OrderStatus.CREATED, removed, null, null);
        return details(order);
    }

    /** A client may cancel only until a courier is assigned, a dispatcher until the order is picked up. */
    @Transactional
    public OrderDetails cancel(AuthUser actor, Long id, OrderActionRequest.Cancel request) {
        requireClientOrDispatcher(actor);
        Order order = actor.role() == Role.CLIENT
                ? findForAction(actor, id, request.version(), OrderStatus.CREATED)
                : findForAction(actor, id, request.version(), OrderStatus.CREATED, OrderStatus.ASSIGNED);

        List<FieldError> errors = new ArrayList<>();
        if (request.reason() == null) {
            errors.add(new FieldError("reason", "Укажите причину отмены"));
        }
        String comment = comment(request.comment(), request.reason() == CancelReason.OTHER, errors);
        failIfAny(errors);

        changeStatus(actor, order, OrderStatus.CANCELLED, order.getCourier(), request.reason().name(), comment);
        return details(order);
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
        changeStatus(actor, order, OrderStatus.ASSIGNED, courier, null, null);
        return details(order);
    }

    /** The courier who has the order takes it back to the sender. */
    @Transactional
    public OrderDetails startReturn(AuthUser actor, Long id, OrderActionRequest.Plain request) {
        requireDispatcher(actor);
        Order order = findForAction(actor, id, request.version(), OrderStatus.DELIVERY_FAILED);
        changeStatus(actor, order, OrderStatus.RETURNING, order.getCourier(), null, null);
        return details(order);
    }

    /** The status stays the same, but history shows who unlocked the code and when. */
    @Transactional
    public OrderDetails resetCodeAttempts(AuthUser actor, Long id, OrderActionRequest.Plain request) {
        requireDispatcher(actor);
        Order order = findForAction(actor, id, request.version(), OrderStatus.PICKED_UP);
        order.setCodeAttempts(0);
        changeStatus(actor, order, OrderStatus.PICKED_UP, order.getCourier(), CODE_ATTEMPTS_RESET, null);
        return details(order);
    }

    /** Without an actor: whoever has the link may see the order. */
    @Transactional(readOnly = true)
    public TrackedOrder track(String token) {
        UUID uuid;
        try {
            uuid = UUID.fromString(token);
        } catch (IllegalArgumentException e) {
            throw notFound();
        }
        Order order = orders.findByTrackingToken(uuid).orElseThrow(OrderService::notFound);
        return TrackedOrder.of(order, history.findByOrderIdOrderById(order.getId()));
    }

    /** For today also shows unfinished orders of earlier days: otherwise nobody would close them. */
    @Transactional(readOnly = true)
    public List<CourierOrder> listForCourier(AuthUser actor, LocalDate date) {
        requireCourier(actor);
        LocalDate today = AlmatyTime.today(clock);
        LocalDate shown = date == null ? today : date;
        return orders.findForCourier(actor.id(), shown, shown.equals(today), COURIER_UNFINISHED).stream()
                .map(CourierOrder::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public CourierOrder getForCourier(AuthUser actor, Long id) {
        requireCourier(actor);
        return CourierOrder.of(findVisible(actor, id));
    }

    @Transactional
    public CourierOrder pickup(AuthUser actor, Long id, OrderActionRequest.Plain request) {
        requireCourier(actor);
        Order order = findForAction(actor, id, request.version(), OrderStatus.ASSIGNED);
        changeStatus(actor, order, OrderStatus.PICKED_UP, order.getCourier(), null, null);
        return CourierOrder.of(order);
    }

    /** A wrong code fails the request, but the transaction is committed: the attempt must be counted. */
    @Transactional(noRollbackFor = WrongCodeException.class)
    public CourierOrder deliver(AuthUser actor, Long id, OrderActionRequest.Deliver request) {
        requireCourier(actor);
        Order order = visible(actor, orders.findByIdForUpdate(id));
        checkAction(order, request.version(), OrderStatus.PICKED_UP);
        if (order.getCodeAttempts() >= MAX_CODE_ATTEMPTS) {
            throw WrongCodeException.locked();
        }
        String code = request.code() == null ? "" : request.code().strip();
        if (!DELIVERY_CODE.matcher(code).matches()) {
            throw ApiException.invalidField("code", "Введите 4 цифры кода");
        }
        if (!code.equals(order.getDeliveryCode())) {
            orders.incrementCodeAttempts(id);
            int left = MAX_CODE_ATTEMPTS - order.getCodeAttempts() - 1;
            throw left > 0 ? WrongCodeException.attemptsLeft(left) : WrongCodeException.locked();
        }
        changeStatus(actor, order, OrderStatus.DELIVERED, order.getCourier(), null, null);
        return CourierOrder.of(order);
    }

    @Transactional
    public CourierOrder fail(AuthUser actor, Long id, OrderActionRequest.Fail request) {
        requireCourier(actor);
        Order order = findForAction(actor, id, request.version(), OrderStatus.PICKED_UP);
        List<FieldError> errors = new ArrayList<>();
        if (request.reason() == null) {
            errors.add(new FieldError("reason", "Укажите причину"));
        }
        String comment = comment(request.comment(), request.reason() == FailReason.OTHER, errors);
        failIfAny(errors);

        order.setAttemptCount(order.getAttemptCount() + 1);
        changeStatus(actor, order, OrderStatus.DELIVERY_FAILED, order.getCourier(), request.reason().name(), comment);
        return CourierOrder.of(order);
    }

    @Transactional
    public CourierOrder returned(AuthUser actor, Long id, OrderActionRequest.Plain request) {
        requireCourier(actor);
        Order order = findForAction(actor, id, request.version(), OrderStatus.RETURNING);
        changeStatus(actor, order, OrderStatus.RETURNED, order.getCourier(), null, null);
        return CourierOrder.of(order);
    }

    private Order findForAction(AuthUser actor, Long id, Integer version, OrderStatus... allowed) {
        Order order = findVisible(actor, id);
        checkAction(order, version, allowed);
        return order;
    }

    /** The order must be the one the user saw and be in one of the given statuses. */
    private static void checkAction(Order order, Integer version, OrderStatus... allowed) {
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
    }

    /** Saves the order and the history row. `courier` is the one the transition is about. */
    private void changeStatus(AuthUser actor, Order order, OrderStatus to, User courier,
                              String reason, String comment) {
        OrderStatus from = order.getStatus();
        Instant now = now();
        order.setStatus(to);
        order.setUpdatedAt(now);
        if (to == OrderStatus.DELIVERED) {
            order.setDeliveredAt(now);
        }
        // Flush now: a parallel change fails here, and the answer contains the new version
        orders.saveAndFlush(order);
        history.save(new OrderStatusHistory(order, from, to, users.getReferenceById(actor.id()), now,
                reason, comment, courier));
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

    private Order findVisible(AuthUser actor, Long id) {
        return visible(actor, orders.findById(id));
    }

    /** Someone else's order is "not found": the user must not learn that it exists. */
    private static Order visible(AuthUser actor, Optional<Order> found) {
        return found
                .filter(order -> switch (actor.role()) {
                    case DISPATCHER -> true;
                    case CLIENT -> order.getClient().getId().equals(actor.clientId());
                    case COURIER -> order.getCourier() != null && order.getCourier().getId().equals(actor.id());
                    case ADMIN -> false;
                })
                .orElseThrow(OrderService::notFound);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, new ApiError("NOT_FOUND", "Заказ не найден"));
    }

    private OrderDetails details(Order order) {
        return OrderDetails.of(order, history.findByOrderIdOrderById(order.getId()));
    }

    /** PostgreSQL keeps microseconds: the answer must equal what is read later. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static String comment(String value, boolean required, List<FieldError> errors) {
        if (value == null || value.isBlank()) {
            if (required) {
                errors.add(new FieldError("comment", "Опишите причину в комментарии"));
            }
            return null;
        }
        String comment = value.strip();
        if (comment.codePointCount(0, comment.length()) > MAX_COMMENT) {
            errors.add(new FieldError("comment", "Не больше %d символов".formatted(MAX_COMMENT)));
        }
        return comment;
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

    private static void requireCourier(AuthUser actor) {
        if (actor.role() != Role.COURIER) {
            throw new AccessDeniedException("Only a courier may do this");
        }
    }

    private static void requireDispatcher(AuthUser actor) {
        if (actor.role() != Role.DISPATCHER) {
            throw new AccessDeniedException("Only a dispatcher may do this");
        }
    }
}
