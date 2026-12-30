package kz.tms.order;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/** Row of the order list for a client or a dispatcher. */
public record OrderListItem(
        Long id,
        String number,
        OrderStatus status,
        Long clientId,
        String clientName,
        String recipientName,
        String recipientPhone,
        String deliveryAddress,
        LocalDate deliveryDate,
        @JsonFormat(pattern = "HH:mm") LocalTime windowFrom,
        @JsonFormat(pattern = "HH:mm") LocalTime windowTo,
        Long courierId,
        String courierName,
        Instant createdAt) {

    static OrderListItem of(Order order) {
        var courier = order.getCourier();
        return new OrderListItem(order.getId(), order.getNumber(), order.getStatus(),
                order.getClient().getId(), order.getClient().getName(),
                order.getRecipientName(), order.getRecipientPhone(), order.getDeliveryAddress(),
                order.getDeliveryDate(), order.getWindowFrom(), order.getWindowTo(),
                courier == null ? null : courier.getId(), courier == null ? null : courier.getFullName(),
                order.getCreatedAt());
    }
}
