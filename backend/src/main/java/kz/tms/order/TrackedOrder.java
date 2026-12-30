package kz.tms.order;

import com.fasterxml.jackson.annotation.JsonFormat;
import kz.tms.history.OrderStatusHistory;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Order for anyone who has the tracking link. Only fields listed in §7 may be here: no phones or addresses,
 * no reasons, comments or names of employees except the courier.
 */
public record TrackedOrder(
        String number,
        OrderStatus status,
        LocalDate deliveryDate,
        @JsonFormat(pattern = "HH:mm") LocalTime windowFrom,
        @JsonFormat(pattern = "HH:mm") LocalTime windowTo,
        String courierName,
        String deliveryCode,
        List<HistoryItem> history) {

    /** The order is delivered or will not be: nobody will ask for the code. */
    private static final Set<OrderStatus> WITHOUT_CODE = EnumSet.of(
            OrderStatus.DELIVERED, OrderStatus.RETURNING, OrderStatus.RETURNED, OrderStatus.CANCELLED);

    public record HistoryItem(OrderStatus status, Instant changedAt) {
    }

    static TrackedOrder of(Order order, List<OrderStatusHistory> history) {
        var courier = order.getCourier();
        return new TrackedOrder(order.getNumber(), order.getStatus(),
                order.getDeliveryDate(), order.getWindowFrom(), order.getWindowTo(),
                courier == null ? null : courier.getFullName(),
                WITHOUT_CODE.contains(order.getStatus()) ? null : order.getDeliveryCode(),
                history.stream()
                        // Another courier or a reset of code attempts: internal, the status is the same
                        .filter(row -> row.getFromStatus() != row.getToStatus())
                        .map(row -> new HistoryItem(row.getToStatus(), row.getChangedAt()))
                        .toList());
    }
}
