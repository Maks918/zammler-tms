package kz.tms.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import kz.tms.client.Client;
import kz.tms.client.ClientRepository;
import kz.tms.user.Role;
import kz.tms.user.User;
import kz.tms.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Creating and reading orders through the API: rules of §8, visibility, filters. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@Testcontainers
class OrderApiTest {

    static final String SHOP1 = "shop1@tms.local";
    static final String SHOP2 = "shop2@tms.local";
    static final String DISPATCHER = "dispatcher@tms.local";
    static final String COURIER = "courier1@tms.local";

    /** 10:00 on 31.12.2026 in Almaty. */
    static final Instant NOW = Instant.parse("2026-12-31T05:00:00Z");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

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

    final Map<String, MockHttpSession> sessions = new HashMap<>();

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate order_status_history, orders");
        clock.now = NOW;
    }

    // --- creation

    @Test
    void clientCreatesOrderForOwnCompany() throws Exception {
        JsonNode created = create(SHOP1, form());

        assertThat(created.get("number").asText()).matches("TMS-\\d{6}");
        assertThat(created.get("status").asText()).isEqualTo("CREATED");
        assertThat(created.get("clientName").asText()).isEqualTo("Магазин Алма");
        assertThat(created.get("deliveryCode").asText()).matches("\\d{4}");
        assertThat(UUID.fromString(created.get("trackingToken").asText()).version()).isEqualTo(4);
        assertThat(created.get("codeAttempts").asInt()).isZero();
        assertThat(created.get("attemptCount").asInt()).isZero();
        assertThat(created.get("version").asInt()).isZero();
        assertThat(created.get("courierId").isNull()).isTrue();
        assertThat(created.get("senderName").asText()).isEqualTo("Склад");
        assertThat(created.get("senderPhone").asText()).isEqualTo("+77000000001");
        assertThat(created.get("pickupAddress").asText()).isEqualTo("ул. Толе би, 59");
        assertThat(created.get("recipientName").asText()).isEqualTo("Айгерим");
        assertThat(created.get("recipientPhone").asText()).isEqualTo("+77771234567");
        assertThat(created.get("deliveryAddress").asText()).isEqualTo("ул. Сатпаева, 22");
        assertThat(created.get("deliveryDate").asText()).isEqualTo("2026-12-31");
        assertThat(created.get("windowFrom").asText()).isEqualTo("10:00");
        assertThat(created.get("windowTo").asText()).isEqualTo("12:30");
        assertThat(created.get("description").asText()).isEqualTo("Коробка");
        assertThat(created.get("weightKg").decimalValue()).isEqualByComparingTo("1.5");
        assertThat(created.get("comment").asText()).isEqualTo("Позвонить за час");
        assertThat(created.get("createdAt").asText()).isEqualTo("2026-12-31T05:00:00Z");

        assertThat(card(SHOP1, created)).isEqualTo(created);
    }

    @Test
    void creationIsWrittenToHistory() throws Exception {
        JsonNode history = create(SHOP1, form()).get("history");

        assertThat(history).hasSize(1);
        JsonNode row = history.get(0);
        assertThat(row.get("fromStatus").isNull()).isTrue();
        assertThat(row.get("toStatus").asText()).isEqualTo("CREATED");
        assertThat(row.get("changedByName").asText()).isEqualTo("Сотрудник «Магазин Алма»");
        assertThat(row.get("changedByRole").asText()).isEqualTo("CLIENT");
        assertThat(row.get("changedAt").asText()).isEqualTo("2026-12-31T05:00:00Z");
        assertThat(jdbc.queryForObject("select count(*) from order_status_history", Long.class)).isEqualTo(1);
    }

    @Test
    void everyOrderGetsItsOwnNumberAndToken() throws Exception {
        JsonNode first = create(SHOP1, form());
        JsonNode second = create(SHOP1, form());
        assertThat(second.get("number")).isNotEqualTo(first.get("number"));
        assertThat(second.get("trackingToken")).isNotEqualTo(first.get("trackingToken"));
    }

    @Test
    void clientIdFromClientIsIgnored() throws Exception {
        JsonNode created = create(SHOP1, form("clientId", clientId("Цветы Медеу")));
        assertThat(created.get("clientName").asText()).isEqualTo("Магазин Алма");
    }

    @Test
    void dispatcherCreatesOrderForChosenClient() throws Exception {
        JsonNode created = create(DISPATCHER, form("clientId", clientId("Цветы Медеу")));
        assertThat(created.get("clientName").asText()).isEqualTo("Цветы Медеу");
        assertThat(created.get("history").get(0).get("changedByRole").asText()).isEqualTo("DISPATCHER");
        assertThat(card(SHOP2, created)).isEqualTo(created);
    }

    @Test
    void dispatcherMustChooseExistingClient() throws Exception {
        expectFieldError(DISPATCHER, form(), "clientId", "Выберите клиента");
        expectFieldError(DISPATCHER, form("clientId", -1), "clientId", "Выберите клиента");
    }

    @ParameterizedTest
    @ValueSource(strings = {COURIER, "admin@tms.local"})
    void otherRolesHaveNoAccess(String email) throws Exception {
        submit(email, form()).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/orders").session(session(email))).andExpect(status().isForbidden());
        mvc.perform(get("/api/orders/1").session(session(email))).andExpect(status().isForbidden());
        assertThat(orders.count()).isZero();
    }

    // --- rules of §8

    @ParameterizedTest
    @CsvSource({
            "senderName, Укажите имя отправителя",
            "senderPhone, Укажите телефон отправителя",
            "recipientName, Укажите имя получателя",
            "recipientPhone, Укажите телефон получателя",
            "deliveryAddress, Укажите адрес доставки",
            "description, Опишите груз"})
    void requiredTextField(String field, String message) throws Exception {
        expectFieldError(SHOP1, form(field, null), field, message);
        expectFieldError(SHOP1, form(field, "  "), field, message);
    }

    @ParameterizedTest
    @CsvSource({
            "deliveryDate, Укажите дату доставки",
            "windowFrom, Укажите начало окна доставки",
            "windowTo, Укажите конец окна доставки"})
    void requiredDateAndWindow(String field, String message) throws Exception {
        expectFieldError(SHOP1, form(field, null), field, message);
    }

    @Test
    void optionalFieldsMayBeEmpty() throws Exception {
        Map<String, Object> form = form("weightKg", null);
        form.put("comment", " ");
        JsonNode created = create(SHOP1, form);
        assertThat(created.get("weightKg").isNull()).isTrue();
        assertThat(created.get("comment").isNull()).isTrue();
    }

    @Test
    void allErrorsAreReportedAtOnce() throws Exception {
        submit(DISPATCHER, Map.of())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("Проверьте поля формы"))
                .andExpect(jsonPath("$.fieldErrors", hasSize(10)));
    }

    @Test
    void pickupAddressComesFromClientProfile() throws Exception {
        assertThat(create(SHOP1, form("pickupAddress", null)).get("pickupAddress").asText())
                .isEqualTo("Алматы, пр. Абая, 10");
        assertThat(create(SHOP1, form("pickupAddress", " ")).get("pickupAddress").asText())
                .isEqualTo("Алматы, пр. Абая, 10");
    }

    @Test
    void pickupAddressIsRequiredIfProfileHasNone() throws Exception {
        Client client = new Client();
        client.setName("Без адреса " + System.nanoTime());
        client.setCreatedAt(NOW);
        Long id = clients.save(client).getId();

        Map<String, Object> form = form("clientId", id);
        create(DISPATCHER, form);
        form.put("pickupAddress", null);
        expectFieldError(DISPATCHER, form, "pickupAddress", "Укажите адрес забора");
    }

    @ParameterizedTest
    @ValueSource(strings = {"senderPhone", "recipientPhone"})
    void phoneIsNormalizedOrRejected(String field) throws Exception {
        assertThat(create(SHOP1, form(field, "8 (701) 555-44-33")).get(field).asText()).isEqualTo("+77015554433");
        expectFieldError(SHOP1, form(field, "701 555 44 33"), field,
                "Телефон в формате +7 и 10 цифр, например +7 777 123 45 67");
    }

    @Test
    void deliveryDateIsNotBeforeToday() throws Exception {
        create(SHOP1, form("deliveryDate", "2026-12-31"));
        create(SHOP1, form("deliveryDate", "2027-01-15"));
        expectFieldError(SHOP1, form("deliveryDate", "2026-12-30"),
                "deliveryDate", "Дата доставки не может быть раньше сегодняшней");
    }

    @Test
    void todayIsCountedInAlmaty() throws Exception {
        // 23:59 on 31.12 in Almaty
        clock.now = Instant.parse("2026-12-31T18:59:00Z");
        create(SHOP1, form("deliveryDate", "2026-12-31"));

        // 00:00 on 01.01 in Almaty, still 31.12 in UTC
        clock.now = Instant.parse("2026-12-31T19:00:00Z");
        create(SHOP1, form("deliveryDate", "2027-01-01"));
        expectFieldError(SHOP1, form("deliveryDate", "2026-12-31"),
                "deliveryDate", "Дата доставки не может быть раньше сегодняшней");
    }

    @ParameterizedTest
    @CsvSource({"09:00, 10:00", "20:00, 21:00", "09:00, 21:00"})
    void goodWindowIsAccepted(String from, String to) throws Exception {
        Map<String, Object> form = form("windowFrom", from);
        form.put("windowTo", to);
        JsonNode created = create(SHOP1, form);
        assertThat(created.get("windowFrom").asText()).isEqualTo(from);
        assertThat(created.get("windowTo").asText()).isEqualTo(to);
    }

    @ParameterizedTest
    @CsvSource({
            "14:00, 12:00, windowTo, Конец окна должен быть позже начала",
            "10:00, 10:59, windowTo, Окно доставки должно быть не короче часа",
            "08:59, 12:00, windowFrom, Окно доставки начинается не раньше 09:00",
            "18:00, 21:01, windowTo, Окно доставки заканчивается не позже 21:00"})
    void badWindowIsRejected(String from, String to, String field, String message) throws Exception {
        Map<String, Object> form = form("windowFrom", from);
        form.put("windowTo", to);
        expectFieldError(SHOP1, form, field, message);
    }

    @ParameterizedTest
    @CsvSource({
            "senderName, 200", "recipientName, 200", "pickupAddress, 500", "deliveryAddress, 500",
            "description, 500", "comment, 1000"})
    void textLengthIsLimited(String field, int max) throws Exception {
        create(SHOP1, form(field, "ы".repeat(max)));
        expectFieldError(SHOP1, form(field, "ы".repeat(max + 1)), field, "Не больше " + max + " символов");
    }

    @Test
    void weightIsLimited() throws Exception {
        create(SHOP1, form("weightKg", 0.01));
        create(SHOP1, form("weightKg", 9999.99));
        for (Object bad : new Object[]{0, -1, 10000}) {
            expectFieldError(SHOP1, form("weightKg", bad), "weightKg",
                    "Вес должен быть больше 0 и не больше 9999,99 кг");
        }
        expectFieldError(SHOP1, form("weightKg", 1.234), "weightKg", "Не больше двух знаков после запятой");
    }

    @Test
    void unreadableDateIsBadRequest() throws Exception {
        submit(SHOP1, form("deliveryDate", "31.12.2026"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    // --- visibility

    @Test
    void clientSeesOnlyOwnOrders() throws Exception {
        JsonNode own = create(SHOP1, form());
        JsonNode foreign = create(SHOP2, form());

        assertThat(numbers(SHOP1, "")).containsExactly(number(own));
        assertThat(numbers(SHOP1, "?clientId=" + clientId("Цветы Медеу"))).containsExactly(number(own));
        assertThat(numbers(DISPATCHER, "")).containsExactly(number(foreign), number(own));

        card(DISPATCHER, foreign);
        for (String id : new String[]{foreign.get("id").asText(), "999999999"}) {
            mvc.perform(get("/api/orders/" + id).session(session(SHOP1)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                    .andExpect(jsonPath("$.message").value("Заказ не найден"));
        }
    }

    // --- filters

    @Test
    void filterByStatusDateAndClient() throws Exception {
        String today = number(create(SHOP1, form()));
        String tomorrow = number(create(SHOP2, form("deliveryDate", "2027-01-01")));
        jdbc.update("update orders set status = 'CANCELLED' where number = ?", tomorrow);

        assertThat(numbers(DISPATCHER, "?status=CREATED")).containsExactly(today);
        assertThat(numbers(DISPATCHER, "?status=CANCELLED")).containsExactly(tomorrow);
        assertThat(numbers(DISPATCHER, "?date=2027-01-01")).containsExactly(tomorrow);
        assertThat(numbers(DISPATCHER, "?clientId=" + clientId("Магазин Алма"))).containsExactly(today);
        assertThat(numbers(DISPATCHER, "?status=CREATED&date=2027-01-01")).isEmpty();
    }

    @Test
    void filterByCourier() throws Exception {
        create(SHOP1, form());
        String assigned = number(create(SHOP1, form()));
        User courier = users.findByEmail(COURIER).orElseThrow();
        assertThat(courier.getRole()).isEqualTo(Role.COURIER);
        jdbc.update("update orders set courier_id = ? where number = ?", courier.getId(), assigned);

        mvc.perform(get("/api/orders?courierId=" + courier.getId()).session(session(DISPATCHER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].number").value(assigned))
                .andExpect(jsonPath("$.items[0].courierName").value("Арман"));
    }

    @Test
    void searchByNumberAndRecipientPhone() throws Exception {
        String first = number(create(SHOP1, form("recipientPhone", "+77015554433")));
        String second = number(create(SHOP1, form("recipientPhone", "+77779998811")));

        for (String text : new String[]{first, first.toLowerCase(), first.substring(4),
                "+77015554433", "8 701 555", "555-44-33"}) {
            assertThat(search(text)).as(text).containsExactly(first);
        }
        assertThat(search("TMS-")).containsExactly(second, first);
        assertThat(search(" ")).containsExactly(second, first);
        assertThat(search("%")).isEmpty();
        assertThat(search("_")).isEmpty();
        assertThat(search("Айгерим")).isEmpty();
    }

    @Test
    void listIsPaged() throws Exception {
        String first = number(create(SHOP1, form()));
        String second = number(create(SHOP1, form()));
        String third = number(create(SHOP1, form()));

        assertThat(numbers(SHOP1, "?size=2")).containsExactly(third, second);
        assertThat(numbers(SHOP1, "?size=2&page=1")).containsExactly(first);
        mvc.perform(get("/api/orders").session(session(SHOP1)))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(50));
    }

    @ParameterizedTest
    @ValueSource(strings = {"status=LOST", "date=31.12.2026", "size=0", "size=201", "page=-1"})
    void badFilterIsBadRequest(String query) throws Exception {
        mvc.perform(get("/api/orders?" + query).session(session(DISPATCHER)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    // --- helpers

    private static Map<String, Object> form() {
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

    private static Map<String, Object> form(String field, Object value) {
        Map<String, Object> form = form();
        form.put(field, value);
        return form;
    }

    private Long clientId(String name) {
        return clients.findAll().stream().filter(c -> c.getName().equals(name)).findFirst().orElseThrow().getId();
    }

    private static String number(JsonNode order) {
        return order.get("number").asText();
    }

    private JsonNode create(String email, Map<String, Object> form) throws Exception {
        return read(submit(email, form).andExpect(status().isCreated()));
    }

    private JsonNode card(String email, JsonNode order) throws Exception {
        return read(mvc.perform(get("/api/orders/" + order.get("id").asLong()).session(session(email)))
                .andExpect(status().isOk()));
    }

    private List<String> numbers(String email, String query) throws Exception {
        return numbers(get("/api/orders" + query), email);
    }

    private List<String> search(String text) throws Exception {
        return numbers(get("/api/orders").param("search", text), DISPATCHER);
    }

    private List<String> numbers(MockHttpServletRequestBuilder request, String email) throws Exception {
        List<String> numbers = new ArrayList<>();
        read(mvc.perform(request.session(session(email))).andExpect(status().isOk()))
                .get("items").forEach(item -> numbers.add(number(item)));
        return numbers;
    }

    /** Exactly one error, on this field, and nothing is saved. */
    private void expectFieldError(String email, Map<String, Object> form, String field, String message)
            throws Exception {
        long before = orders.count();
        submit(email, form)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors", hasSize(1)))
                .andExpect(jsonPath("$.fieldErrors[0].field").value(field))
                .andExpect(jsonPath("$.fieldErrors[0].message").value(message));
        assertThat(orders.count()).isEqualTo(before);
    }

    private ResultActions submit(String email, Map<String, Object> form) throws Exception {
        return mvc.perform(withCsrf(post("/api/orders"), form).session(session(email)));
    }

    private MockHttpSession session(String email) throws Exception {
        if (!sessions.containsKey(email)) {
            var login = mvc.perform(withCsrf(post("/api/auth/login"), Map.of("email", email, "password", "demo123")))
                    .andExpect(status().isOk()).andReturn();
            sessions.put(email, (MockHttpSession) login.getRequest().getSession());
        }
        return sessions.get(email);
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request, Object body)
            throws Exception {
        return request.cookie(new Cookie("XSRF-TOKEN", "token")).header("X-XSRF-TOKEN", "token")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    private JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }
}
