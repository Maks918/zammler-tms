package kz.tms.common;

import kz.tms.common.ApiError.FieldError;
import org.springframework.http.HttpStatus;

import java.util.List;

/** Checks of form fields. Each returns the value to store and adds its error to the list, so all are shown at once. */
public final class FormChecks {

    private FormChecks() {
    }

    public static String required(String field, String value, int maxLength, String message, List<FieldError> errors) {
        if (value == null || value.isBlank()) {
            errors.add(new FieldError(field, message));
            return null;
        }
        return optional(field, value, maxLength, errors);
    }

    public static String optional(String field, String value, int maxLength, List<FieldError> errors) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.strip();
        // Characters, not UTF-16 units: this is how PostgreSQL counts varchar(n)
        if (text.codePointCount(0, text.length()) > maxLength) {
            errors.add(new FieldError(field, "Не больше %d символов".formatted(maxLength)));
        }
        return text;
    }

    public static String phone(String field, String value, String message, List<FieldError> errors) {
        if (value == null || value.isBlank()) {
            errors.add(new FieldError(field, message));
            return null;
        }
        var phone = PhoneNormalizer.normalize(value);
        if (phone.isEmpty()) {
            errors.add(new FieldError(field, "Телефон в формате +7 и 10 цифр, например +7 777 123 45 67"));
        }
        return phone.orElse(null);
    }

    public static String optionalPhone(String field, String value, List<FieldError> errors) {
        return value == null || value.isBlank() ? null : phone(field, value, null, errors);
    }

    public static void failIfAny(List<FieldError> errors) {
        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ApiError.validation(errors));
        }
    }
}
