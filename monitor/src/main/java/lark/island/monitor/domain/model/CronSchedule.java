package lark.island.monitor.domain.model;

import java.util.List;
import java.util.Objects;

/** The set of cron expressions of a job (stored as a JSON array when persisted). */
public record CronSchedule(List<String> expressions) {
    public CronSchedule {
        Objects.requireNonNull(expressions, "expressions must not be null");
        if (expressions.isEmpty()) {
            throw new IllegalArgumentException("cron expressions must not be empty");
        }
        if (expressions.stream().anyMatch(expression -> expression == null || expression.isBlank())) {
            throw new IllegalArgumentException("cron expression must not be blank");
        }
        expressions = List.copyOf(expressions);
    }
}
