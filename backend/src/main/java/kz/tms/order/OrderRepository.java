package kz.tms.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OrderRepository extends JpaRepository<Order, Long> {

    /** Next value for the order number (the digits in TMS-000123). */
    @Query(value = "select nextval('order_number_seq')", nativeQuery = true)
    long nextNumberValue();
}
