package kz.tms.order;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Order as the courier sees it. The delivery code must never get here, and neither must the tracking token:
 * the tracking page shows the code.
 */
public record CourierOrder(
        Long id,
        String number,
        int version,
        OrderStatus status,
        String senderName,
        String senderPhone,
        String pickupAddress,
        String recipientName,
        String recipientPhone,
        String deliveryAddress,
        LocalDate deliveryDate,
        @JsonFormat(pattern = "HH:mm") LocalTime windowFrom,
        @JsonFormat(pattern = "HH:mm") LocalTime windowTo,
        String description,
        BigDecimal weightKg,
        String comment,
        int attemptCount,
        int codeAttemptsLeft,
        Instant deliveredAt) {

    static CourierOrder of(Order order) {
        return new CourierOrder(order.getId(), order.getNumber(), order.getVersion(), order.getStatus(),
                order.getSenderName(), order.getSenderPhone(), order.getPickupAddress(),
                order.getRecipientName(), order.getRecipientPhone(), order.getDeliveryAddress(),
                order.getDeliveryDate(), order.getWindowFrom(), order.getWindowTo(),
                order.getDescription(), order.getWeightKg(), order.getComment(),
                order.getAttemptCount(), OrderService.MAX_CODE_ATTEMPTS - order.getCodeAttempts(),
                order.getDeliveredAt());
    }
}
