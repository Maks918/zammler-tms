package kz.tms.order;

import java.time.LocalDate;

/** Bodies of order actions. `version` is the version of the order that the user saw. */
public final class OrderActionRequest {

    private OrderActionRequest() {
    }

    /** For actions without parameters: unassign, return, reset-code-attempts, pickup, returned. */
    public record Plain(Integer version) {
    }

    public record Assign(Integer version, Long courierId) {
    }

    /** The comment is required for reason OTHER. */
    public record Cancel(Integer version, CancelReason reason, String comment) {
    }

    public record Retry(Integer version, Long courierId, LocalDate deliveryDate) {
    }

    /** `code` is what the recipient told the courier. */
    public record Deliver(Integer version, String code) {
    }

    /** The comment is required for reason OTHER. */
    public record Fail(Integer version, FailReason reason, String comment) {
    }
}
