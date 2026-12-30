package kz.tms.common;

import org.springframework.http.HttpStatusCode;

import java.util.List;

/** Body of every error response. */
public record ApiError(String code, String message, List<FieldError> fieldErrors) {

    /** The order was changed after the user had opened it. */
    public static final ApiError ORDER_CHANGED =
            new ApiError("ORDER_CHANGED", "Заказ изменился, обновите страницу");

    public record FieldError(String field, String message) {
    }

    public ApiError(String code, String message) {
        this(code, message, List.of());
    }

    public static ApiError validation(List<FieldError> fieldErrors) {
        return new ApiError("VALIDATION_ERROR", "Проверьте поля формы", fieldErrors);
    }

    /** Default body for errors that have no more specific code. */
    public static ApiError ofStatus(HttpStatusCode status) {
        return switch (status.value()) {
            case 401 -> new ApiError("UNAUTHORIZED", "Войдите в систему");
            case 403 -> new ApiError("FORBIDDEN", "Недостаточно прав");
            case 404 -> new ApiError("NOT_FOUND", "Не найдено");
            case 405 -> new ApiError("METHOD_NOT_ALLOWED", "Метод не поддерживается");
            case 409 -> new ApiError("CONFLICT", "Действие сейчас невозможно");
            case 415 -> new ApiError("UNSUPPORTED_MEDIA_TYPE", "Формат запроса не поддерживается");
            default -> status.is4xxClientError()
                    ? new ApiError("BAD_REQUEST", "Некорректный запрос")
                    : new ApiError("INTERNAL_ERROR", "Внутренняя ошибка сервера");
        };
    }
}
