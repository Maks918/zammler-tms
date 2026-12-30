package kz.tms.order;

import java.time.Duration;
import java.time.LocalTime;
import java.util.Optional;

/** Delivery window in local time: start before end, at least an hour, inside 09:00-21:00. */
public record DeliveryWindow(LocalTime from, LocalTime to) {

    static final LocalTime DAY_START = LocalTime.of(9, 0);
    static final LocalTime DAY_END = LocalTime.of(21, 0);
    static final Duration MIN_LENGTH = Duration.ofHours(1);

    public enum Violation {
        END_NOT_AFTER_START("Конец окна должен быть позже начала"),
        STARTS_TOO_EARLY("Окно доставки начинается не раньше 09:00"),
        ENDS_TOO_LATE("Окно доставки заканчивается не позже 21:00"),
        TOO_SHORT("Окно доставки должно быть не короче часа");

        private final String message;

        Violation(String message) {
            this.message = message;
        }

        public String message() {
            return message;
        }
    }

    /** The first broken rule, empty if the window is fine. */
    public Optional<Violation> violation() {
        if (!from.isBefore(to)) {
            return Optional.of(Violation.END_NOT_AFTER_START);
        }
        if (from.isBefore(DAY_START)) {
            return Optional.of(Violation.STARTS_TOO_EARLY);
        }
        if (to.isAfter(DAY_END)) {
            return Optional.of(Violation.ENDS_TOO_LATE);
        }
        if (Duration.between(from, to).compareTo(MIN_LENGTH) < 0) {
            return Optional.of(Violation.TOO_SHORT);
        }
        return Optional.empty();
    }
}
