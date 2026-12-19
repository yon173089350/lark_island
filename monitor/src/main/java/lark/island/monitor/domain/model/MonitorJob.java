package lark.island.monitor.domain.model;

import lark.island.enums.TimeZoneEnum;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Objects;

/**
 * 监控任务聚合根。
 * <p>
 * 不变式：同一个周期单位（oncePerDuration）内最多成功触发一次，由 {@link #claim(ZonedDateTime)} 保证。
 */
public final class MonitorJob {
    private final JobId id;
    private final CronSchedule schedule;
    private final OncePerDuration oncePerDuration;
    private final OffsetDateTime holdStartTime;
    private final OffsetDateTime holdEndTime;
    private OffsetDateTime lastTrigTime;

    private MonitorJob(JobId id, CronSchedule schedule, OncePerDuration oncePerDuration,
                       OffsetDateTime holdStartTime, OffsetDateTime holdEndTime, OffsetDateTime lastTrigTime) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.schedule = Objects.requireNonNull(schedule, "schedule must not be null");
        this.oncePerDuration = Objects.requireNonNull(oncePerDuration, "oncePerDuration must not be null");
        this.holdStartTime = holdStartTime;
        this.holdEndTime = holdEndTime;
        this.lastTrigTime = lastTrigTime;
    }

    /** 从持久化数据重建聚合。 */
    public static MonitorJob restore(JobId id, CronSchedule schedule, OncePerDuration oncePerDuration,
                                     OffsetDateTime holdStartTime, OffsetDateTime holdEndTime, OffsetDateTime lastTrigTime) {
        return new MonitorJob(id, schedule, oncePerDuration, holdStartTime, holdEndTime, lastTrigTime);
    }

    /**
     * 尝试占用当前周期：本周期内尚未触发时记录触发时间并返回 true；否则保持不变并返回 false。
     */
    public boolean claim(ZonedDateTime now) {
        Objects.requireNonNull(now, "now must not be null");
        if (!isDueAt(now)) {
            return false;
        }
        this.lastTrigTime = now.toOffsetDateTime();
        return true;
    }

    /** 给定时间点是否处于“尚未触发”的状态。 */
    public boolean isDueAt(ZonedDateTime now) {
        Objects.requireNonNull(now, "now must not be null");
        if (lastTrigTime == null) {
            return true;
        }
        ZoneId zone = zoneId();
        ZonedDateTime periodStart = oncePerDuration.startOfCurrentPeriod(now.withZoneSameInstant(zone));
        return !lastTrigTime.atZoneSameInstant(zone).isAfter(periodStart);
    }

    /** 任务所在国家/地区对应的时区。 */
    public ZoneId zoneId() {
        return Objects.requireNonNull(TimeZoneEnum.getZoneId(id.countryRegionCode()),
                () -> "Unknown time zone for countryRegionCode: " + id.countryRegionCode());
    }

    public JobId id() {
        return id;
    }

    public CronSchedule schedule() {
        return schedule;
    }

    public OncePerDuration oncePerDuration() {
        return oncePerDuration;
    }

    public OffsetDateTime holdStartTime() {
        return holdStartTime;
    }

    public OffsetDateTime holdEndTime() {
        return holdEndTime;
    }

    public OffsetDateTime lastTrigTime() {
        return lastTrigTime;
    }
}
