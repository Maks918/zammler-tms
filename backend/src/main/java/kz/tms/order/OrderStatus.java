package kz.tms.order;

/** Order statuses, docs/requirements.md §5. */
public enum OrderStatus {
    CREATED("Новый"),
    ASSIGNED("Назначен курьер"),
    PICKED_UP("В пути"),
    DELIVERED("Доставлен"),
    DELIVERY_FAILED("Не вручён"),
    RETURNING("Возврат"),
    RETURNED("Возвращён"),
    CANCELLED("Отменён");

    private final String label;

    OrderStatus(String label) {
        this.label = label;
    }

    /** Russian name for messages to the user. */
    public String label() {
        return label;
    }
}
