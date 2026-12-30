package kz.tms.demo;

import kz.tms.auth.AuthUser;
import kz.tms.client.Client;
import kz.tms.client.ClientRepository;
import kz.tms.common.AlmatyTime;
import kz.tms.order.CancelReason;
import kz.tms.order.CreateOrderRequest;
import kz.tms.order.FailReason;
import kz.tms.order.OrderActionRequest;
import kz.tms.order.OrderDetails;
import kz.tms.order.OrderService;
import kz.tms.user.Role;
import kz.tms.user.User;
import kz.tms.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalTime;

/**
 * Test accounts and orders for today from docs/requirements.md §10. Does nothing if there is at least one user.
 * Orders go through OrderService, so their history and codes are real.
 */
@Component
@Profile("demo")
public class DemoDataSeeder implements ApplicationRunner {

    static final String PASSWORD = "demo123";

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final ClientRepository clients;
    private final UserRepository users;
    private final OrderService orders;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public DemoDataSeeder(ClientRepository clients, UserRepository users, OrderService orders,
                          PasswordEncoder passwordEncoder, Clock clock) {
        this.clients = clients;
        this.users = users;
        this.orders = orders;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            return;
        }
        Client alma = client("Магазин Алма", "+77000000001", "Алматы, пр. Абая, 10");
        Client medeu = client("Цветы Медеу", "+77000000002", "Алматы, пр. Достык, 85");

        user("admin@tms.local", "Администратор системы", null, Role.ADMIN, null, true);
        AuthUser dispatcher = user("dispatcher@tms.local", "Диспетчер смены", "+77000000003",
                Role.DISPATCHER, null, true);
        AuthUser shop1 = user("shop1@tms.local", "Сотрудник «Магазин Алма»", "+77000000001", Role.CLIENT, alma, true);
        AuthUser shop2 = user("shop2@tms.local", "Сотрудник «Цветы Медеу»", "+77000000002", Role.CLIENT, medeu, true);
        AuthUser arman = user("courier1@tms.local", "Арман", "+77000000004", Role.COURIER, null, true);
        AuthUser dana = user("courier2@tms.local", "Дана", "+77000000005", Role.COURIER, null, true);
        user("courier3@tms.local", "Ерлан", "+77000000006", Role.COURIER, null, false);

        orders(shop1, shop2, dispatcher, arman, dana);
        log.info("Demo data created");
    }

    private void orders(AuthUser shop1, AuthUser shop2, AuthUser dispatcher, AuthUser arman, AuthUser dana) {
        // CREATED
        order(shop1, "Айгерим", 1, "Алматы, ул. Сатпаева, 22", 10, 13, "Комплект посуды", "3.50", "Хрупкое");
        order(shop1, "Тимур", 2, "Алматы, ул. Жандосова, 58", 14, 18, "Кофеварка", "4.20", null);
        order(shop2, "Мадина", 3, "Алматы, ул. Кабанбай батыра, 83", 12, 14, "Букет роз", null, "Позвонить за час");

        // ASSIGNED
        assign(dispatcher, arman, order(shop1, "Данияр", 4, "Алматы, ул. Толе би, 155", 11, 14,
                "Настольная лампа", "1.80", null));
        assign(dispatcher, dana, order(shop2, "Асель", 5, "Алматы, пр. Назарбаева, 120", 15, 17,
                "Букет тюльпанов", null, null));

        // PICKED_UP
        pickUp(dispatcher, arman, order(shop2, "Жанна", 6, "Алматы, ул. Гоголя, 39", 10, 12,
                "Корзина цветов", "2.00", "Домофон не работает"));
        pickUp(dispatcher, dana, order(shop1, "Руслан", 7, "Алматы, ул. Розыбакиева, 247", 13, 16,
                "Набор полотенец", "1.10", null));

        // DELIVERED
        OrderDetails delivered = order(shop1, "Сауле", 8, "Алматы, ул. Шевченко, 90", 9, 11,
                "Электрочайник", "1.40", null);
        orders.deliver(arman, delivered.id(), new OrderActionRequest.Deliver(
                pickUp(dispatcher, arman, delivered), delivered.deliveryCode()));

        // DELIVERY_FAILED
        OrderDetails failed = order(shop2, "Олег", 9, "Алматы, ул. Тимирязева, 42", 9, 12, "Орхидея", "2.30", null);
        orders.fail(dana, failed.id(), new OrderActionRequest.Fail(
                pickUp(dispatcher, dana, failed), FailReason.NOT_HOME, "Дверь не открыли, соседи не видели"));

        // CANCELLED
        OrderDetails cancelled = order(shop1, "Камила", 0, "Алматы, ул. Фурманова, 187", 16, 19,
                "Плед", "1.60", null);
        orders.cancel(shop1, cancelled.id(), new OrderActionRequest.Cancel(
                cancelled.version(), CancelReason.CLIENT_REQUEST, "Покупатель передумал"));
    }

    private OrderDetails order(AuthUser shop, String recipient, int phoneDigit, String address,
                               int fromHour, int toHour, String description, String weightKg, String comment) {
        Client client = clients.findById(shop.clientId()).orElseThrow();
        return orders.create(shop, new CreateOrderRequest(null, client.getName(), client.getContactPhone(), null,
                recipient, "+7700000000" + phoneDigit, address, AlmatyTime.today(clock),
                LocalTime.of(fromHour, 0), LocalTime.of(toHour, 0), description,
                weightKg == null ? null : new BigDecimal(weightKg), comment));
    }

    private OrderDetails assign(AuthUser dispatcher, AuthUser courier, OrderDetails order) {
        return orders.assign(dispatcher, order.id(), new OrderActionRequest.Assign(order.version(), courier.id()));
    }

    /** Assigns and picks up, returns the new version of the order. */
    private int pickUp(AuthUser dispatcher, AuthUser courier, OrderDetails order) {
        OrderDetails assigned = assign(dispatcher, courier, order);
        return orders.pickup(courier, order.id(), new OrderActionRequest.Plain(assigned.version())).version();
    }

    private Client client(String name, String phone, String pickupAddress) {
        Client client = new Client();
        client.setName(name);
        client.setContactPhone(phone);
        client.setDefaultPickupAddress(pickupAddress);
        client.setCreatedAt(clock.instant());
        return clients.save(client);
    }

    private AuthUser user(String email, String fullName, String phone, Role role, Client client, boolean active) {
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setFullName(fullName);
        user.setPhone(phone);
        user.setRole(role);
        user.setClient(client);
        user.setActive(active);
        user.setCreatedAt(clock.instant());
        users.save(user);
        return new AuthUser(user.getId(), role, client == null ? null : client.getId());
    }
}
