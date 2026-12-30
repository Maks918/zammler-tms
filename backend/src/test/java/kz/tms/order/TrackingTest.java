package kz.tms.order;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.EnumSet;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The public tracking link: what it shows and, above all, what it does not. All requests are without login. */
class TrackingTest extends OrderApiTestBase {

    @ParameterizedTest
    @EnumSource(OrderStatus.class)
    void onlyAllowedFieldsInEveryStatus(OrderStatus status) throws Exception {
        JsonNode order = orderIn(status);
        jdbc.update("""
                insert into order_status_history (order_id, from_status, to_status, changed_by, changed_at, reason, comment)
                values (?, 'PICKED_UP', 'DELIVERY_FAILED', ?, now(), 'WRONG_ADDRESS', 'Внутренняя заметка')
                """, order.get("id").asLong(), userId(DISPATCHER));

        JsonNode tracked = track(order);

        // Exactly these fields: a new one must be added here on purpose
        assertThat(tracked.fieldNames()).toIterable().containsExactlyInAnyOrder("number", "status", "deliveryDate",
                "windowFrom", "windowTo", "courierName", "deliveryCode", "history");
        assertThat(tracked.get("history")).hasSize(2).allSatisfy(row ->
                assertThat(row.fieldNames()).toIterable().containsExactlyInAnyOrder("status", "changedAt"));

        assertThat(tracked.get("number")).isEqualTo(order.get("number"));
        assertThat(tracked.get("status").asText()).isEqualTo(status.name());
        assertThat(tracked.get("deliveryDate").asText()).isEqualTo("2026-12-31");
        assertThat(tracked.get("windowFrom").asText()).isEqualTo("10:00");
        assertThat(tracked.get("windowTo").asText()).isEqualTo("12:30");
        boolean hasCourier = status != OrderStatus.CREATED && status != OrderStatus.CANCELLED;
        assertThat(text(tracked, "courierName")).isEqualTo(hasCourier ? "Арман" : null);
        boolean showsCode = EnumSet.of(OrderStatus.CREATED, OrderStatus.ASSIGNED, OrderStatus.PICKED_UP,
                OrderStatus.DELIVERY_FAILED).contains(status);
        assertThat(text(tracked, "deliveryCode")).isEqualTo(showsCode ? order.get("deliveryCode").asText() : null);

        assertThat(tracked.toString()).doesNotContain("+7", "Склад", "Толе би", "Сатпаева", "Айгерим", "Коробка",
                "Позвонить за час", "WRONG_ADDRESS", "Внутренняя заметка", "Магазин", "Диспетчер");
    }

    @Test
    void historyWithoutInternalRows() throws Exception {
        JsonNode order = create(SHOP1, form());
        String path = "/api/orders/" + order.get("id").asLong();
        for (String courier : new String[]{COURIER, COURIER2}) {
            send(DISPATCHER, path + "/assign", Map.of("courierId", userId(courier),
                    "version", card(DISPATCHER, order).get("version").asInt())).andExpect(status().isOk());
        }
        send(COURIER2, "/api/courier/orders/" + order.get("id").asLong() + "/pickup",
                Map.of("version", card(DISPATCHER, order).get("version").asInt())).andExpect(status().isOk());
        send(DISPATCHER, path + "/reset-code-attempts",
                Map.of("version", card(DISPATCHER, order).get("version").asInt())).andExpect(status().isOk());

        assertThat(card(DISPATCHER, order).get("history")).hasSize(5);
        JsonNode tracked = track(order);
        assertThat(tracked.get("history")).extracting(row -> row.get("status").asText())
                .containsExactly("CREATED", "ASSIGNED", "PICKED_UP");
        assertThat(tracked.get("history").get(0).get("changedAt").asText()).isEqualTo(NOW.toString());
        assertThat(tracked.get("courierName").asText()).isEqualTo("Дана");
    }

    @ParameterizedTest
    @ValueSource(strings = {"00000000-0000-4000-8000-000000000000", "not-a-uuid", "TMS-000001", "1"})
    void unknownToken(String token) throws Exception {
        create(SHOP1, form());
        mvc.perform(get("/api/track/{token}", token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Заказ не найден"));
    }

    @Test
    void orderNumberAndIdAreNotKeys() throws Exception {
        JsonNode order = create(SHOP1, form());
        mvc.perform(get("/api/track/" + order.get("number").asText())).andExpect(status().isNotFound());
        mvc.perform(get("/api/track/" + order.get("id").asLong())).andExpect(status().isNotFound());
    }
}
