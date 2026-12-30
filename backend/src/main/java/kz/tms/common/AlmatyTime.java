package kz.tms.common;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/** The service works in one city: "today" always means today in Almaty. */
public final class AlmatyTime {

    public static final ZoneId ZONE = ZoneId.of("Asia/Almaty");

    private AlmatyTime() {
    }

    public static LocalDate today(Clock clock) {
        return LocalDate.ofInstant(clock.instant(), ZONE);
    }
}
