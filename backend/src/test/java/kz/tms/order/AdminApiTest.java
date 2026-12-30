package kz.tms.order;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** /api/admin/**. Here because it needs orders: a blocked courier must not get them. */
class AdminApiTest extends OrderApiTestBase {

    static final String USERS = "/api/admin/users";
    static final String CLIENTS = "/api/admin/clients";
    private static int counter;

    /** Other tests expect only the demo accounts. */
    @AfterEach
    void deleteCreated() {
        jdbc.execute("truncate order_status_history, orders");
        jdbc.update("delete from users where email like 'new-%'");
        jdbc.update("delete from clients where name like 'Новый%'");
    }

    /** A new email each time: sessions are cached by email. */
    private Map<String, Object> user(String role, Long clientId) {
        Map<String, Object> form = new HashMap<>();
        form.put("email", "new-" + ++counter + "@tms.local");
        form.put("fullName", "Новичок");
        form.put("phone", "8 777 123 45 67");
        form.put("role", role);
        form.put("clientId", clientId);
        form.put("password", "demo123");
        return form;
    }

    private static Map<String, Object> with(Map<String, Object> form, String field, Object value) {
        Map<String, Object> copy = new HashMap<>(form);
        copy.put(field, value);
        return copy;
    }

    private JsonNode createUser(Map<String, Object> form) throws Exception {
        return read(send(ADMIN, USERS, form).andExpect(status().isCreated()));
    }

    private static String path(JsonNode user) {
        return USERS + "/" + user.get("id").asLong();
    }

    @Test
    void listOfUsers() throws Exception {
        JsonNode list = read(mvc.perform(get(USERS).session(session(ADMIN))).andExpect(status().isOk()));

        assertThat(list).extracting(u -> u.get("email").asText()).contains(ADMIN, DISPATCHER, SHOP1, BLOCKED_COURIER);
        assertThat(list).filteredOn(u -> u.get("email").asText().equals(SHOP1)).singleElement().satisfies(u -> {
            assertThat(u.get("role").asText()).isEqualTo("CLIENT");
            assertThat(u.get("clientName").asText()).isEqualTo("Магазин Алма");
        });
        assertThat(list).filteredOn(u -> !u.get("active").asBoolean()).extracting(u -> u.get("email").asText())
                .containsExactly(BLOCKED_COURIER);
        assertThat(list.toString()).doesNotContainIgnoringCase("password").doesNotContain("$2a$");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "DISPATCHER", "COURIER", "CLIENT"})
    void createdUserLogsIn(String role) throws Exception {
        Long clientId = role.equals("CLIENT") ? clientId("Магазин Алма") : null;
        var form = user(role, clientId);
        String email = (String) form.get("email");

        JsonNode created = createUser(with(form, "email", "  " + email.toUpperCase() + " "));

        assertThat(created.get("email").asText()).isEqualTo(email);
        assertThat(created.get("phone").asText()).isEqualTo("+77771234567");
        assertThat(created.get("active").asBoolean()).isTrue();
        login(email, "demo123").andExpect(status().isOk()).andExpect(jsonPath("$.role").value(role))
                .andExpect(jsonPath("$.clientId").value(clientId == null ? null : clientId.intValue()));
    }

    @Test
    void clientRoleRequiresClient() throws Exception {
        expectFieldError(send(ADMIN, USERS, user("CLIENT", null)), "clientId", "Выберите клиента");
        expectFieldError(send(ADMIN, USERS, user("CLIENT", 999_999L)), "clientId", "Выберите клиента");

        JsonNode dispatcher = createUser(user("DISPATCHER", null));
        expectFieldError(put(ADMIN, path(dispatcher), user("CLIENT", null)), "clientId", "Выберите клиента");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "DISPATCHER", "COURIER"})
    void otherRolesMustNotHaveClient(String role) throws Exception {
        String message = "Клиент указывается только для роли «Клиент»";
        Long clientId = clientId("Магазин Алма");
        expectFieldError(send(ADMIN, USERS, user(role, clientId)), "clientId", message);

        JsonNode client = createUser(user("CLIENT", clientId));
        expectFieldError(put(ADMIN, path(client), user(role, clientId)), "clientId", message);
    }

    @Test
    void userFieldsAreChecked() throws Exception {
        JsonNode error = read(send(ADMIN, USERS, Map.of()).andExpect(status().isBadRequest()));
        assertThat(error.get("fieldErrors")).extracting(e -> e.get("field").asText())
                .containsExactlyInAnyOrder("email", "fullName", "role", "password");

        var form = user("COURIER", null);
        expectFieldError(send(ADMIN, USERS, with(form, "email", "нет собаки")), "email", "Неверный email");
        expectFieldError(send(ADMIN, USERS, with(form, "phone", "123")), "phone",
                "Телефон в формате +7 и 10 цифр, например +7 777 123 45 67");
        expectFieldError(send(ADMIN, USERS, with(form, "password", "12345")), "password",
                "Пароль должен быть от 6 до 72 символов (русская буква считается за две)");
    }

    @Test
    void emailIsUnique() throws Exception {
        String message = "Пользователь с таким email уже есть";
        expectFieldError(send(ADMIN, USERS, with(user("COURIER", null), "email", "Admin@TMS.local")), "email", message);

        JsonNode user = createUser(user("COURIER", null));
        expectFieldError(put(ADMIN, path(user), with(user("COURIER", null), "email", ADMIN)), "email", message);
    }

    @Test
    void userIsChanged() throws Exception {
        JsonNode user = createUser(user("COURIER", null));
        Long clientId = clientId("Цветы Медеу");
        var form = with(with(user("CLIENT", clientId), "phone", ""), "fullName", " Другое имя ");
        form.remove("password");

        JsonNode changed = read(put(ADMIN, path(user), form).andExpect(status().isOk()));

        assertThat(changed.get("email").asText()).isEqualTo(form.get("email"));
        assertThat(changed.get("fullName").asText()).isEqualTo("Другое имя");
        assertThat(changed.get("phone").isNull()).isTrue();
        assertThat(changed.get("clientName").asText()).isEqualTo("Цветы Медеу");
        // The password is the same
        login((String) form.get("email"), "demo123").andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CLIENT"));
    }

    @Test
    void blockedUserCannotLogInOrBeAssigned() throws Exception {
        JsonNode courier = createUser(user("COURIER", null));
        String email = courier.get("email").asText();
        long id = courier.get("id").asLong();
        var openSession = session(email);
        JsonNode order = create(SHOP1, form());
        String assign = "/api/orders/" + order.get("id").asLong() + "/assign";
        Map<String, Object> body = Map.of("courierId", id, "version", order.get("version").asInt());

        send(ADMIN, path(courier) + "/block", Map.of()).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        login(email, "demo123").andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("USER_BLOCKED"));
        mvc.perform(get("/api/courier/orders").session(openSession)).andExpect(status().isUnauthorized());
        expectFieldError(send(DISPATCHER, assign, body), "courierId", "Выберите активного курьера");
        assertThat(card(DISPATCHER, order).get("status").asText()).isEqualTo("CREATED");
        assertThat(couriers()).extracting(c -> c.get("id").asLong()).doesNotContain(id);

        send(ADMIN, path(courier) + "/unblock", Map.of()).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
        login(email, "demo123").andExpect(status().isOk());
        assertThat(couriers()).extracting(c -> c.get("id").asLong()).contains(id);
        send(DISPATCHER, assign, body).andExpect(status().isOk());
    }

    private JsonNode couriers() throws Exception {
        return read(mvc.perform(get("/api/couriers").session(session(DISPATCHER))).andExpect(status().isOk()));
    }

    @Test
    void adminCannotLoseOwnAccess() throws Exception {
        String own = USERS + "/" + userId(ADMIN);
        send(ADMIN, own + "/block", Map.of()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SELF_BLOCK"))
                .andExpect(jsonPath("$.message").value("Нельзя заблокировать себя"));
        expectFieldError(put(ADMIN, own, with(user("DISPATCHER", null), "email", ADMIN)),
                "role", "Нельзя изменить свою роль");
        mvc.perform(get(USERS).session(session(ADMIN))).andExpect(status().isOk());

        // Everything else in the own account may be changed; here it stays as it was
        var admin = users.findByEmail(ADMIN).orElseThrow();
        var same = with(with(user("ADMIN", null), "email", ADMIN), "fullName", admin.getFullName());
        same.put("phone", admin.getPhone());
        put(ADMIN, own, same).andExpect(status().isOk());
    }

    @ParameterizedTest
    @EnumSource(OrderStatus.class)
    void courierWithParcelsKeepsRoleButMayBeBlocked(OrderStatus status) throws Exception {
        JsonNode courier = createUser(user("COURIER", null));
        JsonNode order = orderIn(status);
        if (!order.get("courierId").isNull()) {
            jdbc.update("update orders set courier_id = ? where id = ?", courier.get("id").asLong(), order.get("id").asLong());
        }
        boolean inHand = status == OrderStatus.PICKED_UP || status == OrderStatus.DELIVERY_FAILED
                || status == OrderStatus.RETURNING;
        JsonNode list = read(mvc.perform(get(USERS).session(session(ADMIN))));
        assertThat(list).filteredOn(u -> u.get("id").equals(courier.get("id"))).singleElement()
                .satisfies(u -> assertThat(u.get("ordersInHand").asInt()).isEqualTo(inHand ? 1 : 0));

        // The same role is not a change
        put(ADMIN, path(courier), user("COURIER", null)).andExpect(status().isOk());
        var newRole = put(ADMIN, path(courier), user("DISPATCHER", null));
        if (inHand) {
            expectFieldError(newRole, "role", "У курьера есть заказы на руках: 1. Сначала их нужно завершить");
        } else {
            newRole.andExpect(status().isOk());
        }
        send(ADMIN, path(courier) + "/block", Map.of()).andExpect(status().isOk())
                .andExpect(jsonPath("$.ordersInHand").value(inHand ? 1 : 0));
    }

    @Test
    void passwordIsReset() throws Exception {
        JsonNode user = createUser(user("COURIER", null));
        String email = user.get("email").asText();
        expectFieldError(send(ADMIN, path(user) + "/password", Map.of("password", "12345")), "password",
                "Пароль должен быть от 6 до 72 символов (русская буква считается за две)");
        login(email, "demo123").andExpect(status().isOk());

        send(ADMIN, path(user) + "/password", Map.of("password", "другой1")).andExpect(status().isNoContent());

        login(email, "demo123").andExpect(status().isUnauthorized());
        login(email, "другой1").andExpect(status().isOk());
    }

    @Test
    void clientsAreCreatedAndChanged() throws Exception {
        JsonNode client = read(send(ADMIN, CLIENTS, Map.of("name", " Новый клиент ", "contactPhone", "8 701 000 11 22",
                "defaultPickupAddress", "ул. Панфилова, 1")).andExpect(status().isCreated()));
        assertThat(client.get("name").asText()).isEqualTo("Новый клиент");
        assertThat(client.get("contactPhone").asText()).isEqualTo("+77010001122");

        String path = CLIENTS + "/" + client.get("id").asLong();
        put(ADMIN, path, Map.of("name", "Новый клиент 2")).andExpect(status().isOk());

        JsonNode list = read(mvc.perform(get(CLIENTS).session(session(ADMIN))).andExpect(status().isOk()));
        assertThat(list).extracting(c -> c.get("name").asText())
                .containsExactly("Магазин Алма", "Новый клиент 2", "Цветы Медеу");
        assertThat(list.get(1).get("contactPhone").isNull()).isTrue();
        assertThat(list.get(1).get("defaultPickupAddress").isNull()).isTrue();

        String taken = "Клиент с таким названием уже есть";
        expectFieldError(send(ADMIN, CLIENTS, Map.of("name", "Магазин Алма")), "name", taken);
        expectFieldError(put(ADMIN, path, Map.of("name", "Магазин Алма")), "name", taken);
        expectFieldError(send(ADMIN, CLIENTS, Map.of("name", " ")), "name", "Укажите название");
        expectFieldError(send(ADMIN, CLIENTS, Map.of("name", "Новый", "contactPhone", "12")), "contactPhone",
                "Телефон в формате +7 и 10 цифр, например +7 777 123 45 67");
        expectFieldError(send(ADMIN, CLIENTS, Map.of("name", "Новый", "defaultPickupAddress", "а".repeat(501))),
                "defaultPickupAddress", "Не больше 500 символов");
    }

    @ParameterizedTest
    @ValueSource(strings = {DISPATCHER, SHOP1, COURIER})
    void onlyAdminHasAccess(String who) throws Exception {
        String user = USERS + "/" + userId(COURIER2);
        String client = CLIENTS + "/" + clientId("Магазин Алма");
        for (String path : new String[]{USERS, CLIENTS}) {
            mvc.perform(get(path).session(session(who))).andExpect(status().isForbidden());
        }
        for (String path : new String[]{USERS, CLIENTS, user + "/block", user + "/unblock", user + "/password"}) {
            send(who, path, Map.of("password", "hacked1", "name", "Новый")).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
        put(who, user, user("ADMIN", null)).andExpect(status().isForbidden());
        put(who, client, Map.of("name", "Новый")).andExpect(status().isForbidden());

        login(COURIER2, "demo123").andExpect(status().isOk()).andExpect(jsonPath("$.role").value("COURIER"));
    }

    @Test
    void unknownIds() throws Exception {
        for (String action : new String[]{"/block", "/unblock", "/password"}) {
            send(ADMIN, USERS + "/999999" + action, Map.of("password", "demo123")).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Пользователь не найден"));
        }
        put(ADMIN, USERS + "/999999", user("COURIER", null)).andExpect(status().isNotFound());
        put(ADMIN, CLIENTS + "/999999", Map.of("name", "Новый")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Клиент не найден"));
    }
}
