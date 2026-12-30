package kz.tms.order;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import static kz.tms.order.OrderStatus.ASSIGNED;
import static kz.tms.order.OrderStatus.CANCELLED;
import static kz.tms.order.OrderStatus.CREATED;
import static kz.tms.order.OrderStatus.DELIVERY_FAILED;
import static kz.tms.order.OrderStatus.PICKED_UP;
import static kz.tms.order.OrderStatus.RETURNING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Dispatcher (and client cancel) rows of the transition table, §5 and §8. */
class DispatcherActionsTest extends OrderApiTestBase {

    static final Instant LATER = NOW.plusSeconds(600);

    /** Statuses each action is allowed from, for a dispatcher. */
    static final Map<String, Set<OrderStatus>> ALLOWED = Map.of(
            "assign", EnumSet.of(CREATED, ASSIGNED),
            "unassign", EnumSet.of(ASSIGNED),
            "cancel", EnumSet.of(CREATED, ASSIGNED),
            "retry", EnumSet.of(DELIVERY_FAILED),
            "return", EnumSet.of(DELIVERY_FAILED),
            "reset-code-attempts", EnumSet.of(PICKED_UP));

    @Autowired
    TransactionTemplate transaction;

    // --- transition table

    /** The order starts with COURIER (if the status has one); assign and retry choose COURIER2. */
    @ParameterizedTest(name = "{0}: {1} -> {3} by {2}")
    @CsvSource({
            // action, from, who, to, courier after, courier in history, reason
            "assign,   CREATED,         dispatcher@tms.local, ASSIGNED,  Дана,  Дана,",
            "assign,   ASSIGNED,        dispatcher@tms.local, ASSIGNED,  Дана,  Дана,",
            "unassign, ASSIGNED,        dispatcher@tms.local, CREATED,   ,      Арман,",
            "cancel,   CREATED,         shop1@tms.local,      CANCELLED, ,      ,      DUPLICATE",
            "cancel,   CREATED,         dispatcher@tms.local, CANCELLED, ,      ,      DUPLICATE",
            "cancel,   ASSIGNED,        dispatcher@tms.local, CANCELLED, Арман, Арман, DUPLICATE",
            "retry,    DELIVERY_FAILED, dispatcher@tms.local, ASSIGNED,  Дана,  Дана,",
            "return,   DELIVERY_FAILED, dispatcher@tms.local, RETURNING, Арман, Арман,",
            "reset-code-attempts, PICKED_UP, dispatcher@tms.local, PICKED_UP, Арман, Арман, CODE_ATTEMPTS_RESET"})
    void allowedTransition(String action, OrderStatus from, String who, OrderStatus to,
                           String courierAfter, String courierInHistory, String reason) throws Exception {
        JsonNode before = orderIn(from);
        clock.now = LATER;

        JsonNode after = read(act(who, action, before).andExpect(status().isOk()));

        assertThat(after.get("status").asText()).isEqualTo(to.name());
        assertThat(after.get("version").asInt()).isEqualTo(before.get("version").asInt() + 1);
        assertThat(after.get("updatedAt").asText()).isEqualTo(LATER.toString());
        assertThat(text(after, "courierName")).isEqualTo(courierAfter);

        assertThat(after.get("history")).hasSize(2);
        JsonNode row = after.get("history").get(1);
        assertThat(row.get("fromStatus").asText()).isEqualTo(from.name());
        assertThat(row.get("toStatus").asText()).isEqualTo(to.name());
        assertThat(row.get("changedAt").asText()).isEqualTo(LATER.toString());
        assertThat(row.get("changedByRole").asText()).isEqualTo(who.equals(SHOP1) ? "CLIENT" : "DISPATCHER");
        assertThat(text(row, "courierName")).isEqualTo(courierInHistory);
        assertThat(text(row, "reason")).isEqualTo(reason);

        assertThat(card(DISPATCHER, before)).isEqualTo(after);
    }

    static Stream<Arguments> forbiddenPairs() {
        var dispatcher = ALLOWED.entrySet().stream().flatMap(entry ->
                EnumSet.complementOf(EnumSet.copyOf(entry.getValue())).stream()
                        .map(from -> Arguments.of(DISPATCHER, entry.getKey(), from)));
        var client = EnumSet.complementOf(EnumSet.of(CREATED)).stream()
                .map(from -> Arguments.of(SHOP1, "cancel", from));
        return Stream.concat(dispatcher, client);
    }

    @ParameterizedTest(name = "{1} from {2} by {0}")
    @MethodSource("forbiddenPairs")
    void everyOtherPairIsRejected(String who, String action, OrderStatus from) throws Exception {
        JsonNode before = orderIn(from);
        act(who, action, before)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_TRANSITION"))
                .andExpect(jsonPath("$.message").value("Действие недоступно: заказ в статусе «" + from.label() + "»"));
        assertThat(card(DISPATCHER, before)).isEqualTo(before);
    }

    // --- who may do it

    static Stream<Arguments> foreignRoles() {
        return ALLOWED.keySet().stream().flatMap(action -> Stream.of(SHOP1, COURIER, ADMIN)
                .filter(who -> !(who.equals(SHOP1) && action.equals("cancel")))
                .map(who -> Arguments.of(who, action)));
    }

    @ParameterizedTest(name = "{1} by {0}")
    @MethodSource("foreignRoles")
    void otherRolesAreForbidden(String who, String action) throws Exception {
        JsonNode before = orderIn(ALLOWED.get(action).iterator().next());
        act(who, action, before)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(card(DISPATCHER, before)).isEqualTo(before);
    }

    @Test
    void clientCannotCancelForeignOrder() throws Exception {
        JsonNode before = orderIn(CREATED);
        act(SHOP2, "cancel", before)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Заказ не найден"));
        assertThat(card(DISPATCHER, before)).isEqualTo(before);
    }

    @Test
    void unknownOrderIsNotFound() throws Exception {
        send(DISPATCHER, "/api/orders/999999999/unassign", Map.of("version", 0)).andExpect(status().isNotFound());
    }

    // --- version

    @ParameterizedTest
    @ValueSource(strings = {"assign", "unassign", "cancel", "retry", "return", "reset-code-attempts"})
    void versionIsChecked(String action) throws Exception {
        JsonNode before = orderIn(ALLOWED.get(action).iterator().next());

        Map<String, Object> body = body(action, before);
        body.put("version", before.get("version").asInt() + 1);
        expectOrderChanged(send(DISPATCHER, path(action, before), body));

        body.remove("version");
        expectFieldError(send(DISPATCHER, path(action, before), body), "version", "Не указана версия заказа");
        assertThat(card(DISPATCHER, before)).isEqualTo(before);
    }

    @Test
    void secondActionWithTheSameVersionIsRejected() throws Exception {
        JsonNode seen = orderIn(CREATED);
        act(DISPATCHER, "assign", seen).andExpect(status().isOk());
        expectOrderChanged(act(SHOP1, "cancel", seen));
    }

    /** Both requests read the same version before either of them writes: @Version stops the second one. */
    @Test
    void parallelActionsDoNotOverwriteEachOther() throws Exception {
        JsonNode seen = orderIn(CREATED);
        session(DISPATCHER);
        session(SHOP1);

        List<CompletableFuture<ResultActions>> requests = transaction.execute(tx -> {
            jdbc.queryForList("select id from orders where id = ? for update", seen.get("id").asLong());
            var started = Stream.of(DISPATCHER, SHOP1)
                    .map(who -> CompletableFuture.supplyAsync(() -> {
                        try {
                            return act(who, who.equals(SHOP1) ? "cancel" : "assign", seen);
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                    })).toList();
            waitForBlockedUpdates(2);
            return started;
        });

        List<ResultActions> results = requests.stream().map(CompletableFuture::join).toList();
        assertThat(results).extracting(r -> r.andReturn().getResponse().getStatus())
                .containsExactlyInAnyOrder(200, 409);
        for (ResultActions result : results) {
            if (result.andReturn().getResponse().getStatus() == 409) {
                expectOrderChanged(result);
            }
        }
        assertThat(card(DISPATCHER, seen).get("history")).hasSize(2);
    }

    // --- choice of the courier

    @ParameterizedTest
    @ValueSource(strings = {"assign", "retry"})
    void onlyActiveCourierCanBeAssigned(String action) throws Exception {
        JsonNode before = orderIn(ALLOWED.get(action).iterator().next());
        for (Long id : Arrays.asList(null, -1L, userId(BLOCKED_COURIER), userId(DISPATCHER), userId(SHOP1))) {
            Map<String, Object> body = body(action, before);
            body.put("courierId", id);
            expectFieldError(send(DISPATCHER, path(action, before), body),
                    "courierId", "Выберите активного курьера");
        }
        assertThat(card(DISPATCHER, before)).isEqualTo(before);
    }

    @Test
    void reassignNeedsAnotherCourier() throws Exception {
        JsonNode before = orderIn(ASSIGNED);
        Map<String, Object> body = body("assign", before);
        body.put("courierId", userId(COURIER));
        expectFieldError(send(DISPATCHER, path("assign", before), body), "courierId", "Этот курьер уже назначен");
    }

    // --- cancel

    @ParameterizedTest
    @EnumSource(value = CancelReason.class, names = "OTHER", mode = EnumSource.Mode.EXCLUDE)
    void cancelWithReason(CancelReason reason) throws Exception {
        JsonNode after = read(cancel(orderIn(CREATED), reason.name(), null).andExpect(status().isOk()));
        assertThat(after.get("history").get(1).get("reason").asText()).isEqualTo(reason.name());
    }

    @Test
    void cancelReasonIsRequired() throws Exception {
        JsonNode before = orderIn(CREATED);
        expectFieldError(cancel(before, null, "Комментарий"), "reason", "Укажите причину отмены");
        cancel(before, "BORED", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        assertThat(card(DISPATCHER, before)).isEqualTo(before);
    }

    @Test
    void otherReasonNeedsComment() throws Exception {
        JsonNode before = orderIn(CREATED);
        expectFieldError(cancel(before, "OTHER", null), "comment", "Опишите причину в комментарии");
        expectFieldError(cancel(before, "OTHER", "  "), "comment", "Опишите причину в комментарии");
        expectFieldError(cancel(before, "OTHER", "ы".repeat(1001)), "comment", "Не больше 1000 символов");

        JsonNode after = read(cancel(before, "OTHER", " Передумали ").andExpect(status().isOk()));
        assertThat(after.get("history").get(1).get("comment").asText()).isEqualTo("Передумали");
    }

    // --- retry, return, reset

    @Test
    void retryIsLimitedByThreeAttempts() throws Exception {
        JsonNode second = orderIn(DELIVERY_FAILED, "attempt_count = 2, code_attempts = 5");
        JsonNode after = read(act(DISPATCHER, "retry", second).andExpect(status().isOk()));
        assertThat(after.get("attemptCount").asInt()).isEqualTo(2);
        assertThat(after.get("codeAttempts").asInt()).isEqualTo(5);

        JsonNode third = orderIn(DELIVERY_FAILED, "attempt_count = 3");
        act(DISPATCHER, "retry", third)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ATTEMPTS_EXHAUSTED"));
        assertThat(card(DISPATCHER, third)).isEqualTo(third);
        act(DISPATCHER, "return", third).andExpect(status().isOk());
    }

    @Test
    void retrySetsNewDateAndAllowsTheSameCourier() throws Exception {
        JsonNode before = orderIn(DELIVERY_FAILED);
        Map<String, Object> body = body("retry", before);
        body.put("courierId", userId(COURIER));
        body.put("deliveryDate", "2027-01-02");

        JsonNode after = read(send(DISPATCHER, path("retry", before), body).andExpect(status().isOk()));
        assertThat(after.get("deliveryDate").asText()).isEqualTo("2027-01-02");
        assertThat(after.get("windowFrom")).isEqualTo(before.get("windowFrom"));
        assertThat(after.get("courierName").asText()).isEqualTo("Арман");
    }

    @Test
    void retryDateIsRequiredAndNotBeforeToday() throws Exception {
        JsonNode before = orderIn(DELIVERY_FAILED);
        Map<String, Object> body = body("retry", before);
        body.put("deliveryDate", null);
        expectFieldError(send(DISPATCHER, path("retry", before), body), "deliveryDate", "Укажите дату доставки");
        body.put("deliveryDate", "2026-12-30");
        expectFieldError(send(DISPATCHER, path("retry", before), body),
                "deliveryDate", "Дата доставки не может быть раньше сегодняшней");
        body.put("deliveryDate", "2026-12-31");
        send(DISPATCHER, path("retry", before), body).andExpect(status().isOk());
    }

    @Test
    void codeAttemptsAreReset() throws Exception {
        JsonNode before = orderIn(PICKED_UP, "code_attempts = 5");
        JsonNode after = read(act(DISPATCHER, "reset-code-attempts", before).andExpect(status().isOk()));
        assertThat(before.get("codeAttempts").asInt()).isEqualTo(5);
        assertThat(after.get("codeAttempts").asInt()).isZero();
    }

    // --- couriers

    @Test
    void activeCouriersWithTodayOrders() throws Exception {
        orderIn(ASSIGNED);
        orderIn(ASSIGNED);
        orderIn(PICKED_UP);
        orderIn(ASSIGNED, "delivery_date = '2027-01-01'");
        orderIn(CREATED);

        mvc.perform(get("/api/couriers").session(session(DISPATCHER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(userId(COURIER)))
                .andExpect(jsonPath("$[0].fullName").value("Арман"))
                .andExpect(jsonPath("$[0].phone").value("+77000000004"))
                .andExpect(jsonPath("$[0].todayTotal").value(3))
                .andExpect(jsonPath("$[0].todayByStatus.ASSIGNED").value(2))
                .andExpect(jsonPath("$[0].todayByStatus.PICKED_UP").value(1))
                .andExpect(jsonPath("$[0].todayByStatus.DELIVERED").value(0))
                .andExpect(jsonPath("$[1].fullName").value("Дана"))
                .andExpect(jsonPath("$[1].todayTotal").value(0))
                .andExpect(jsonPath("$[1].todayByStatus.length()").value(OrderStatus.values().length));
    }

    @ParameterizedTest
    @ValueSource(strings = {SHOP1, COURIER, ADMIN})
    void couriersAreOnlyForDispatcher(String who) throws Exception {
        mvc.perform(get("/api/couriers").session(session(who))).andExpect(status().isForbidden());
    }

    // --- helpers

    private JsonNode orderIn(OrderStatus status) throws Exception {
        return orderIn(status, "attempt_count = 1");
    }

    /** Puts an order of SHOP1 straight into the status: courier actions are not a part of this test. */
    private JsonNode orderIn(OrderStatus status, String extra) throws Exception {
        JsonNode created = create(SHOP1, form());
        boolean hasCourier = status != CREATED && status != CANCELLED;
        jdbc.update("update orders set status = ?, courier_id = ?, " + extra + " where id = ?",
                status.name(), hasCourier ? userId(COURIER) : null, created.get("id").asLong());
        return card(DISPATCHER, created);
    }

    private ResultActions act(String who, String action, JsonNode order) throws Exception {
        return send(who, path(action, order), body(action, order));
    }

    private static String path(String action, JsonNode order) {
        return "/api/orders/" + order.get("id").asLong() + "/" + action;
    }

    /** A valid body of the action. */
    private Map<String, Object> body(String action, JsonNode order) {
        Map<String, Object> body = new HashMap<>();
        body.put("version", order.get("version").asInt());
        switch (action) {
            case "assign" -> body.put("courierId", userId(COURIER2));
            case "cancel" -> body.put("reason", "DUPLICATE");
            case "retry" -> {
                body.put("courierId", userId(COURIER2));
                body.put("deliveryDate", "2027-01-01");
            }
            default -> {
            }
        }
        return body;
    }

    private ResultActions cancel(JsonNode order, String reason, String comment) throws Exception {
        Map<String, Object> body = body("cancel", order);
        body.put("reason", reason);
        body.put("comment", comment);
        return send(DISPATCHER, path("cancel", order), body);
    }

    private void waitForBlockedUpdates(int count) {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        while (blockedUpdates() < count) {
            assertThat(Instant.now()).as("both updates must wait for the row").isBefore(deadline);
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private int blockedUpdates() {
        // Inside a transaction PostgreSQL caches pg_stat_activity, so the snapshot is dropped first
        jdbc.execute("select pg_stat_clear_snapshot()");
        return jdbc.queryForObject("select count(*) from pg_stat_activity where wait_event_type = 'Lock'"
                + " and query like 'update orders%'", Integer.class);
    }

    private static String text(JsonNode node, String field) {
        return node.get(field).isNull() ? null : node.get(field).asText();
    }

    private static void expectOrderChanged(ResultActions result) throws Exception {
        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_CHANGED"))
                .andExpect(jsonPath("$.message").value("Заказ изменился, обновите страницу"));
    }

    private static void expectFieldError(ResultActions result, String field, String message) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors", hasSize(1)))
                .andExpect(jsonPath("$.fieldErrors[0].field").value(field))
                .andExpect(jsonPath("$.fieldErrors[0].message").value(message));
    }
}
