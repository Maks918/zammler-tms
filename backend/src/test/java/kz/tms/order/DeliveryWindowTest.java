package kz.tms.order;

import kz.tms.order.DeliveryWindow.Violation;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

class DeliveryWindowTest {

    @ParameterizedTest
    @CsvSource({
            "10:00, 12:30",
            // exactly an hour, at both edges of the day
            "09:00, 10:00",
            "20:00, 21:00",
            "09:00, 21:00"})
    void allowed(LocalTime from, LocalTime to) {
        assertThat(new DeliveryWindow(from, to).violation()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
            "12:00, 12:00, END_NOT_AFTER_START",
            "14:00, 12:00, END_NOT_AFTER_START",
            "20:00, 00:00, END_NOT_AFTER_START",
            "08:59, 12:00, STARTS_TOO_EARLY",
            "18:00, 21:01, ENDS_TOO_LATE",
            "10:00, 10:59, TOO_SHORT"})
    void rejected(LocalTime from, LocalTime to, Violation violation) {
        assertThat(new DeliveryWindow(from, to).violation()).contains(violation);
    }
}
