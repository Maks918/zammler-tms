package kz.tms.order;

import kz.tms.auth.AuthUser;
import kz.tms.client.Client;
import kz.tms.client.ClientRepository;
import kz.tms.common.ApiError;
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
import java.util.UUID;

/** Everything that creates or changes an order. Rights and rules are checked here, not in the UI. */
@Service
public class OrderService {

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
        // PostgreSQL keeps microseconds: the answer must equal what is read later
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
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

    /** Someone else's order is "not found": a client must not learn that it exists. */
    @Transactional(readOnly = true)
    public OrderDetails get(AuthUser actor, Long id) {
        requireClientOrDispatcher(actor);
        return orders.findById(id)
                .filter(order -> actor.role() == Role.DISPATCHER
                        || order.getClient().getId().equals(actor.clientId()))
                .map(this::details)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        new ApiError("NOT_FOUND", "Заказ не найден")));
    }

    private OrderDetails details(Order order) {
        return OrderDetails.of(order, history.findByOrderIdOrderById(order.getId()));
    }

    private static void requireClientOrDispatcher(AuthUser actor) {
        if (actor.role() != Role.CLIENT && actor.role() != Role.DISPATCHER) {
            throw new AccessDeniedException("Only a client or a dispatcher works with this section");
        }
    }
}
