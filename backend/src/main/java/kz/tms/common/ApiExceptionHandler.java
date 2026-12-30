package kz.tms.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Turns every exception from controllers and Spring MVC into {@link ApiError}. */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler
    ResponseEntity<Object> handle(ApiException e) {
        return response(e.getStatus(), new HttpHeaders(), e.getError());
    }

    @ExceptionHandler
    ResponseEntity<Object> handle(ObjectOptimisticLockingFailureException e) {
        return response(HttpStatus.CONFLICT, new HttpHeaders(),
                new ApiError("ORDER_CHANGED", "Заказ изменился, обновите страницу"));
    }

    /** Spring Security answers these itself, see SecurityConfig. */
    @ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})
    void rethrow(RuntimeException e) {
        throw e;
    }

    @ExceptionHandler
    ResponseEntity<Object> handleUnexpected(Exception e) {
        log.error("Unexpected error", e);
        var status = HttpStatus.INTERNAL_SERVER_ERROR;
        return response(status, new HttpHeaders(), ApiError.ofStatus(status));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var fieldErrors = e.getFieldErrors().stream()
                .map(f -> new ApiError.FieldError(f.getField(), f.getDefaultMessage()))
                .toList();
        return response(status, headers, ApiError.validation(fieldErrors));
    }

    /** All other Spring MVC exceptions: bad JSON, unknown path, wrong method and so on. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception e, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) {
            log.error("Unexpected error", e);
        }
        return response(status, headers, ApiError.ofStatus(status));
    }

    private static ResponseEntity<Object> response(HttpStatusCode status, HttpHeaders headers, ApiError error) {
        return ResponseEntity.status(status).headers(headers).contentType(MediaType.APPLICATION_JSON).body(error);
    }
}
