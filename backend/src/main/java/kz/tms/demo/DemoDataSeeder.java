package kz.tms.demo;

import kz.tms.client.Client;
import kz.tms.client.ClientRepository;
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

import java.time.Clock;

/** Test accounts from docs/requirements.md §10. Does nothing if there is at least one user. */
@Component
@Profile("demo")
public class DemoDataSeeder implements ApplicationRunner {

    static final String PASSWORD = "demo123";

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final ClientRepository clients;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public DemoDataSeeder(ClientRepository clients, UserRepository users,
                          PasswordEncoder passwordEncoder, Clock clock) {
        this.clients = clients;
        this.users = users;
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
        user("dispatcher@tms.local", "Диспетчер смены", "+77000000003", Role.DISPATCHER, null, true);
        user("shop1@tms.local", "Сотрудник «Магазин Алма»", "+77000000001", Role.CLIENT, alma, true);
        user("shop2@tms.local", "Сотрудник «Цветы Медеу»", "+77000000002", Role.CLIENT, medeu, true);
        user("courier1@tms.local", "Арман", "+77000000004", Role.COURIER, null, true);
        user("courier2@tms.local", "Дана", "+77000000005", Role.COURIER, null, true);
        user("courier3@tms.local", "Ерлан", "+77000000006", Role.COURIER, null, false);
        log.info("Demo data created");
    }

    private Client client(String name, String phone, String pickupAddress) {
        Client client = new Client();
        client.setName(name);
        client.setContactPhone(phone);
        client.setDefaultPickupAddress(pickupAddress);
        client.setCreatedAt(clock.instant());
        return clients.save(client);
    }

    private void user(String email, String fullName, String phone, Role role, Client client, boolean active) {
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
    }
}
