package kz.tms.e2e;

import com.fasterxml.jackson.databind.JsonNode;
import kz.tms.e2e.Browser.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Scenarios of docs/requirements.md §4 and visibility from §11, as people go through them: a running server,
 * real HTTP, everyone with their own session, demo accounts. The database is never touched directly, and each
 * person acts only on what the API has shown them.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("demo")
@Testcontainers
class EndToEndTest {

    private static final String CLIENT_API = "/api/orders/";
    private static final String COURIER_API = "/api/courier/orders/";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Almaty"));

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @LocalServerPort
    int port;

    Browser shop1;
    Browser shop2;
    Browser dispatcher;
    Browser courier1;
    Browser courier2;
    /** Has no account. */
    Browser recipient;

    @BeforeEach
    void logIn() {
        shop1 = loggedIn("shop1@tms.local");
        shop2 = loggedIn("shop2@tms.local");
        dispatcher = loggedIn("dispatcher@tms.local");
        courier1 = loggedIn("courier1@tms.local");
        courier2 = loggedIn("courier2@tms.local");
        recipient = new Browser(port);
    }

    @Test
    void baseScenario() {
        // 1. The client creates an order
        JsonNode created = createOrder(shop1);
        long id = id(created);
        String number = created.get("number").asText();
        assertThat(status(created)).isEqualTo("CREATED");
        assertThat(number).matches("TMS-\\d{6}");
        assertThat(created.get("deliveryCode").asText()).matches("\\d{4}");

        // 2. The recipient opens the link without login
        JsonNode tracked = track(created);
        assertThat(recipient.cookie("JSESSIONID")).isNull();
        assertThat(tracked.get("number").asText()).isEqualTo(number);
        assertThat(status(tracked)).isEqualTo("CREATED");
        assertThat(tracked.get("courierName").isNull()).isTrue();

        // 3. The dispatcher finds the new order on the board and assigns a courier from the list
        assertThat(numbers(ok(dispatcher.get("/api/orders?status=CREATED")).get("items"))).contains(number);
        assertThat(status(ok(assign(id, "Арман")))).isEqualTo("ASSIGNED");
        assertThat(status(track(created))).isEqualTo("ASSIGNED");

        // 4. The courier sees the order in today's list and picks it up
        Response list = courier1.get("/api/courier/orders");
        assertThat(numbers(ok(list))).contains(number);
        Response pickedUp = act(courier1, COURIER_API, id, "pickup", Map.of());
        assertThat(status(ok(pickedUp))).isEqualTo("PICKED_UP");
        for (Response seen : List.of(list, courier1.get(COURIER_API + id), pickedUp)) {
            assertThat(seen.text()).doesNotContain("deliveryCode", "trackingToken", created.get("trackingToken").asText());
        }

        // 5. The recipient sees that the order is on the way, the courier and the code
        JsonNode onTheWay = track(created);
        assertThat(status(onTheWay)).isEqualTo("PICKED_UP");
        assertThat(onTheWay.get("courierName").asText()).isEqualTo("Арман");
        assertThat(onTheWay.get("deliveryDate").asText()).isEqualTo(TODAY.toString());
        assertThat(onTheWay.get("windowFrom").asText()).isEqualTo("10:00");
        assertThat(onTheWay.get("windowTo").asText()).isEqualTo("12:00");
        String code = onTheWay.get("deliveryCode").asText();

        // 6. The courier enters the code that the recipient says
        JsonNode delivered = ok(act(courier1, COURIER_API, id, "deliver", Map.of("code", code)));
        assertThat(status(delivered)).isEqualTo("DELIVERED");
        assertThat(delivered.get("deliveredAt").isNull()).isFalse();

        // 7. The client and the dispatcher see the result and who did what
        for (Browser who : List.of(shop1, dispatcher)) {
            JsonNode closed = card(who, id);
            assertThat(status(closed)).isEqualTo("DELIVERED");
            assertThat(closed.get("deliveredAt").isNull()).isFalse();
            assertHistory(closed,
                    "null -> CREATED by CLIENT",
                    "CREATED -> ASSIGNED by DISPATCHER, Арман",
                    "ASSIGNED -> PICKED_UP by COURIER, Арман",
                    "PICKED_UP -> DELIVERED by COURIER, Арман");
            assertThat(closed.get("history")).extracting(row -> row.get("changedByName").asText()).containsExactly(
                    "Сотрудник «Магазин Алма»", "Диспетчер смены", "Арман", "Арман");
            assertThat(closed.get("history")).extracting(row -> Instant.parse(row.get("changedAt").asText())).isSorted();
        }

        // 8. The recipient sees "delivered", the code is not shown any more
        JsonNode finished = track(created);
        assertThat(status(finished)).isEqualTo("DELIVERED");
        assertThat(finished.get("deliveryCode").isNull()).isTrue();
        assertThat(finished.get("history")).extracting(EndToEndTest::status)
                .containsExactly("CREATED", "ASSIGNED", "PICKED_UP", "DELIVERED");
    }

    /** А: not delivered, a retry with another courier and date, two more failures, return to the sender. */
    @Test
    void failedDeliveriesAndReturn() {
        JsonNode created = createOrder(shop1);
        long id = id(created);
        ok(assign(id, "Арман"));
        ok(act(courier1, COURIER_API, id, "pickup", Map.of()));

        Response noReason = act(courier1, COURIER_API, id, "fail", Map.of());
        assertFieldError(noReason, "reason");
        assertFieldError(act(courier1, COURIER_API, id, "fail", Map.of("reason", "OTHER")), "comment");
        JsonNode failed = ok(act(courier1, COURIER_API, id, "fail", Map.of("reason", "OTHER", "comment", "Лифт сломан")));
        assertThat(status(failed)).isEqualTo("DELIVERY_FAILED");
        assertThat(failed.get("attemptCount").asInt()).isEqualTo(1);
        assertThat(recipient.get(trackPath(created)).text()).contains("DELIVERY_FAILED").doesNotContain("OTHER", "Лифт");

        for (int attempt = 2; attempt <= 3; attempt++) {
            LocalDate date = TODAY.plusDays(attempt);
            JsonNode retried = ok(retry(id, "Дана", date));
            assertThat(status(retried)).isEqualTo("ASSIGNED");
            assertThat(retried.get("deliveryDate").asText()).isEqualTo(date.toString());
            assertThat(numbers(ok(courier2.get("/api/courier/orders?date=" + date)))).contains(number(created));
            ok(act(courier2, COURIER_API, id, "pickup", Map.of()));
            ok(act(courier2, COURIER_API, id, "fail", Map.of("reason", "NO_ANSWER")));
            assertThat(card(dispatcher, id).get("attemptCount").asInt()).isEqualTo(attempt);
        }

        // Three attempts: only the return is left
        assertError(retry(id, "Дана", TODAY.plusDays(4)), 409, "ATTEMPTS_EXHAUSTED");
        assertThat(status(ok(act(dispatcher, CLIENT_API, id, "return", Map.of())))).isEqualTo("RETURNING");
        assertThat(status(track(created))).isEqualTo("RETURNING");
        assertThat(status(ok(act(courier2, COURIER_API, id, "returned", Map.of())))).isEqualTo("RETURNED");

        JsonNode closed = card(shop1, id);
        assertThat(status(closed)).isEqualTo("RETURNED");
        assertHistory(closed,
                "null -> CREATED by CLIENT",
                "CREATED -> ASSIGNED by DISPATCHER, Арман",
                "ASSIGNED -> PICKED_UP by COURIER, Арман",
                "PICKED_UP -> DELIVERY_FAILED by COURIER, Арман, OTHER: Лифт сломан",
                "DELIVERY_FAILED -> ASSIGNED by DISPATCHER, Дана",
                "ASSIGNED -> PICKED_UP by COURIER, Дана",
                "PICKED_UP -> DELIVERY_FAILED by COURIER, Дана, NO_ANSWER",
                "DELIVERY_FAILED -> ASSIGNED by DISPATCHER, Дана",
                "ASSIGNED -> PICKED_UP by COURIER, Дана",
                "PICKED_UP -> DELIVERY_FAILED by COURIER, Дана, NO_ANSWER",
                "DELIVERY_FAILED -> RETURNING by DISPATCHER, Дана",
                "RETURNING -> RETURNED by COURIER, Дана");
        assertThat(status(track(created))).isEqualTo("RETURNED");
    }

    /** Б: the client cancels a new order, the reason is required. */
    @Test
    void clientCancelsNewOrder() {
        JsonNode created = createOrder(shop1);
        long id = id(created);
        assertFieldError(cancel(shop1, id, Map.of()), "reason");
        assertThat(status(card(shop1, id))).isEqualTo("CREATED");

        assertThat(status(ok(cancel(shop1, id, Map.of("reason", "CLIENT_REQUEST"))))).isEqualTo("CANCELLED");

        assertHistory(card(dispatcher, id), "null -> CREATED by CLIENT", "CREATED -> CANCELLED by CLIENT, CLIENT_REQUEST");
        assertThat(status(track(created))).isEqualTo("CANCELLED");
        assertError(assign(id, "Арман"), 409, "INVALID_TRANSITION");
    }

    /** Б: once a courier is assigned only the dispatcher can cancel, and nobody after the pickup. */
    @Test
    void dispatcherCancelsUntilPickup() {
        Map<String, String> reason = Map.of("reason", "WRONG_DATA");
        JsonNode first = createOrder(shop1);
        ok(assign(id(first), "Арман"));
        assertError(cancel(shop1, id(first), reason), 409, "INVALID_TRANSITION");
        assertThat(status(ok(cancel(dispatcher, id(first), reason)))).isEqualTo("CANCELLED");
        assertThat(status(card(shop1, id(first)))).isEqualTo("CANCELLED");
        assertError(act(courier1, COURIER_API, id(first), "pickup", Map.of()), 409, "INVALID_TRANSITION");

        JsonNode second = createOrder(shop1);
        ok(assign(id(second), "Арман"));
        ok(act(courier1, COURIER_API, id(second), "pickup", Map.of()));
        assertError(cancel(shop1, id(second), reason), 409, "INVALID_TRANSITION");
        assertError(cancel(dispatcher, id(second), reason), 409, "INVALID_TRANSITION");
        assertThat(status(card(dispatcher, id(second)))).isEqualTo("PICKED_UP");
    }

    /** В: five wrong codes lock the delivery, the dispatcher resets the counter, the right code works. */
    @Test
    void wrongCodeLockAndReset() {
        JsonNode created = createOrder(shop1);
        long id = id(created);
        ok(assign(id, "Арман"));
        ok(act(courier1, COURIER_API, id, "pickup", Map.of()));
        String code = track(created).get("deliveryCode").asText();
        String wrong = code.equals("1111") ? "2222" : "1111";

        for (int left = 4; left >= 1; left--) {
            Response response = act(courier1, COURIER_API, id, "deliver", Map.of("code", wrong));
            assertError(response, 400, "WRONG_CODE");
            assertThat(response.text()).contains("Осталось попыток: " + left);
            assertThat(ok(courier1.get(COURIER_API + id)).get("codeAttemptsLeft").asInt()).isEqualTo(left);
        }
        assertError(act(courier1, COURIER_API, id, "deliver", Map.of("code", wrong)), 409, "CODE_LOCKED");
        // Locked for the right code too
        Response locked = act(courier1, COURIER_API, id, "deliver", Map.of("code", code));
        assertError(locked, 409, "CODE_LOCKED");
        assertThat(locked.json().get("message").asText()).containsIgnoringCase("диспетчер");
        assertThat(card(dispatcher, id).get("codeAttempts").asInt()).isEqualTo(5);
        assertThat(status(card(dispatcher, id))).isEqualTo("PICKED_UP");

        ok(act(dispatcher, CLIENT_API, id, "reset-code-attempts", Map.of()));
        assertThat(status(ok(act(courier1, COURIER_API, id, "deliver", Map.of("code", code))))).isEqualTo("DELIVERED");

        assertHistory(card(dispatcher, id),
                "null -> CREATED by CLIENT",
                "CREATED -> ASSIGNED by DISPATCHER, Арман",
                "ASSIGNED -> PICKED_UP by COURIER, Арман",
                "PICKED_UP -> PICKED_UP by DISPATCHER, Арман, CODE_ATTEMPTS_RESET",
                "PICKED_UP -> DELIVERED by COURIER, Арман");
        assertThat(track(created).get("history")).extracting(EndToEndTest::status)
                .containsExactly("CREATED", "ASSIGNED", "PICKED_UP", "DELIVERED");
    }

    /** Г: another courier, then nobody, then a courier again; after the pickup it is too late. */
    @Test
    void reassignAndUnassign() {
        JsonNode created = createOrder(shop1);
        long id = id(created);
        ok(assign(id, "Арман"));
        int seenByFirst = ok(courier1.get(COURIER_API + id)).get("version").asInt();

        ok(assign(id, "Дана"));
        assertThat(track(created).get("courierName").asText()).isEqualTo("Дана");
        assertThat(numbers(ok(courier2.get("/api/courier/orders")))).contains(number(created));
        assertThat(numbers(ok(courier1.get("/api/courier/orders")))).doesNotContain(number(created));
        // The first courier still has the old page open and taps "Забрал"
        assertError(courier1.post(COURIER_API + id + "/pickup", Map.of("version", seenByFirst)), 404, "NOT_FOUND");

        JsonNode unassigned = ok(act(dispatcher, CLIENT_API, id, "unassign", Map.of()));
        assertThat(status(unassigned)).isEqualTo("CREATED");
        assertThat(unassigned.get("courierName").isNull()).isTrue();
        assertThat(status(track(created))).isEqualTo("CREATED");
        assertThat(track(created).get("courierName").isNull()).isTrue();
        assertError(courier2.get(COURIER_API + id), 404, "NOT_FOUND");

        ok(assign(id, "Арман"));
        ok(act(courier1, COURIER_API, id, "pickup", Map.of()));
        assertError(assign(id, "Дана"), 409, "INVALID_TRANSITION");
        assertError(act(dispatcher, CLIENT_API, id, "unassign", Map.of()), 409, "INVALID_TRANSITION");

        assertHistory(card(shop1, id),
                "null -> CREATED by CLIENT",
                "CREATED -> ASSIGNED by DISPATCHER, Арман",
                "ASSIGNED -> ASSIGNED by DISPATCHER, Дана",
                // The courier who has lost the order
                "ASSIGNED -> CREATED by DISPATCHER, Дана",
                "CREATED -> ASSIGNED by DISPATCHER, Арман",
                "ASSIGNED -> PICKED_UP by COURIER, Арман");
    }

    /** §11: for a courier someone else's order does not exist, whatever they try. */
    @Test
    void courierDoesNotSeeForeignOrders() {
        JsonNode created = createOrder(shop1);
        long id = id(created);
        assertError(courier2.get(COURIER_API + id), 404, "NOT_FOUND");
        ok(assign(id, "Арман"));
        ok(act(courier1, COURIER_API, id, "pickup", Map.of()));
        JsonNode real = card(dispatcher, id);

        assertThat(numbers(ok(courier2.get("/api/courier/orders")))).isNotEmpty().doesNotContain(number(created));
        assertError(courier2.get(COURIER_API + id), 404, "NOT_FOUND");
        for (String action : List.of("pickup", "deliver", "fail", "returned")) {
            assertError(courier2.post(COURIER_API + id + "/" + action, Map.of("version", real.get("version").asInt(),
                    "code", real.get("deliveryCode").asText(), "reason", "NOT_HOME")), 404, "NOT_FOUND");
        }
        // The API of clients and dispatchers, with the delivery code, is closed for couriers, even for their orders
        assertError(courier1.get(CLIENT_API + id), 403, "FORBIDDEN");
        assertThat(card(dispatcher, id)).isEqualTo(real);
    }

    /** §11: the same for a client and orders of another company. */
    @Test
    void clientDoesNotSeeForeignOrders() {
        JsonNode created = createOrder(shop1);
        long id = id(created);

        assertError(shop2.get(CLIENT_API + id), 404, "NOT_FOUND");
        assertError(shop2.post(CLIENT_API + id + "/cancel",
                Map.of("version", created.get("version").asInt(), "reason", "CLIENT_REQUEST")), 404, "NOT_FOUND");
        assertThat(ok(shop2.get("/api/orders?search=" + number(created))).get("total").asInt()).isZero();
        assertThat(ok(shop1.get("/api/orders?search=" + number(created))).get("total").asInt()).isEqualTo(1);
        // A filter by the other company does not open its orders
        JsonNode filtered = ok(shop2.get("/api/orders?clientId=" + created.get("clientId").asLong()));
        assertThat(numbers(filtered.get("items"))).doesNotContain(number(created));
        assertThat(ok(shop2.get("/api/orders")).get("items")).isNotEmpty()
                .allSatisfy(order -> assertThat(order.get("clientName").asText()).isEqualTo("Цветы Медеу"));
        assertThat(card(shop1, id)).isEqualTo(created);
    }

    @Test
    void sessionAndCsrfTokenAreRequired() {
        JsonNode created = createOrder(shop1);
        String cancel = CLIENT_API + id(created) + "/cancel";
        Map<String, Object> body = Map.of("version", created.get("version").asInt(), "reason", "CLIENT_REQUEST");

        assertError(shop1.postWithoutCsrfHeader(cancel, body), 403, "CSRF_INVALID");
        Browser stranger = new Browser(port);
        assertError(stranger.get(CLIENT_API + id(created)), 401, "UNAUTHORIZED");
        assertError(stranger.post(cancel, body), 401, "UNAUTHORIZED");
        assertThat(status(card(shop1, id(created)))).isEqualTo("CREATED");

        assertThat(shop1.post("/api/auth/logout", Map.of()).status()).isEqualTo(204);
        assertError(shop1.get(CLIENT_API + id(created)), 401, "UNAUTHORIZED");
    }

    // --- what people do ---

    private Browser loggedIn(String email) {
        Browser browser = new Browser(port);
        assertThat(ok(browser.login(email, "demo123")).get("email").asText()).isEqualTo(email);
        return browser;
    }

    private static JsonNode createOrder(Browser client) {
        Map<String, Object> form = new HashMap<>();
        form.put("senderName", "Склад");
        form.put("senderPhone", "8 700 000 00 01");
        form.put("pickupAddress", "Алматы, пр. Абая, 10");
        form.put("recipientName", "Айгерим");
        form.put("recipientPhone", "8 777 123 45 67");
        form.put("deliveryAddress", "Алматы, ул. Сатпаева, 22");
        form.put("deliveryDate", TODAY.toString());
        form.put("windowFrom", "10:00");
        form.put("windowTo", "12:00");
        form.put("description", "Коробка");
        Response response = client.post("/api/orders", form);
        assertThat(response.status()).as(response.text()).isEqualTo(201);
        return response.json();
    }

    /** Opens the order and presses a button: sends the version that has just been shown. */
    private static Response act(Browser who, String api, long id, String action, Map<String, ?> body) {
        Map<String, Object> full = new HashMap<>(body);
        full.put("version", ok(who.get(api + id)).get("version").asInt());
        return who.post(api + id + "/" + action, full);
    }

    private Response assign(long id, String courierName) {
        return act(dispatcher, CLIENT_API, id, "assign", Map.of("courierId", courierId(courierName)));
    }

    private Response retry(long id, String courierName, LocalDate date) {
        return act(dispatcher, CLIENT_API, id, "retry",
                Map.of("courierId", courierId(courierName), "deliveryDate", date.toString()));
    }

    private static Response cancel(Browser who, long id, Map<String, ?> body) {
        return act(who, CLIENT_API, id, "cancel", body);
    }

    /** From the list in which the dispatcher chooses. */
    private long courierId(String name) {
        for (JsonNode courier : ok(dispatcher.get("/api/couriers"))) {
            if (courier.get("fullName").asText().equals(name)) {
                return id(courier);
            }
        }
        throw new AssertionError("No active courier " + name);
    }

    private static JsonNode card(Browser who, long id) {
        return ok(who.get(CLIENT_API + id));
    }

    private JsonNode track(JsonNode order) {
        return ok(recipient.get(trackPath(order)));
    }

    private static String trackPath(JsonNode order) {
        return "/api/track/" + order.get("trackingToken").asText();
    }

    // --- checks ---

    private static JsonNode ok(Response response) {
        assertThat(response.status()).as(response.text()).isEqualTo(200);
        return response.json();
    }

    private static void assertError(Response response, int status, String code) {
        assertThat(response.status()).as(response.text()).isEqualTo(status);
        assertThat(response.json().get("code").asText()).isEqualTo(code);
    }

    private static void assertFieldError(Response response, String field) {
        assertError(response, 400, "VALIDATION_ERROR");
        assertThat(response.json().get("fieldErrors")).extracting(e -> e.get("field").asText()).containsExactly(field);
    }

    /** Rows like "ASSIGNED -> CANCELLED by DISPATCHER, courier, REASON: comment", without empty parts. */
    private static void assertHistory(JsonNode card, String... expected) {
        assertThat(card.get("history")).extracting(row -> {
            String text = row.get("fromStatus").asText() + " -> " + row.get("toStatus").asText()
                    + " by " + row.get("changedByRole").asText();
            text += row.get("courierName").isNull() ? "" : ", " + row.get("courierName").asText();
            text += row.get("reason").isNull() ? "" : ", " + row.get("reason").asText();
            return text + (row.get("comment").isNull() ? "" : ": " + row.get("comment").asText());
        }).containsExactly(expected);
    }

    private static List<String> numbers(JsonNode orders) {
        return orders.findValuesAsText("number");
    }

    private static String number(JsonNode order) {
        return order.get("number").asText();
    }

    private static String status(JsonNode order) {
        return order.get("status").asText();
    }

    private static long id(JsonNode node) {
        return node.get("id").asLong();
    }
}
