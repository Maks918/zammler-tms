package kz.tms.history;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrderStatusHistoryRepository extends JpaRepository<OrderStatusHistory, Long> {

    @EntityGraph(attributePaths = {"changedBy", "courier"})
    List<OrderStatusHistory> findByOrderIdOrderById(Long orderId);
}
