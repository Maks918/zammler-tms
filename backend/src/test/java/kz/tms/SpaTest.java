package kz.tms;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/** Spring Boot gives the SPA (cloud image); without static files (dev, docker compose) nothing changes. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Testcontainers
class SpaTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Nested
    @TestPropertySource(properties = "spring.web.resources.static-locations=classpath:/spa/")
    class WithFrontend {

        // Here, not in the outer class: fields of the outer class come from its own context
        @Autowired
        TestRestTemplate http;

        @ParameterizedTest
        @ValueSource(strings = {"/", "/index.html", "/login", "/courier", "/dispatcher/board", "/client/orders/5",
                "/track/00000000-0000-0000-0000-000000000000"})
        void pagesGiveIndexWithoutLogin(String path) {
            var response = get(http, path);
            assertThat(response.getStatusCode().value()).isEqualTo(200);
            assertThat(response.getHeaders().getContentType()).hasToString("text/html");
            assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-cache");
            assertThat(response.getBody()).contains("spa index");
        }

        @Test
        void assetsAreOpenAndCached() {
            var response = get(http, "/assets/app.js");
            assertThat(response.getStatusCode().value()).isEqualTo(200);
            assertThat(response.getBody()).contains("spa asset");
            assertThat(response.getHeaders().getCacheControl()).contains("max-age=31536000", "private", "immutable");
        }

        @ParameterizedTest
        @ValueSource(strings = {"/missing.js", "/assets/missing.js", "/assets/missing"})
        void missingFileIsNotFound(String path) {
            expectError(get(http, path), 404, "NOT_FOUND");
        }

        @ParameterizedTest
        @ValueSource(strings = {"/api", "/api/unknown", "/api/orders"})
        void apiStillRequiresLogin(String path) {
            expectError(get(http, path), 401, "UNAUTHORIZED");
        }

        /** /api/track/** is open, so this request passes Security and must not get index.html. */
        @Test
        void unknownApiPathIsNotFound() {
            expectError(get(http, "/api/track/a/b"), 404, "NOT_FOUND");
        }

        @ParameterizedTest
        @ValueSource(strings = {"/courier", "/api/auth/login"})
        void postStillRequiresCsrfToken(String path) {
            expectError(http.exchange(path, HttpMethod.POST, null, String.class), 403, "CSRF_INVALID");
        }
    }

    @Nested
    class WithoutFrontend {

        @Autowired
        TestRestTemplate http;

        @ParameterizedTest
        @ValueSource(strings = {"/", "/courier", "/dispatcher/board", "/assets/app.js"})
        void pagesAreNotFound(String path) {
            expectError(get(http, path), 404, "NOT_FOUND");
        }

        @Test
        void apiWorks() {
            assertThat(get(http, "/api/health").getStatusCode().value()).isEqualTo(200);
            expectError(get(http, "/api/orders"), 401, "UNAUTHORIZED");
        }
    }

    private ResponseEntity<String> get(TestRestTemplate http, String path) {
        return http.getForEntity(path, String.class);
    }

    private static void expectError(ResponseEntity<String> response, int status, String code) {
        assertThat(response.getStatusCode().value()).isEqualTo(status);
        assertThat(response.getBody()).contains("\"code\":\"" + code + "\"");
    }
}
