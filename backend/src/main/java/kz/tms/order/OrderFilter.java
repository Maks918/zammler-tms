package kz.tms.order;

import kz.tms.common.PhoneNormalizer;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Filters of the order list; null means "any". `search` is a part of the number or recipient phone. */
public record OrderFilter(OrderStatus status, LocalDate date, Long clientId, Long courierId, String search) {

    /** Shorter input starting with 8 is not treated as a phone prefix: "8" would match every +7 phone. */
    private static final int MIN_PHONE_PREFIX = 4;

    OrderFilter withClientId(Long id) {
        return new OrderFilter(status, date, id, courierId, search);
    }

    Specification<Order> toSpecification() {
        List<Specification<Order>> all = new ArrayList<>();
        if (status != null) {
            all.add((order, query, cb) -> cb.equal(order.get("status"), status));
        }
        if (date != null) {
            all.add((order, query, cb) -> cb.equal(order.get("deliveryDate"), date));
        }
        if (clientId != null) {
            all.add((order, query, cb) -> cb.equal(order.get("client").get("id"), clientId));
        }
        if (courierId != null) {
            all.add((order, query, cb) -> cb.equal(order.get("courier").get("id"), courierId));
        }
        if (search != null && !search.isBlank()) {
            all.add(matches(search.strip()));
        }
        return Specification.allOf(all);
    }

    private static Specification<Order> matches(String text) {
        List<Specification<Order>> any = new ArrayList<>();
        any.add(like("number", "%" + escape(text.toUpperCase(Locale.ROOT)) + "%"));

        String phone = PhoneNormalizer.removeSeparators(text);
        if (phone.matches("\\+?\\d+")) {
            any.add(like("recipientPhone", "%" + phone + "%"));
            if (phone.startsWith("8") && phone.length() >= MIN_PHONE_PREFIX) {
                any.add(like("recipientPhone", "+7" + phone.substring(1) + "%"));
            }
        }
        return Specification.anyOf(any);
    }

    private static Specification<Order> like(String field, String pattern) {
        return (order, query, cb) -> cb.like(order.get(field), pattern, '\\');
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
