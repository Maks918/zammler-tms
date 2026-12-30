package kz.tms.common;

import org.springframework.http.HttpStatus;

import java.util.List;

/** An expected failure that is returned to the user as is. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final transient ApiError error;

    public ApiException(HttpStatus status, ApiError error) {
        super(error.code());
        this.status = status;
        this.error = error;
    }

    public ApiException(HttpStatus status, String code, String message) {
        this(status, new ApiError(code, message));
    }

    /** 400 with an error on one form field. */
    public static ApiException invalidField(String field, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST,
                ApiError.validation(List.of(new ApiError.FieldError(field, message))));
    }

    public HttpStatus getStatus() {
        return status;
    }

    public ApiError getError() {
        return error;
    }
}
