package kz.tms;

import jakarta.persistence.EntityManager;
import kz.tms.client.Client;
import kz.tms.client.ClientRepository;
import kz.tms.history.OrderStatusHistory;
import kz.tms.history.OrderStatusHistoryRepository;
import kz.tms.order.Order;
import kz.tms.order.OrderRepository;
import kz.tms.order.OrderStatus;
import kz.tms.user.Role;
import kz.tms.user.User;
import kz.tms.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V1 applies to a real PostgreSQL 16, matches the entities (ddl-auto=validate) and enforces its constraints. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class SchemaTest {

    static final Instant NOW = Instant.parse("2026-12-30T05:00:00Z");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    ClientRepository clients;
    @Autowired
    UserRepository users;
    @Autowired
    OrderRepository orders;
    @Autowired
    OrderStatusHistoryRepository history;
    @Autowired
    EntityManager em;
    @Autowired
    JdbcTemplate jdbc;

    Client shop;
    User shopUser;
    User courier;

    @BeforeEach
    void setUp() {
        shop = clients.saveAndFlush(client("Магазин Алма"));
        shopUser = users.saveAndFlush(user("shop@tms.local", Role.CLIENT, shop));
        courier = users.saveAndFlush(user("courier@tms.local", Role.COURIER, null));
    }

    @Test
    void migrationIsApplied() {
        assertThat(jdbc.queryForObject(
                "select success from flyway_schema_history where version = '1'", Boolean.class)).isTrue();
    }

    @Test
    void clientAndUserAreSavedAndRead() {
        em.clear();

        User found = users.findById(shopUser.getId()).orElseThrow();
        assertThat(found.getEmail()).isEqualTo("shop@tms.local");
        assertThat(found.getPasswordHash()).isEqualTo("hash");
        assertThat(found.getFullName()).isEqualTo("Тест");
        assertThat(found.getPhone()).isEqualTo("+77000000001");
        assertThat(found.getRole()).isEqualTo(Role.CLIENT);
        assertThat(found.isActive()).isTrue();
        assertThat(found.getCreatedAt()).isEqualTo(NOW);
        assertThat(found.getClient().getName()).isEqualTo("Магазин Алма");
        assertThat(found.getClient().getContactPhone()).isEqualTo("+77000000002");
        assertThat(found.getClient().getDefaultPickupAddress()).isEqualTo("пр. Абая, 10");
        assertThat(found.getClient().getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void orderIsSavedAndRead() {
        Order order = order("TMS-000001");
        order.setCourier(courier);
        order.setStatus(OrderStatus.DELIVERED);
        order.setWeightKg(new BigDecimal("1.25"));
        order.setComment("Позвонить за час");
        order.setDeliveredAt(NOW);
        orders.saveAndFlush(order);
        em.clear();

        Order found = orders.findById(order.getId()).orElseThrow();
        assertThat(found).usingRecursiveComparison()
                .ignoringFields("client", "createdBy", "courier")
                .isEqualTo(order);
        assertThat(found.getClient().getId()).isEqualTo(shop.getId());
        assertThat(found.getCreatedBy().getId()).isEqualTo(shopUser.getId());
        assertThat(found.getCourier().getId()).isEqualTo(courier.getId());
    }

    /** The window is local time: hibernate.jdbc.time_zone=UTC must not shift it on a JVM in another zone. */
    @Test
    void dateAndWindowAreStoredWithoutZoneShift() {
        Order order = orders.saveAndFlush(order("TMS-000001"));

        assertThat(jdbc.queryForObject(
                "select delivery_date || ' ' || window_from || ' ' || window_to from orders where id = ?",
                String.class, order.getId())).isEqualTo("2026-12-30 10:00:00 12:30:00");
    }

    @Test
    void historyIsSavedAndRead() {
        Order order = orders.saveAndFlush(order("TMS-000001"));
        var created = history.saveAndFlush(new OrderStatusHistory(
                order, null, OrderStatus.CREATED, shopUser, NOW, null, null, null));
        var failed = history.saveAndFlush(new OrderStatusHistory(
                order, OrderStatus.PICKED_UP, OrderStatus.DELIVERY_FAILED, courier, NOW,
                "NOT_HOME", "Никто не открыл", courier));
        em.clear();

        assertThat(history.findById(created.getId()).orElseThrow().getFromStatus()).isNull();
        var found = history.findById(failed.getId()).orElseThrow();
        assertThat(found.getOrder().getId()).isEqualTo(order.getId());
        assertThat(found.getFromStatus()).isEqualTo(OrderStatus.PICKED_UP);
        assertThat(found.getToStatus()).isEqualTo(OrderStatus.DELIVERY_FAILED);
        assertThat(found.getChangedBy().getId()).isEqualTo(courier.getId());
        assertThat(found.getChangedAt()).isEqualTo(NOW);
        assertThat(found.getReason()).isEqualTo("NOT_HOME");
        assertThat(found.getComment()).isEqualTo("Никто не открыл");
        assertThat(found.getCourier().getId()).isEqualTo(courier.getId());
    }

    @ParameterizedTest
    @EnumSource(OrderStatus.class)
    void everyStatusIsAcceptedByTheDatabase(OrderStatus status) {
        Order order = order("TMS-000001");
        order.setStatus(status);
        orders.saveAndFlush(order);
        history.saveAndFlush(new OrderStatusHistory(order, status, status, shopUser, NOW, null, null, null));
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void everyRoleIsAcceptedByTheDatabase(Role role) {
        users.saveAndFlush(user("new@tms.local", role, role == Role.CLIENT ? shop : null));
    }

    @Test
    void versionGrowsAndStaleUpdateIsRejected() {
        Order stale = orders.saveAndFlush(order("TMS-000001"));
        int initial = stale.getVersion();
        em.clear();

        Order fresh = orders.findById(stale.getId()).orElseThrow();
        fresh.setStatus(OrderStatus.CANCELLED);
        orders.saveAndFlush(fresh);
        assertThat(fresh.getVersion()).isEqualTo(initial + 1);
        em.clear();

        stale.setStatus(OrderStatus.ASSIGNED);
        assertThatThrownBy(() -> orders.saveAndFlush(stale))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    @Test
    void numberSequenceGivesIncreasingValues() {
        long first = orders.nextNumberValue();
        assertThat(orders.nextNumberValue()).isGreaterThan(first);
    }

    @Test
    void duplicateClientNameIsRejected() {
        assertViolates("uq_clients_name", () -> clients.saveAndFlush(client("Магазин Алма")));
    }

    @Test
    void duplicateEmailIsRejected() {
        assertViolates("uq_users_email", () -> users.saveAndFlush(user("courier@tms.local", Role.COURIER, null)));
    }

    @Test
    void duplicateOrderNumberIsRejected() {
        orders.saveAndFlush(order("TMS-000001"));
        assertViolates("uq_orders_number", () -> orders.saveAndFlush(order("TMS-000001")));
    }

    @Test
    void duplicateTrackingTokenIsRejected() {
        Order first = orders.saveAndFlush(order("TMS-000001"));
        Order second = order("TMS-000002");
        second.setTrackingToken(first.getTrackingToken());
        assertViolates("uq_orders_tracking_token", () -> orders.saveAndFlush(second));
    }

    @Test
    void unknownRoleIsRejected() {
        assertViolates("ck_users_role",
                () -> jdbc.update("update users set role = 'BOSS' where id = ?", courier.getId()));
    }

    @Test
    void clientUserWithoutCompanyIsRejected() {
        assertViolates("ck_users_client_id",
                () -> users.saveAndFlush(user("new@tms.local", Role.CLIENT, null)));
    }

    @Test
    void courierWithCompanyIsRejected() {
        assertViolates("ck_users_client_id",
                () -> users.saveAndFlush(user("new@tms.local", Role.COURIER, shop)));
    }

    @Test
    void unknownOrderStatusIsRejected() {
        Order order = orders.saveAndFlush(order("TMS-000001"));
        assertViolates("ck_orders_status",
                () -> jdbc.update("update orders set status = 'LOST' where id = ?", order.getId()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"from_status", "to_status"})
    void unknownHistoryStatusIsRejected(String column) {
        Order order = orders.saveAndFlush(order("TMS-000001"));
        var row = history.saveAndFlush(new OrderStatusHistory(
                order, null, OrderStatus.CREATED, shopUser, NOW, null, null, null));
        assertViolates("ck_history_" + column, () -> jdbc.update(
                "update order_status_history set " + column + " = 'LOST' where id = ?", row.getId()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "users.client_id.fk_users_client",
            "orders.client_id.fk_orders_client",
            "orders.created_by.fk_orders_created_by",
            "orders.courier_id.fk_orders_courier",
            "order_status_history.order_id.fk_history_order",
            "order_status_history.changed_by.fk_history_changed_by",
            "order_status_history.courier_id.fk_history_courier"})
    void missingReferenceIsRejected(String spec) {
        String[] part = spec.split("\\.");
        Order order = orders.saveAndFlush(order("TMS-000001"));
        history.saveAndFlush(new OrderStatusHistory(
                order, null, OrderStatus.CREATED, shopUser, NOW, null, null, null));
        String onlyClients = part[0].equals("users") ? " where role = 'CLIENT'" : "";
        assertViolates(part[2],
                () -> jdbc.update("update " + part[0] + " set " + part[1] + " = -1" + onlyClients));
    }

    private static void assertViolates(String constraint, Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    private static Client client(String name) {
        Client client = new Client();
        client.setName(name);
        client.setContactPhone("+77000000002");
        client.setDefaultPickupAddress("пр. Абая, 10");
        client.setCreatedAt(NOW);
        return client;
    }

    private static User user(String email, Role role, Client client) {
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash("hash");
        user.setFullName("Тест");
        user.setPhone("+77000000001");
        user.setRole(role);
        user.setClient(client);
        user.setCreatedAt(NOW);
        return user;
    }

    private Order order(String number) {
        Order order = new Order();
        order.setNumber(number);
        order.setClient(shop);
        order.setCreatedBy(shopUser);
        order.setSenderName("Склад");
        order.setSenderPhone("+77000000002");
        order.setPickupAddress("пр. Абая, 10");
        order.setRecipientName("Получатель");
        order.setRecipientPhone("+77000000003");
        order.setDeliveryAddress("ул. Сатпаева, 22");
        order.setDeliveryDate(LocalDate.of(2026, 12, 30));
        order.setWindowFrom(LocalTime.of(10, 0));
        order.setWindowTo(LocalTime.of(12, 30));
        order.setDescription("Коробка");
        order.setStatus(OrderStatus.CREATED);
        order.setDeliveryCode("0427");
        order.setTrackingToken(UUID.randomUUID());
        order.setCreatedAt(NOW);
        order.setUpdatedAt(NOW);
        return order;
    }
}
