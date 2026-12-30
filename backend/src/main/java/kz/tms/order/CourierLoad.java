package kz.tms.order;

import java.util.Map;

/** An active courier and the number of orders with delivery today; byStatus always has all statuses. */
public record CourierLoad(Long id, String fullName, String phone, long todayTotal, Map<OrderStatus, Long> todayByStatus) {
}
