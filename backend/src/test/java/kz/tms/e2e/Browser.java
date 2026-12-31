package kz.tms.e2e;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/**
 * One person's browser: real HTTP requests and its own cookies (session and CSRF). Like the frontend,
 * it copies the XSRF-TOKEN cookie to the X-XSRF-TOKEN header of every POST.
 */
class Browser {

    private static final ObjectMapper JSON = new ObjectMapper();

    record Response(int status, String text) {

        JsonNode json() {
            try {
                return JSON.readTree(text);
            } catch (IOException e) {
                throw new AssertionError("Not JSON, status " + status + ": " + text, e);
            }
        }
    }

    private final String origin;
    private final CookieManager cookies = new CookieManager();
    private final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies)
            .connectTimeout(Duration.ofSeconds(10)).build();

    Browser(int port) {
        this.origin = "http://localhost:" + port;
    }

    /** As the login page does: the first GET is answered with 401 and brings the CSRF cookie. */
    Response login(String email, String password) {
        get("/api/me");
        return post("/api/auth/login", Map.of("email", email, "password", password));
    }

    Response get(String path) {
        return send(request(path).GET());
    }

    Response post(String path, Map<String, ?> body) {
        String token = cookie("XSRF-TOKEN");
        HttpRequest.Builder request = postRequest(path, body);
        return send(token == null ? request : request.header("X-XSRF-TOKEN", token));
    }

    /** What a foreign site could make the browser send: cookies, but no header. */
    Response postWithoutCsrfHeader(String path, Map<String, ?> body) {
        return send(postRequest(path, body));
    }

    String cookie(String name) {
        return cookies.getCookieStore().getCookies().stream()
                .filter(cookie -> cookie.getName().equals(name))
                .map(HttpCookie::getValue).findFirst().orElse(null);
    }

    private HttpRequest.Builder postRequest(String path, Map<String, ?> body) {
        try {
            return request(path).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(origin + path)).timeout(Duration.ofSeconds(20))
                .header("Accept", "application/json");
    }

    private Response send(HttpRequest.Builder request) {
        try {
            var response = http.send(request.build(), BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new Response(response.statusCode(), response.body());
        } catch (IOException e) {
            throw new AssertionError(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }
}
