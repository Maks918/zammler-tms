package kz.tms.auth;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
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
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Login, sessions, CSRF and access by role, with the demo accounts from §10. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@Testcontainers
class AuthTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    MockMvc mvc;
    @Autowired
    UserRepository users;
    @Autowired
    PasswordEncoder passwordEncoder;

    /** A user that a test may change; demo accounts stay as they are. */
    User temp;

    @BeforeEach
    void createTempUser() {
        temp = new User();
        temp.setEmail("temp-" + System.nanoTime() + "@tms.local");
        temp.setPasswordHash(passwordEncoder.encode("demo123"));
        temp.setFullName("Временный");
        temp.setRole(Role.COURIER);
        temp.setCreatedAt(Instant.now());
        temp = users.save(temp);
    }

    @ParameterizedTest
    @CsvSource({
            "admin@tms.local, ADMIN,",
            "dispatcher@tms.local, DISPATCHER,",
            "shop1@tms.local, CLIENT, Магазин Алма",
            "shop2@tms.local, CLIENT, Цветы Медеу",
            "courier1@tms.local, COURIER,",
            "courier2@tms.local, COURIER,"})
    void everyRoleCanLogIn(String email, String role, String clientName) throws Exception {
        var result = login(email, "demo123")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.role").value(role))
                .andReturn();
        String loginBody = result.getResponse().getContentAsString();
        assertThat(loginBody).doesNotContainIgnoringCase("password");
        assertThat(JsonPath.<String>read(loginBody, "$.clientName")).isEqualTo(clientName);

        String meBody = mvc.perform(get("/api/me").session((MockHttpSession) result.getRequest().getSession()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(meBody).isEqualTo(loginBody);
    }

    @Test
    void clientGetsDefaultsForNewOrder() throws Exception {
        login("shop1@tms.local", "demo123")
                .andExpect(jsonPath("$.clientPickupAddress").value("Алматы, пр. Абая, 10"))
                .andExpect(jsonPath("$.clientContactPhone").value("+77000000001"));
        login("dispatcher@tms.local", "demo123")
                .andExpect(jsonPath("$.clientPickupAddress").value(nullValue()))
                .andExpect(jsonPath("$.clientContactPhone").value(nullValue()));
    }

    @Test
    void emailIgnoresCaseAndSpaces() throws Exception {
        login(" Admin@TMS.local ", "demo123").andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({
            "admin@tms.local, wrong",
            "nobody@tms.local, demo123",
            // the wrong password must not reveal that the account is blocked
            "courier3@tms.local, wrong"})
    void wrongCredentialsAreRejected(String email, String password) throws Exception {
        expectError(login(email, password), 401, "BAD_CREDENTIALS", "Неверный email или пароль");
    }

    @Test
    void blockedUserCannotLogIn() throws Exception {
        var result = login("courier3@tms.local", "demo123");
        expectError(result, 403, "USER_BLOCKED", "Учётная запись заблокирована");
        assertThat(result.andReturn().getRequest().getSession(false)).isNull();
    }

    @Test
    void emptyLoginFormShowsFieldErrors() throws Exception {
        mvc.perform(withCsrf(json(post("/api/auth/login"), "{}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors", hasSize(2)))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='email')].message").value("Укажите email"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='password')].message").value("Укажите пароль"));
    }

    @Test
    void loginIssuesNewSessionIdAndCsrfToken() throws Exception {
        var session = new MockHttpSession();
        String idBefore = session.getId();
        var result = mvc.perform(withCsrf(loginRequest("admin@tms.local", "demo123")).session(session))
                .andExpect(status().isOk()).andReturn();
        assertThat(result.getRequest().getSession().getId()).isNotEqualTo(idBefore);
        assertThat(lastCsrfCookie(result.getResponse().getCookies())).isNotEmpty().isNotEqualTo("token");
    }

    @Test
    void logoutClosesSessionAndIssuesNewCsrfToken() throws Exception {
        var session = sessionOf("admin@tms.local");
        var result = mvc.perform(withCsrf(post("/api/auth/logout")).session(session))
                .andExpect(status().isNoContent()).andReturn();
        assertThat(session.isInvalid()).isTrue();
        assertThat(lastCsrfCookie(result.getResponse().getCookies())).isNotEmpty().isNotEqualTo("token");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/me", "/api/orders", "/api/admin/users", "/api/courier/orders", "/api/unknown"})
    void closedPathsRequireLogin(String path) throws Exception {
        var result = mvc.perform(get(path));
        expectError(result, 401, "UNAUTHORIZED", "Войдите в систему");
        assertThat(result.andReturn().getRequest().getSession(false)).isNull();
    }

    @Test
    void trackingIsOpenWithoutLogin() throws Exception {
        // The endpoint comes in a later step: 404, not 401
        expectError(mvc.perform(get("/api/track/00000000-0000-0000-0000-000000000000")),
                404, "NOT_FOUND", "Не найдено");
    }

    @ParameterizedTest
    @CsvSource({
            "dispatcher@tms.local, /api/admin/users",
            "shop1@tms.local, /api/admin/users",
            "courier1@tms.local, /api/admin/users",
            "admin@tms.local, /api/courier/orders",
            "dispatcher@tms.local, /api/courier/orders",
            "shop1@tms.local, /api/courier/orders"})
    void foreignSectionIsForbidden(String email, String path) throws Exception {
        expectError(mvc.perform(get(path).session(sessionOf(email))), 403, "FORBIDDEN", "Недостаточно прав");
    }

    @ParameterizedTest
    @CsvSource({
            "admin@tms.local, /api/admin/unknown",
            "courier1@tms.local, /api/courier/unknown"})
    void ownSectionIsOpen(String email, String path) throws Exception {
        // Passes the role check and gets to "no such path"
        expectError(mvc.perform(get(path).session(sessionOf(email))), 404, "NOT_FOUND", "Не найдено");
    }

    @Test
    void postWithoutCsrfTokenIsForbidden() throws Exception {
        String message = "Страница устарела, обновите её";
        expectError(mvc.perform(loginRequest("admin@tms.local", "demo123")), 403, "CSRF_INVALID", message);

        var session = sessionOf("admin@tms.local");
        expectError(mvc.perform(post("/api/auth/logout").session(session)), 403, "CSRF_INVALID", message);
        mvc.perform(get("/api/me").session(session)).andExpect(status().isOk());
    }

    @Test
    void blockingWorksForOpenSession() throws Exception {
        var session = sessionOf(temp.getEmail());
        temp.setActive(false);
        users.save(temp);

        expectError(mvc.perform(get("/api/me").session(session)), 401, "UNAUTHORIZED", "Войдите в систему");
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void roleChangeWorksForOpenSession() throws Exception {
        var session = sessionOf(temp.getEmail());
        temp.setRole(Role.ADMIN);
        users.save(temp);

        mvc.perform(get("/api/courier/unknown").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/unknown").session(session)).andExpect(status().isNotFound());
    }

    @Test
    void passwordIsChanged() throws Exception {
        changePassword("demo123", "новый-пароль").andExpect(status().isNoContent());

        login(temp.getEmail(), "demo123").andExpect(status().isUnauthorized());
        login(temp.getEmail(), "новый-пароль").andExpect(status().isOk());
    }

    @Test
    void wrongCurrentPasswordIsRejected() throws Exception {
        changePassword("wrong", "new-password")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("currentPassword"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("Неверный текущий пароль"));
        login(temp.getEmail(), "demo123").andExpect(status().isOk());
    }

    @Test
    void newPasswordLengthIsChecked() throws Exception {
        // Cyrillic letters take two bytes each: 37 letters are over the 72 byte limit
        for (String bad : new String[]{"", "      ", "12345", "a".repeat(73), "ы".repeat(37)}) {
            changePassword("demo123", bad)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors", hasSize(1)))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("newPassword"));
        }
        changePassword("demo123", "a".repeat(72)).andExpect(status().isNoContent());
    }

    private ResultActions changePassword(String current, String next) throws Exception {
        String body = "{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, next);
        return mvc.perform(withCsrf(json(post("/api/me/password"), body)).session(sessionOf(temp.getEmail())));
    }

    private MockHttpSession sessionOf(String email) throws Exception {
        return (MockHttpSession) login(email, "demo123")
                .andExpect(status().isOk()).andReturn().getRequest().getSession();
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(withCsrf(loginRequest(email, password)));
    }

    private static MockHttpServletRequestBuilder loginRequest(String email, String password) {
        return json(post("/api/auth/login"), "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    /** What the SPA does: repeats the cookie value in the header. */
    private static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) {
        return request.cookie(new Cookie("XSRF-TOKEN", "token")).header("X-XSRF-TOKEN", "token");
    }

    /** The old cookie is removed first, the new one is added after it; a browser keeps the last. */
    private static String lastCsrfCookie(Cookie[] cookies) {
        return Arrays.stream(cookies).filter(c -> c.getName().equals("XSRF-TOKEN"))
                .reduce((first, second) -> second).orElseThrow().getValue();
    }

    private static void expectError(ResultActions result, int status, String code, String message) throws Exception {
        result.andExpect(status().is(status))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.fieldErrors", hasSize(0)));
    }
}
