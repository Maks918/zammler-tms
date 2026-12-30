package kz.tms.order;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Whole scenarios of §4 through the API only, nothing is changed in the database directly. */
class ScenarioTest extends OrderApiTestBase {

    @Test
    void baseScenario() throws Exception {
        JsonNode order = create(SHOP1, form());
        assertThat(track(order).get("status").asText()).isEqualTo("CREATED");
        mvc.perform(get("/api/orders?status=CREATED").session(session(DISPATCHER)))
                .andExpect(jsonPath("$.items[0].number").value(order.get("number").asText()));
        dispatcher(order, "assign", Map.of("courierId", userId(COURIER)));
        mvc.perform(get("/api/courier/orders").session(session(COURIER)))
                .andExpect(jsonPath("$[0].number").value(order.get("number").asText()));
        courier(COURIER, order, "pickup", Map.of());
        // The recipient opens the link and tells the courier the code from it
        JsonNode onTheWay = track(order);
        assertThat(onTheWay.get("status").asText()).isEqualTo("PICKED_UP");
        assertThat(onTheWay.get("courierName").asText()).isEqualTo("Арман");
        courier(COURIER, order, "deliver", Map.of("code", onTheWay.get("deliveryCode").asText()));
        assertThat(track(order).get("status").asText()).isEqualTo("DELIVERED");

        for (String who : new String[]{SHOP1, DISPATCHER}) {
            JsonNode closed = card(who, order);
            assertThat(closed.get("status").asText()).isEqualTo("DELIVERED");
            assertThat(closed.get("deliveredAt").isNull()).isFalse();
            assertHistory(closed, "CREATED CLIENT", "ASSIGNED DISPATCHER", "PICKED_UP COURIER", "DELIVERED COURIER");
        }
    }

    /** А: three failed attempts with another courier in between, then return to the sender. */
    @Test
    void failedDeliveryAndReturn() throws Exception {
        JsonNode order = create(SHOP1, form());
        dispatcher(order, "assign", Map.of("courierId", userId(COURIER)));
        courier(COURIER, order, "pickup", Map.of());
        courier(COURIER, order, "fail", Map.of("reason", "NOT_HOME"));
        for (int attempt = 2; attempt <= 3; attempt++) {
            dispatcher(order, "retry", Map.of("courierId", userId(COURIER2), "deliveryDate", "2027-01-0" + attempt));
            courier(COURIER2, order, "pickup", Map.of());
            courier(COURIER2, order, "fail", Map.of("reason", "NO_ANSWER"));
        }
        JsonNode failed = card(DISPATCHER, order);
        assertThat(failed.get("attemptCount").asInt()).isEqualTo(3);
        send(DISPATCHER, "/api/orders/" + order.get("id").asLong() + "/retry",
                withVersion(order, Map.of("courierId", userId(COURIER2), "deliveryDate", "2027-01-05")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ATTEMPTS_EXHAUSTED"));

        dispatcher(order, "return", Map.of());
        courier(COURIER2, order, "returned", Map.of());
        assertHistory(card(SHOP1, order), "CREATED CLIENT", "ASSIGNED DISPATCHER",
                "PICKED_UP COURIER", "DELIVERY_FAILED COURIER", "ASSIGNED DISPATCHER",
                "PICKED_UP COURIER", "DELIVERY_FAILED COURIER", "ASSIGNED DISPATCHER",
                "PICKED_UP COURIER", "DELIVERY_FAILED COURIER", "RETURNING DISPATCHER", "RETURNED COURIER");
    }

    /** Б: the client cancels a new order, the dispatcher cancels an assigned one. */
    @Test
    void cancellation() throws Exception {
        JsonNode first = create(SHOP1, form());
        send(SHOP1, "/api/orders/" + first.get("id").asLong() + "/cancel",
                withVersion(first, Map.of("reason", "CLIENT_REQUEST"))).andExpect(status().isOk());
        assertHistory(card(SHOP1, first), "CREATED CLIENT", "CANCELLED CLIENT");

        JsonNode second = create(SHOP1, form());
        dispatcher(second, "assign", Map.of("courierId", userId(COURIER)));
        send(SHOP1, "/api/orders/" + second.get("id").asLong() + "/cancel",
                withVersion(second, Map.of("reason", "CLIENT_REQUEST"))).andExpect(status().isConflict());
        dispatcher(second, "cancel", Map.of("reason", "CLIENT_REQUEST"));
        assertHistory(card(SHOP1, second), "CREATED CLIENT", "ASSIGNED DISPATCHER", "CANCELLED DISPATCHER");
    }

    /** В: five wrong codes, reset by the dispatcher, the right code. */
    @Test
    void wrongCode() throws Exception {
        JsonNode order = create(SHOP1, form());
        String code = order.get("deliveryCode").asText();
        dispatcher(order, "assign", Map.of("courierId", userId(COURIER)));
        courier(COURIER, order, "pickup", Map.of());
        String deliver = "/api/courier/orders/" + order.get("id").asLong() + "/deliver";
        for (int i = 1; i <= 5; i++) {
            send(COURIER, deliver, withVersion(order, Map.of("code", code.equals("1111") ? "2222" : "1111")))
                    .andExpect(jsonPath("$.code").value(i < 5 ? "WRONG_CODE" : "CODE_LOCKED"));
        }
        send(COURIER, deliver, withVersion(order, Map.of("code", code)))
                .andExpect(jsonPath("$.code").value("CODE_LOCKED"));

        dispatcher(order, "reset-code-attempts", Map.of());
        courier(COURIER, order, "deliver", Map.of("code", code));
        assertThat(card(SHOP1, order).get("status").asText()).isEqualTo("DELIVERED");
    }

    private void dispatcher(JsonNode order, String action, Map<String, Object> body) throws Exception {
        send(DISPATCHER, "/api/orders/" + order.get("id").asLong() + "/" + action, withVersion(order, body))
                .andExpect(status().isOk());
    }

    private void courier(String who, JsonNode order, String action, Map<String, Object> body) throws Exception {
        send(who, "/api/courier/orders/" + order.get("id").asLong() + "/" + action, withVersion(order, body))
                .andExpect(status().isOk());
    }

    /** With the version the user sees after reloading the page. */
    private Map<String, Object> withVersion(JsonNode order, Map<String, Object> body) throws Exception {
        Map<String, Object> full = new HashMap<>(body);
        full.put("version", card(DISPATCHER, order).get("version").asInt());
        return full;
    }

    private static void assertHistory(JsonNode card, String... expected) {
        assertThat(card.get("history")).extracting(row ->
                row.get("toStatus").asText() + " " + row.get("changedByRole").asText()).containsExactly(expected);
    }
}
