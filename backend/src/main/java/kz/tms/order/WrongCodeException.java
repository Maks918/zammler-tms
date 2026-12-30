package kz.tms.order;

import kz.tms.common.ApiError;
import kz.tms.common.ApiException;
import org.springframework.http.HttpStatus;

import java.util.List;

/** Wrong delivery code. Its own type, because the counter must be committed although the request fails. */
class WrongCodeException extends ApiException {

    private WrongCodeException(HttpStatus status, ApiError error) {
        super(status, error);
    }

    static WrongCodeException attemptsLeft(int left) {
        String message = "Неверный код. Осталось попыток: " + left;
        return new WrongCodeException(HttpStatus.BAD_REQUEST, new ApiError("WRONG_CODE", message,
                List.of(new ApiError.FieldError("code", message))));
    }

    static WrongCodeException locked() {
        return new WrongCodeException(HttpStatus.CONFLICT, new ApiError("CODE_LOCKED",
                "Вручение заблокировано: слишком много неверных кодов. Свяжитесь с диспетчером"));
    }
}
