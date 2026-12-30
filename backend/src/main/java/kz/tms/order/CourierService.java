package kz.tms.order;

import kz.tms.common.AlmatyTime;
import kz.tms.user.Role;
import kz.tms.user.User;
import kz.tms.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Helps the dispatcher to choose a courier. */
@Service
public class CourierService {

    private final UserRepository users;
    private final OrderRepository orders;
    private final Clock clock;

    public CourierService(UserRepository users, OrderRepository orders, Clock clock) {
        this.users = users;
        this.orders = orders;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<CourierLoad> activeCouriers() {
        Map<Long, Map<OrderStatus, Long>> counts = new HashMap<>();
        for (var row : orders.countByCourierAndStatus(AlmatyTime.today(clock))) {
            counts.computeIfAbsent(row.getCourierId(), id -> noOrders()).put(row.getStatus(), row.getTotal());
        }
        return users.findByRoleAndActiveTrueOrderByFullNameAscIdAsc(Role.COURIER).stream()
                .map(courier -> load(courier, counts.getOrDefault(courier.getId(), noOrders())))
                .toList();
    }

    private static CourierLoad load(User courier, Map<OrderStatus, Long> byStatus) {
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
        return new CourierLoad(courier.getId(), courier.getFullName(), courier.getPhone(), total, byStatus);
    }

    private static Map<OrderStatus, Long> noOrders() {
        Map<OrderStatus, Long> counts = new EnumMap<>(OrderStatus.class);
        for (OrderStatus status : OrderStatus.values()) {
            counts.put(status, 0L);
        }
        return counts;
    }
}
