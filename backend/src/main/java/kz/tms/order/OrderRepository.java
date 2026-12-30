package kz.tms.order;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, Long>, JpaSpecificationExecutor<Order> {

    /** Next value for the order number (the digits in TMS-000123). */
    @Query(value = "select nextval('order_number_seq')", nativeQuery = true)
    long nextNumberValue();

    /** Client and courier are shown in every row, so they are loaded by the same query. */
    @Override
    @EntityGraph(attributePaths = {"client", "courier"})
    Page<Order> findAll(Specification<Order> specification, Pageable pageable);

    /** Orders of one courier for a date, and, if asked, unfinished orders of earlier dates. */
    @Query("""
            select o from Order o
            where o.courier.id = :courierId
              and (o.deliveryDate = :date
                   or (:withOverdue = true and o.deliveryDate < :date and o.status in :unfinished))
            order by o.deliveryDate, o.windowFrom, o.id
            """)
    List<Order> findForCourier(Long courierId, LocalDate date, boolean withOverdue, Collection<OrderStatus> unfinished);

    Optional<Order> findByTrackingToken(UUID trackingToken);

    /** Holds the row until the end of the transaction, so parallel code guesses are checked one by one. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findByIdForUpdate(Long id);

    /** Does not change `version`: after a wrong code the courier may try again without reloading the order. */
    @Modifying
    @Query("update Order o set o.codeAttempts = o.codeAttempts + 1 where o.id = :id")
    void incrementCodeAttempts(Long id);

    /** One row per courier and status that has at least one order with this delivery date. */
    @Query("""
            select o.courier.id as courierId, o.status as status, count(o) as total
            from Order o
            where o.deliveryDate = :date and o.courier is not null
            group by o.courier.id, o.status
            """)
    List<CourierStatusCount> countByCourierAndStatus(LocalDate date);

    long countByCourierIdAndStatusIn(Long courierId, Collection<OrderStatus> statuses);

    /** Couriers without such orders are not in the list. */
    @Query("""
            select o.courier.id as courierId, count(o) as total
            from Order o
            where o.courier is not null and o.status in :statuses
            group by o.courier.id
            """)
    List<CourierCount> countByCourier(Collection<OrderStatus> statuses);

    interface CourierCount {
        Long getCourierId();

        long getTotal();
    }

    interface CourierStatusCount {
        Long getCourierId();

        OrderStatus getStatus();

        long getTotal();
    }
}
