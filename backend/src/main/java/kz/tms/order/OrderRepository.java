package kz.tms.order;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface OrderRepository extends JpaRepository<Order, Long>, JpaSpecificationExecutor<Order> {

    /** Next value for the order number (the digits in TMS-000123). */
    @Query(value = "select nextval('order_number_seq')", nativeQuery = true)
    long nextNumberValue();

    /** Client and courier are shown in every row, so they are loaded by the same query. */
    @Override
    @EntityGraph(attributePaths = {"client", "courier"})
    Page<Order> findAll(Specification<Order> specification, Pageable pageable);
}
