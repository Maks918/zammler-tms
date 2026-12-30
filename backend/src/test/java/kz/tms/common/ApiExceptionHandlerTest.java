package kz.tms.common;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Every exception becomes the body described in CLAUDE.md. No database needed. */
class ApiExceptionHandlerTest {

    record Body(@NotBlank(message = "Укажите имя") String name) {
    }

    @RestController
    static class FailingController {
        @PostMapping("/body")
        void body(@Valid @RequestBody Body body) {
        }

        @GetMapping("/number/{id}")
        void number(@PathVariable long id) {
        }

        @GetMapping("/missing")
        void missing() {
            throw new ApiException(HttpStatus.NOT_FOUND, ApiError.ofStatus(HttpStatus.NOT_FOUND));
        }

        @GetMapping("/stale")
        void stale() {
            throw new ObjectOptimisticLockingFailureException("Order", 1L);
        }

        @GetMapping("/bug")
        void bug() {
            throw new IllegalStateException("secret details");
        }
    }

    final MockMvc mvc = MockMvcBuilders.standaloneSetup(new FailingController())
            .setControllerAdvice(new ApiExceptionHandler()).build();

    @Test
    void invalidField() throws Exception {
        expect(json("{\"name\":\" \"}"), 400, """
                {"code":"VALIDATION_ERROR","message":"Проверьте поля формы",
                 "fieldErrors":[{"field":"name","message":"Укажите имя"}]}""");
    }

    @Test
    void brokenJson() throws Exception {
        expect(json("{"), 400, body("BAD_REQUEST", "Некорректный запрос"));
    }

    @Test
    void wrongPathVariableType() throws Exception {
        expect(get("/number/abc"), 400, body("BAD_REQUEST", "Некорректный запрос"));
    }

    @Test
    void notFound() throws Exception {
        expect(get("/missing"), 404, body("NOT_FOUND", "Не найдено"));
    }

    @Test
    void wrongMethod() throws Exception {
        expect(get("/body"), 405, body("METHOD_NOT_ALLOWED", "Метод не поддерживается"));
    }

    @Test
    void staleVersion() throws Exception {
        expect(get("/stale"), 409, body("ORDER_CHANGED", "Заказ изменился, обновите страницу"));
    }

    @Test
    void wrongContentType() throws Exception {
        expect(post("/body").contentType(MediaType.TEXT_PLAIN).content("x"), 415,
                body("UNSUPPORTED_MEDIA_TYPE", "Формат запроса не поддерживается"));
    }

    @Test
    void unexpectedErrorHidesDetails() throws Exception {
        expect(get("/bug"), 500, body("INTERNAL_ERROR", "Внутренняя ошибка сервера"));
    }

    private void expect(RequestBuilder request, int status, String body) throws Exception {
        mvc.perform(request)
                .andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json(body, org.springframework.test.json.JsonCompareMode.STRICT));
    }

    private static RequestBuilder json(String body) {
        return post("/body").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String body(String code, String message) {
        return "{\"code\":\"%s\",\"message\":\"%s\",\"fieldErrors\":[]}".formatted(code, message);
    }
}
