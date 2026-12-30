package kz.tms.order;

import com.fasterxml.jackson.annotation.JsonFormat;
import kz.tms.history.OrderStatusHistory;
import kz.tms.user.Role;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/** Order card for a client or a dispatcher. Contains the delivery code: never return it to a courier. */
public record OrderDetails(
        Long id,
        String number,
        int version,
        OrderStatus status,
        Long clientId,
        String clientName,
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
        Long courierId,
        String courierName,
        String deliveryCode,
        int codeAttempts,
        int attemptCount,
        UUID trackingToken,
        Instant createdAt,
        Instant updatedAt,
        Instant deliveredAt,
        List<HistoryItem> history) {

    /** fromStatus is null for the creation of the order. */
    public record HistoryItem(OrderStatus fromStatus, OrderStatus toStatus, Instant changedAt,
                              String changedByName, Role changedByRole,
                              String reason, String comment, String courierName) {

        static HistoryItem of(OrderStatusHistory row) {
            var courier = row.getCourier();
            return new HistoryItem(row.getFromStatus(), row.getToStatus(), row.getChangedAt(),
                    row.getChangedBy().getFullName(), row.getChangedBy().getRole(),
                    row.getReason(), row.getComment(), courier == null ? null : courier.getFullName());
        }
    }

    static OrderDetails of(Order order, List<OrderStatusHistory> history) {
        var courier = order.getCourier();
        return new OrderDetails(order.getId(), order.getNumber(), order.getVersion(), order.getStatus(),
                order.getClient().getId(), order.getClient().getName(),
                order.getSenderName(), order.getSenderPhone(), order.getPickupAddress(),
                order.getRecipientName(), order.getRecipientPhone(), order.getDeliveryAddress(),
                order.getDeliveryDate(), order.getWindowFrom(), order.getWindowTo(),
                order.getDescription(), order.getWeightKg(), order.getComment(),
                courier == null ? null : courier.getId(), courier == null ? null : courier.getFullName(),
                order.getDeliveryCode(), order.getCodeAttempts(), order.getAttemptCount(), order.getTrackingToken(),
                order.getCreatedAt(), order.getUpdatedAt(), order.getDeliveredAt(),
                history.stream().map(HistoryItem::of).toList());
    }
}
