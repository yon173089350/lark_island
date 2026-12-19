package lark.island.monitor.domain.model;

import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/** Period unit value object for "fire once per period", mapped to once_per_duration (e.g. MINUTES / HOURS / DAYS). */
public record OncePerDuration(ChronoUnit unit) {
    public OncePerDuration {
        Objects.requireNonNull(unit, "unit must not be null");
    }

    public static OncePerDuration parse(String value) {
        try {
            return new OncePerDuration(ChronoUnit.valueOf(value));
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("Unsupported oncePerDuration: " + value, ex);
        }
    }

    /** Start of the period that contains the given time. */
    public ZonedDateTime startOfCurrentPeriod(ZonedDateTime now) {
        return now.truncatedTo(unit);
    }

    @Override
    public String toString() {
        return unit.name();
    }
}
