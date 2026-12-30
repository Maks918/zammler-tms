package kz.tms.demo;

import kz.tms.client.ClientRepository;
import kz.tms.common.AlmatyTime;
import kz.tms.history.OrderStatusHistoryRepository;
import kz.tms.order.Order;
import kz.tms.order.OrderRepository;
import kz.tms.order.OrderService;
import kz.tms.order.OrderStatus;
import kz.tms.user.Role;
import kz.tms.user.User;
import kz.tms.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Clock;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs the seeder by hand: without the profile "demo" the database starts empty. Rolled back after each test. */
@SpringBootTest
@Transactional
@Testcontainers
class DemoDataSeederTest {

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
    OrderService orderService;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    Clock clock;

    DemoDataSeeder seeder;

    @BeforeEach
    void setUp() {
        seeder = new DemoDataSeeder(clients, users, orderService, passwordEncoder, clock);
    }

    @Test
    void createsAccountsOnce() {
        seeder.run(null);
        seeder.run(null);

        assertThat(clients.findAll()).extracting("name").containsExactlyInAnyOrder("Магазин Алма", "Цветы Медеу");
        assertThat(users.findAll()).extracting(User::getEmail).containsExactlyInAnyOrder(
                "admin@tms.local", "dispatcher@tms.local", "shop1@tms.local", "shop2@tms.local",
                "courier1@tms.local", "courier2@tms.local", "courier3@tms.local");
        assertThat(users.findAll()).allMatch(u -> passwordEncoder.matches("demo123", u.getPasswordHash()));
        assertThat(users.findAll()).filteredOn(u -> !u.isActive())
                .extracting(User::getEmail).containsExactly("courier3@tms.local");
        assertThat(orders.count()).isEqualTo(10);
    }

    @Test
    void createsOrdersForTodayInAllStatusesOfTheSpec() {
        seeder.run(null);

        assertThat(orders.findAll().stream().collect(Collectors.groupingBy(Order::getStatus, Collectors.counting())))
                .isEqualTo(Map.of(OrderStatus.CREATED, 3L, OrderStatus.ASSIGNED, 2L, OrderStatus.PICKED_UP, 2L,
                        OrderStatus.DELIVERED, 1L, OrderStatus.DELIVERY_FAILED, 1L, OrderStatus.CANCELLED, 1L));
        assertThat(orders.findAll()).allSatisfy(order -> {
            assertThat(order.getDeliveryDate()).isEqualTo(AlmatyTime.today(clock));
            assertThat(order.getRecipientPhone()).matches("\\+7700000000\\d");
            assertThat(order.getDeliveryCode()).matches("\\d{4}");
            var rows = history.findByOrderIdOrderById(order.getId());
            assertThat(rows.getFirst().getToStatus()).isEqualTo(OrderStatus.CREATED);
            assertThat(rows.getLast().getToStatus()).isEqualTo(order.getStatus());
            assertThat(rows).hasSize(switch (order.getStatus()) {
                case CREATED -> 1;
                case ASSIGNED, CANCELLED -> 2;
                case PICKED_UP -> 3;
                default -> 4;
            });
        });
        assertThat(orders.findAll()).filteredOn(o -> o.getStatus() == OrderStatus.DELIVERED)
                .allMatch(o -> o.getDeliveredAt() != null);
        assertThat(orders.findAll()).filteredOn(o -> o.getStatus() == OrderStatus.DELIVERY_FAILED)
                .allMatch(o -> o.getAttemptCount() == 1);
    }

    @Test
    void doesNothingIfThereIsAUser() {
        User user = new User();
        user.setEmail("real@tms.local");
        user.setPasswordHash("hash");
        user.setFullName("Настоящий");
        user.setRole(Role.ADMIN);
        user.setCreatedAt(clock.instant());
        users.save(user);

        seeder.run(null);

        assertThat(users.count()).isEqualTo(1);
        assertThat(clients.count()).isZero();
        assertThat(orders.count()).isZero();
    }
}
