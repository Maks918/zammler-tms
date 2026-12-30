package kz.tms.order;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * New order form. Checked by {@link NewOrderValidator}, which reports all errors at once.
 *
 * @param clientId      required for a dispatcher, ignored for a client
 * @param pickupAddress if empty, the default address of the client is used
 */
public record CreateOrderRequest(
        Long clientId,
        String senderName,
        String senderPhone,
        String pickupAddress,
        String recipientName,
        String recipientPhone,
        String deliveryAddress,
        LocalDate deliveryDate,
        LocalTime windowFrom,
        LocalTime windowTo,
        String description,
        BigDecimal weightKg,
        String comment) {
}
