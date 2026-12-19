package lark.island.monitor.domain.model;

import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/** “每个周期只触发一次”的周期单位值对象，对应 once_per_duration（如 MINUTES / HOURS / DAYS）。 */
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

    /** 当前时间所在周期的起点。 */
    public ZonedDateTime startOfCurrentPeriod(ZonedDateTime now) {
        return now.truncatedTo(unit);
    }

    @Override
    public String toString() {
        return unit.name();
    }
}
