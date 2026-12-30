package kz.tms.order;

import kz.tms.client.Client;
import kz.tms.common.AlmatyTime;
import kz.tms.common.ApiError;
import kz.tms.common.ApiError.FieldError;
import kz.tms.common.ApiException;
import kz.tms.common.PhoneNormalizer;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** Rules for a new order from docs/requirements.md §8. Lengths are the column sizes from §6. */
@Component
class NewOrderValidator {

    private static final BigDecimal MAX_WEIGHT = new BigDecimal("9999.99");

    private final Clock clock;

    NewOrderValidator(Clock clock) {
        this.clock = clock;
    }

    /**
     * Returns an order with the form fields filled in and normalised, or fails with every error found.
     *
     * @param client null if the dispatcher has not chosen an existing one
     */
    Order toOrder(CreateOrderRequest request, Client client) {
        List<FieldError> errors = new ArrayList<>();
        Order order = new Order();

        if (client == null) {
            errors.add(new FieldError("clientId", "Выберите клиента"));
        }
        order.setClient(client);

        order.setSenderName(required("senderName", request.senderName(), 200, "Укажите имя отправителя", errors));
        order.setSenderPhone(phone("senderPhone", request.senderPhone(), "Укажите телефон отправителя", errors));
        order.setRecipientName(required("recipientName", request.recipientName(), 200, "Укажите имя получателя", errors));
        order.setRecipientPhone(phone("recipientPhone", request.recipientPhone(), "Укажите телефон получателя", errors));
        order.setDeliveryAddress(required("deliveryAddress", request.deliveryAddress(), 500, "Укажите адрес доставки", errors));
        order.setDescription(required("description", request.description(), 500, "Опишите груз", errors));
        order.setComment(optional("comment", request.comment(), 1000, errors));

        // Without a client it is unknown whether there is a default address, so only the length is checked
        String pickupAddress = optional("pickupAddress", request.pickupAddress(), 500, errors);
        if (pickupAddress == null && client != null) {
            pickupAddress = required("pickupAddress", client.getDefaultPickupAddress(), 500, "Укажите адрес забора", errors);
        }
        order.setPickupAddress(pickupAddress);

        order.setDeliveryDate(deliveryDate(request.deliveryDate(), errors));
        checkWindow(request.windowFrom(), request.windowTo(), errors);
        order.setWindowFrom(request.windowFrom());
        order.setWindowTo(request.windowTo());
        order.setWeightKg(weight(request.weightKg(), errors));

        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ApiError.validation(errors));
        }
        return order;
    }

    private static String required(String field, String value, int maxLength, String message, List<FieldError> errors) {
        if (value == null || value.isBlank()) {
            errors.add(new FieldError(field, message));
            return null;
        }
        return optional(field, value, maxLength, errors);
    }

    private static String optional(String field, String value, int maxLength, List<FieldError> errors) {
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

    private static String phone(String field, String value, String message, List<FieldError> errors) {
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

    private LocalDate deliveryDate(LocalDate date, List<FieldError> errors) {
        if (date == null) {
            errors.add(new FieldError("deliveryDate", "Укажите дату доставки"));
        } else if (date.isBefore(AlmatyTime.today(clock))) {
            errors.add(new FieldError("deliveryDate", "Дата доставки не может быть раньше сегодняшней"));
        }
        return date;
    }

    private static void checkWindow(LocalTime from, LocalTime to, List<FieldError> errors) {
        if (from == null) {
            errors.add(new FieldError("windowFrom", "Укажите начало окна доставки"));
        }
        if (to == null) {
            errors.add(new FieldError("windowTo", "Укажите конец окна доставки"));
        }
        if (from != null && to != null) {
            new DeliveryWindow(from, to).violation().ifPresent(violation -> errors.add(new FieldError(
                    violation == DeliveryWindow.Violation.STARTS_TOO_EARLY ? "windowFrom" : "windowTo",
                    violation.message())));
        }
    }

    private static BigDecimal weight(BigDecimal weight, List<FieldError> errors) {
        if (weight == null) {
            return null;
        }
        if (weight.signum() <= 0 || weight.compareTo(MAX_WEIGHT) > 0) {
            errors.add(new FieldError("weightKg", "Вес должен быть больше 0 и не больше 9999,99 кг"));
            return null;
        }
        if (weight.stripTrailingZeros().scale() > 2) {
            errors.add(new FieldError("weightKg", "Не больше двух знаков после запятой"));
            return null;
        }
        return weight.setScale(2, RoundingMode.UNNECESSARY);
    }
}
