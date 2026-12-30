package kz.tms.order;

/** Order statuses, docs/requirements.md §5. */
public enum OrderStatus {
    CREATED,
    ASSIGNED,
    PICKED_UP,
    DELIVERED,
    DELIVERY_FAILED,
    RETURNING,
    RETURNED,
    CANCELLED
}
