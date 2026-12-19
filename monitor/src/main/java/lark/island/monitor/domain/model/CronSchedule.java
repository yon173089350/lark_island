package lark.island.monitor.domain.model;

import java.util.List;
import java.util.Objects;

/** 一个任务对应的 Cron 表达式集合（持久化时以 JSON 数组形式存储）。 */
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
