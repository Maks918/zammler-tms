package kz.tms.order;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static kz.tms.order.OrderStatus.ASSIGNED;
import static kz.tms.order.OrderStatus.CANCELLED;
import static kz.tms.order.OrderStatus.CREATED;
import static kz.tms.order.OrderStatus.DELIVERED;
import static kz.tms.order.OrderStatus.DELIVERY_FAILED;
import static kz.tms.order.OrderStatus.PICKED_UP;
import static kz.tms.order.OrderStatus.RETURNED;
import static kz.tms.order.OrderStatus.RETURNING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Courier rows of the transition table, the delivery code and visibility, §4, §5, §8. */
class CourierActionsTest extends OrderApiTestBase {

    static final Instant LATER = NOW.plusSeconds(600);

    static final Map<String, OrderStatus> ALLOWED = Map.of(
            "pickup", ASSIGNED,
            "deliver", PICKED_UP,
            "fail", PICKED_UP,
            "returned", RETURNING);

    // --- transition table

    @ParameterizedTest(name = "{0}: {1} -> {2}")
    @CsvSource({
            "pickup,   ASSIGNED,  PICKED_UP,       1,",
            "deliver,  PICKED_UP, DELIVERED,       1,",
            "fail,     PICKED_UP, DELIVERY_FAILED, 2, NO_ANSWER",
            "returned, RETURNING, RETURNED,        1,"})
    void allowedTransition(String action, OrderStatus from, OrderStatus to, int attemptCount, String reason)
            throws Exception {
        JsonNode before = orderIn(from);
        clock.now = LATER;

        JsonNode answer = read(act(COURIER, action, before).andExpect(status().isOk()));
        assertThat(answer.get("status").asText()).isEqualTo(to.name());
        assertThat(answer.get("version").asInt()).isEqualTo(before.get("version").asInt() + 1);

        JsonNode after = card(DISPATCHER, before);
        assertThat(after.get("status").asText()).isEqualTo(to.name());
        assertThat(after.get("version")).isEqualTo(answer.get("version"));
        assertThat(after.get("attemptCount").asInt()).isEqualTo(attemptCount);
        assertThat(after.get("courierName").asText()).isEqualTo("Арман");
        assertThat(text(after, "deliveredAt")).isEqualTo(to == DELIVERED ? LATER.toString() : null);

        assertThat(after.get("history")).hasSize(2);
        JsonNode row = after.get("history").get(1);
        assertThat(row.get("fromStatus").asText()).isEqualTo(from.name());
        assertThat(row.get("toStatus").asText()).isEqualTo(to.name());
        assertThat(row.get("changedAt").asText()).isEqualTo(LATER.toString());
        assertThat(row.get("changedByName").asText()).isEqualTo("Арман");
        assertThat(row.get("courierName").asText()).isEqualTo("Арман");
        assertThat(text(row, "reason")).isEqualTo(reason);
    }

    /** An order in CREATED has no courier, so nobody can reach it: see foreignOrderIsNotFound. */
    static Stream<Arguments> forbiddenPairs() {
        return ALLOWED.entrySet().stream().flatMap(entry ->
                EnumSet.complementOf(EnumSet.of(entry.getValue(), CREATED)).stream()
                        .map(from -> Arguments.of(entry.getKey(), from)));
    }

    @ParameterizedTest(name = "{0} from {1}")
    @MethodSource("forbiddenPairs")
    void everyOtherPairIsRejected(String action, OrderStatus from) throws Exception {
        JsonNode before = orderIn(from);
        if (from == CANCELLED) {
            setCourier(before, COURIER);
            before = card(DISPATCHER, before);
        }
        act(COURIER, action, before)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));
        assertThat(card(DISPATCHER, before)).isEqualTo(before);
    }

    // --- visibility

    @Test
    void foreignOrderIsNotFound() throws Exception {
        JsonNode created = orderIn(CREATED);
        JsonNode foreign = orderIn(PICKED_UP);
        setCourier(foreign, COURIER2);
        foreign = card(DISPATCHER, foreign);

        for (JsonNode order : List.of(created, foreign)) {
            mvc.perform(get(courierPath(order)).session(session(COURIER)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Заказ не найден"));
            for (String action : ALLOWED.keySet()) {
                act(COURIER, action, order).andExpect(status().isNotFound());
            }
            assertThat(card(DISPATCHER, order)).isEqualTo(order);
        }
        assertThat(ids(COURIER, "")).isEmpty();
    }

    @Test
    void reassignedOrderDisappearsFromTheFirstCourier() throws Exception {
        JsonNode order = orderIn(ASSIGNED);
        mvc.perform(get(courierPath(order)).session(session(COURIER))).andExpect(status().isOk());

        send(DISPATCHER, path("assign", order), Map.of("version", 0, "courierId", userId(COURIER2)))
                .andExpect(status().isOk());

        mvc.perform(get(courierPath(order)).session(session(COURIER))).andExpect(status().isNotFound());
        mvc.perform(get(courierPath(order)).session(session(COURIER2))).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {SHOP1, DISPATCHER, ADMIN})
    void otherRolesAreForbidden(String who) throws Exception {
        mvc.perform(get("/api/courier/orders").session(session(who))).andExpect(status().isForbidden());
        for (var entry : ALLOWED.entrySet()) {
            JsonNode before = orderIn(entry.getValue());
            mvc.perform(get(courierPath(before)).session(session(who))).andExpect(status().isForbidden());
            act(who, entry.getKey(), before).andExpect(status().isForbidden());
            assertThat(card(DISPATCHER, before)).isEqualTo(before);
        }
    }

    /** The full list of fields: neither the code nor the tracking token, whose page shows the code. */
    @Test
    void courierNeverGetsTheDeliveryCode() throws Exception {
        JsonNode order = orderIn(ASSIGNED);
        List<JsonNode> answers = new ArrayList<>();
        answers.add(read(mvc.perform(get("/api/courier/orders").session(session(COURIER)))).get(0));
        answers.add(read(mvc.perform(get(courierPath(order)).session(session(COURIER)))));
        answers.add(read(act(COURIER, "pickup", order).andExpect(status().isOk())));
        answers.add(read(act(COURIER, "deliver", card(DISPATCHER, order)).andExpect(status().isOk())));
        answers.add(read(act(COURIER, "fail", orderIn(PICKED_UP)).andExpect(status().isOk())));
        answers.add(read(act(COURIER, "returned", orderIn(RETURNING)).andExpect(status().isOk())));

        for (JsonNode answer : answers) {
            assertThat(answer.fieldNames()).toIterable().containsExactlyInAnyOrder(
                    "id", "number", "version", "status", "senderName", "senderPhone", "pickupAddress",
                    "recipientName", "recipientPhone", "deliveryAddress", "deliveryDate", "windowFrom", "windowTo",
                    "description", "weightKg", "comment", "attemptCount", "codeAttemptsLeft", "deliveredAt");
        }
        String wrong = deliver(orderIn(PICKED_UP), null).andReturn().getResponse().getContentAsString();
        assertThat(wrong).doesNotContain("deliveryCode", "trackingToken");
    }

    // --- version

    @ParameterizedTest
    @ValueSource(strings = {"pickup", "deliver", "fail", "returned"})
    void versionIsChecked(String action) throws Exception {
        JsonNode before = orderIn(ALLOWED.get(action));
        Map<String, Object> body = body(action, before);
        body.put("version", before.get("version").asInt() + 1);
        expectOrderChanged(send(COURIER, courierPath(before) + "/" + action, body));

        body.remove("version");
        expectFieldError(send(COURIER, courierPath(before) + "/" + action, body),
                "version", "Не указана версия заказа");
        assertThat(card(DISPATCHER, before)).isEqualTo(before);
    }

    // --- delivery code

    @Test
    void wrongCodesAreCountedAndLockDelivery() throws Exception {
        JsonNode order = orderIn(PICKED_UP);

        for (int left = 4; left > 0; left--) {
            String message = "Неверный код. Осталось попыток: " + left;
            deliver(order, wrongCode(order))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("WRONG_CODE"))
                    .andExpect(jsonPath("$.message").value(message))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("code"))
                    .andExpect(jsonPath("$.fieldErrors[0].message").value(message));
            assertThat(savedCodeAttempts(order)).isEqualTo(5 - left);
            mvc.perform(get(courierPath(order)).session(session(COURIER)))
                    .andExpect(jsonPath("$.codeAttemptsLeft").value(left));
        }

        expectLocked(deliver(order, wrongCode(order)));
        assertThat(savedCodeAttempts(order)).isEqualTo(5);
        // Now even the right code does not help, and the counter stops
        expectLocked(deliver(order, code(order)));
        expectLocked(deliver(order, wrongCode(order)));
        assertThat(savedCodeAttempts(order)).isEqualTo(5);

        JsonNode locked = card(DISPATCHER, order);
        assertThat(locked.get("status").asText()).isEqualTo("PICKED_UP");
        assertThat(locked.get("version")).isEqualTo(order.get("version"));
        assertThat(locked.get("history")).hasSize(1);
    }

    @Test
    void dispatcherUnlocksDelivery() throws Exception {
        JsonNode locked = orderIn(PICKED_UP, "code_attempts = 5");
        expectLocked(deliver(locked, code(locked)));

        JsonNode unlocked = read(send(DISPATCHER, path("reset-code-attempts", locked), Map.of("version", 0))
                .andExpect(status().isOk()));
        assertThat(savedCodeAttempts(locked)).isZero();
        deliver(unlocked, code(unlocked)).andExpect(status().isOk());
    }

    @Test
    void rightCodeWorksAfterWrongOneWithTheSameVersion() throws Exception {
        JsonNode order = orderIn(PICKED_UP);
        deliver(order, wrongCode(order)).andExpect(status().isBadRequest());
        deliver(order, " " + code(order) + " ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"));
        assertThat(savedCodeAttempts(order)).isEqualTo(1);
    }

    @Test
    void inputThatIsNotACodeIsNotCounted() throws Exception {
        JsonNode order = orderIn(PICKED_UP);
        for (String input : new String[]{null, "", "123", "12345", "12a4", "١٢٣٤"}) {
            expectFieldError(deliver(order, input), "code", "Введите 4 цифры кода");
        }
        assertThat(savedCodeAttempts(order)).isZero();
    }

    @Test
    void parallelGuessesDoNotGiveExtraAttempts() throws Exception {
        JsonNode order = orderIn(PICKED_UP);
        String wrong = wrongCode(order);
        session(COURIER);

        var requests = IntStream.range(0, 12).mapToObj(i -> CompletableFuture.supplyAsync(() -> {
            try {
                return json.readTree(deliver(order, wrong).andReturn().getResponse().getContentAsByteArray())
                        .get("code").asText();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        })).toList();
        List<String> codes = requests.stream().map(CompletableFuture::join).toList();

        assertThat(codes).filteredOn("WRONG_CODE"::equals).hasSize(4);
        assertThat(codes).filteredOn("CODE_LOCKED"::equals).hasSize(8);
        assertThat(savedCodeAttempts(order)).isEqualTo(5);
    }

    // --- failed delivery

    @ParameterizedTest
    @EnumSource(value = FailReason.class, names = "OTHER", mode = EnumSource.Mode.EXCLUDE)
    void failWithReason(FailReason reason) throws Exception {
        JsonNode order = orderIn(PICKED_UP);
        fail(order, reason.name(), null).andExpect(status().isOk());
        assertThat(card(DISPATCHER, order).get("history").get(1).get("reason").asText()).isEqualTo(reason.name());
    }

    @Test
    void failReasonIsRequired() throws Exception {
        JsonNode before = orderIn(PICKED_UP);
        expectFieldError(fail(before, null, "Комментарий"), "reason", "Укажите причину");
        fail(before, "TIRED", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        assertThat(card(DISPATCHER, before)).isEqualTo(before);
    }

    @Test
    void otherReasonNeedsComment() throws Exception {
        JsonNode before = orderIn(PICKED_UP);
        expectFieldError(fail(before, "OTHER", " "), "comment", "Опишите причину в комментарии");
        expectFieldError(fail(before, "OTHER", "ы".repeat(1001)), "comment", "Не больше 1000 символов");
        assertThat(card(DISPATCHER, before)).isEqualTo(before);

        fail(before, "OTHER", " Лифт сломан ").andExpect(status().isOk());
        assertThat(card(DISPATCHER, before).get("history").get(1).get("comment").asText()).isEqualTo("Лифт сломан");
    }

    @Test
    void lockedCodeDoesNotStopFailing() throws Exception {
        fail(orderIn(PICKED_UP, "code_attempts = 5"), "REFUSED", null).andExpect(status().isOk());
    }

    // --- list

    @Test
    void listShowsTodayInAlmatyByDefault() throws Exception {
        long late = id(orderIn(ASSIGNED, "window_from = '15:00', window_to = '16:00'"));
        long early = id(orderIn(ASSIGNED));
        long cancelled = id(orderIn(CANCELLED));
        jdbc.update("update orders set courier_id = ?, window_from = '11:00' where id = ?", userId(COURIER), cancelled);
        long tomorrow = id(orderIn(ASSIGNED, "delivery_date = '2027-01-01'"));

        assertThat(ids(COURIER, "")).containsExactly(early, cancelled, late);
        assertThat(ids(COURIER, "?date=2026-12-31")).containsExactly(early, cancelled, late);
        assertThat(ids(COURIER, "?date=2027-01-01")).containsExactly(tomorrow);
        assertThat(ids(COURIER2, "")).isEmpty();

        // 00:00 on 01.01 in Almaty, still 31.12 in UTC; yesterday's orders are now overdue
        clock.now = Instant.parse("2026-12-31T19:00:00Z");
        assertThat(ids(COURIER, "")).containsExactly(early, late, tomorrow);
    }

    @Test
    void todayListIncludesUnfinishedOrdersOfEarlierDays() throws Exception {
        List<Long> unfinished = new ArrayList<>();
        for (OrderStatus status : List.of(ASSIGNED, PICKED_UP, RETURNING, DELIVERED, DELIVERY_FAILED, RETURNED)) {
            long id = id(orderIn(status, "delivery_date = '2026-12-30'"));
            if (EnumSet.of(ASSIGNED, PICKED_UP, RETURNING).contains(status)) {
                unfinished.add(id);
            }
        }
        assertThat(ids(COURIER, "")).containsExactlyElementsOf(unfinished);
        assertThat(ids(COURIER, "?date=2026-12-30")).hasSize(6);
        assertThat(ids(COURIER, "?date=2027-01-01")).isEmpty();
    }

    @Test
    void badDateIsBadRequest() throws Exception {
        mvc.perform(get("/api/courier/orders?date=31.12.2026").session(session(COURIER)))
                .andExpect(status().isBadRequest());
    }

    // --- helpers

    private static String courierPath(JsonNode order) {
        return "/api/courier/orders/" + id(order);
    }

    private static String path(String action, JsonNode order) {
        return "/api/orders/" + id(order) + "/" + action;
    }

    private static long id(JsonNode order) {
        return order.get("id").asLong();
    }

    private ResultActions act(String who, String action, JsonNode order) throws Exception {
        return send(who, courierPath(order) + "/" + action, body(action, order));
    }

    /** A valid body of the action. */
    private Map<String, Object> body(String action, JsonNode order) {
        Map<String, Object> body = new HashMap<>();
        body.put("version", order.get("version").asInt());
        if (action.equals("deliver")) {
            body.put("code", code(order));
        } else if (action.equals("fail")) {
            body.put("reason", "NO_ANSWER");
        }
        return body;
    }

    private ResultActions deliver(JsonNode order, String code) throws Exception {
        Map<String, Object> body = body("deliver", order);
        body.put("code", code);
        return send(COURIER, courierPath(order) + "/deliver", body);
    }

    private ResultActions fail(JsonNode order, String reason, String comment) throws Exception {
        Map<String, Object> body = body("fail", order);
        body.put("reason", reason);
        body.put("comment", comment);
        return send(COURIER, courierPath(order) + "/fail", body);
    }

    private static String code(JsonNode order) {
        return order.get("deliveryCode").asText();
    }

    private static String wrongCode(JsonNode order) {
        return code(order).equals("0000") ? "0001" : "0000";
    }

    /** Straight from the database, not from the application. */
    private int savedCodeAttempts(JsonNode order) {
        return jdbc.queryForObject("select code_attempts from orders where id = ?", Integer.class, id(order));
    }

    private void setCourier(JsonNode order, String email) {
        jdbc.update("update orders set courier_id = ? where id = ?", userId(email), id(order));
    }

    private List<Long> ids(String who, String query) throws Exception {
        List<Long> ids = new ArrayList<>();
        read(mvc.perform(get("/api/courier/orders" + query).session(session(who))).andExpect(status().isOk()))
                .forEach(order -> ids.add(id(order)));
        return ids;
    }

    private static void expectLocked(ResultActions result) throws Exception {
        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CODE_LOCKED"))
                .andExpect(jsonPath("$.message").value(
                        "Вручение заблокировано: слишком много неверных кодов. Свяжитесь с диспетчером"))
                .andExpect(jsonPath("$.fieldErrors", hasSize(0)));
    }
}
