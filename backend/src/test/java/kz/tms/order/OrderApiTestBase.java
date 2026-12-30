package kz.tms.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import kz.tms.client.ClientRepository;
import kz.tms.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.containers.PostgreSQLContainer;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Order API tests: demo accounts, no orders at the start of each test, fixed time. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@Import(OrderApiTestBase.Config.class)
abstract class OrderApiTestBase {

    static final String SHOP1 = "shop1@tms.local";
    static final String SHOP2 = "shop2@tms.local";
    static final String DISPATCHER = "dispatcher@tms.local";
    static final String ADMIN = "admin@tms.local";
    static final String COURIER = "courier1@tms.local";
    static final String COURIER2 = "courier2@tms.local";
    static final String BLOCKED_COURIER = "courier3@tms.local";

    /** 10:00 on 31.12.2026 in Almaty. */
    static final Instant NOW = Instant.parse("2026-12-31T05:00:00Z");

    /** One container for all subclasses, because they share one Spring context. Removed when the JVM exits. */
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    static {
        POSTGRES.start();
    }

    static class TestClock extends Clock {
        volatile Instant now = NOW;

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }
    }

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
        }
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ClientRepository clients;
    @Autowired
    UserRepository users;
    @Autowired
    OrderRepository orders;
    @Autowired
    TestClock clock;

    /** One login per account for all tests: BCrypt is slow on purpose. */
    static final Map<String, MockHttpSession> SESSIONS = new ConcurrentHashMap<>();

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate order_status_history, orders");
        clock.now = NOW;
    }

    static Map<String, Object> form() {
        Map<String, Object> form = new HashMap<>();
        form.put("senderName", "Склад");
        form.put("senderPhone", "+77000000001");
        form.put("pickupAddress", "ул. Толе би, 59");
        form.put("recipientName", " Айгерим ");
        form.put("recipientPhone", "8 777 123 45 67");
        form.put("deliveryAddress", "ул. Сатпаева, 22");
        form.put("deliveryDate", "2026-12-31");
        form.put("windowFrom", "10:00");
        form.put("windowTo", "12:30");
        form.put("description", "Коробка");
        form.put("weightKg", 1.5);
        form.put("comment", "Позвонить за час");
        return form;
    }

    static Map<String, Object> form(String field, Object value) {
        Map<String, Object> form = form();
        form.put(field, value);
        return form;
    }

    Long clientId(String name) {
        return clients.findAll().stream().filter(c -> c.getName().equals(name)).findFirst().orElseThrow().getId();
    }

    Long userId(String email) {
        return users.findByEmail(email).orElseThrow().getId();
    }

    JsonNode create(String email, Map<String, Object> form) throws Exception {
        return read(submit(email, form).andExpect(status().isCreated()));
    }

    JsonNode card(String email, JsonNode order) throws Exception {
        return read(mvc.perform(get("/api/orders/" + order.get("id").asLong()).session(session(email)))
                .andExpect(status().isOk()));
    }

    /** What the recipient sees by the link, without login. */
    JsonNode track(JsonNode order) throws Exception {
        return read(mvc.perform(get("/api/track/" + order.get("trackingToken").asText())).andExpect(status().isOk()));
    }

    ResultActions submit(String email, Map<String, Object> form) throws Exception {
        return send(email, "/api/orders", form);
    }

    ResultActions send(String email, String path, Map<String, Object> body) throws Exception {
        return mvc.perform(withCsrf(post(path), body).session(session(email)));
    }

    ResultActions put(String email, String path, Map<String, Object> body) throws Exception {
        return mvc.perform(withCsrf(MockMvcRequestBuilders.put(path), body).session(session(email)));
    }

    ResultActions login(String email, String password) throws Exception {
        return mvc.perform(withCsrf(post("/api/auth/login"), Map.of("email", email, "password", password)));
    }

    MockHttpSession session(String email) throws Exception {
        if (!SESSIONS.containsKey(email)) {
            var login = login(email, "demo123").andExpect(status().isOk()).andReturn();
            SESSIONS.put(email, (MockHttpSession) login.getRequest().getSession());
        }
        return SESSIONS.get(email);
    }

    JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    JsonNode orderIn(OrderStatus status) throws Exception {
        return orderIn(status, "attempt_count = 1");
    }

    /** Puts an order of SHOP1 straight into the status, past the usual way there. */
    JsonNode orderIn(OrderStatus status, String extra) throws Exception {
        JsonNode created = create(SHOP1, form());
        boolean hasCourier = status != OrderStatus.CREATED && status != OrderStatus.CANCELLED;
        jdbc.update("update orders set status = ?, courier_id = ?, " + extra + " where id = ?",
                status.name(), hasCourier ? userId(COURIER) : null, created.get("id").asLong());
        return card(DISPATCHER, created);
    }

    static String text(JsonNode node, String field) {
        return node.get(field).isNull() ? null : node.get(field).asText();
    }

    static void expectOrderChanged(ResultActions result) throws Exception {
        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_CHANGED"))
                .andExpect(jsonPath("$.message").value("Заказ изменился, обновите страницу"));
    }

    static void expectFieldError(ResultActions result, String field, String message) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors", hasSize(1)))
                .andExpect(jsonPath("$.fieldErrors[0].field").value(field))
                .andExpect(jsonPath("$.fieldErrors[0].message").value(message));
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request, Object body)
            throws Exception {
        return request.cookie(new Cookie("XSRF-TOKEN", "token")).header("X-XSRF-TOKEN", "token")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }
}
