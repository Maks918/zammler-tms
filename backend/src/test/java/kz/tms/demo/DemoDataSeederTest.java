package kz.tms.demo;

import kz.tms.client.ClientRepository;
import kz.tms.user.Role;
import kz.tms.user.User;
import kz.tms.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class DemoDataSeederTest {

    static final Instant NOW = Instant.parse("2026-12-31T05:00:00Z");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    ClientRepository clients;
    @Autowired
    UserRepository users;

    final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    DemoDataSeeder seeder;

    @BeforeEach
    void setUp() {
        seeder = new DemoDataSeeder(clients, users, passwordEncoder, Clock.fixed(NOW, ZoneOffset.UTC));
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
    }

    @Test
    void doesNothingIfThereIsAUser() {
        User user = new User();
        user.setEmail("real@tms.local");
        user.setPasswordHash("hash");
        user.setFullName("Настоящий");
        user.setRole(Role.ADMIN);
        user.setCreatedAt(NOW);
        users.save(user);

        seeder.run(null);

        assertThat(users.count()).isEqualTo(1);
        assertThat(clients.count()).isZero();
    }
}
