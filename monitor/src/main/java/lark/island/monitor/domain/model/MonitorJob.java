package lark.island.monitor.domain.model;

import lark.island.enums.TimeZoneEnum;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Objects;

/**
 * Monitor job aggregate root.
 * <p>
 * Invariant: at most one successful trigger per period unit (oncePerDuration), enforced by {@link #claim(ZonedDateTime)}.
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

    /** Rebuilds the aggregate from persisted data. */
    public static MonitorJob restore(JobId id, CronSchedule schedule, OncePerDuration oncePerDuration,
                                     OffsetDateTime holdStartTime, OffsetDateTime holdEndTime, OffsetDateTime lastTrigTime) {
        return new MonitorJob(id, schedule, oncePerDuration, holdStartTime, holdEndTime, lastTrigTime);
    }

    /**
     * Attempts to claim the current period: records the trigger time and returns true if the job has not been
     * triggered in this period yet; otherwise leaves the aggregate unchanged and returns false.
     */
    public boolean claim(ZonedDateTime now) {
        Objects.requireNonNull(now, "now must not be null");
        if (!isDueAt(now)) {
            return false;
        }
        this.lastTrigTime = now.toOffsetDateTime();
        return true;
    }

    /** Whether the job is still pending ("not triggered yet") at the given point in time. */
    public boolean isDueAt(ZonedDateTime now) {
        Objects.requireNonNull(now, "now must not be null");
        if (lastTrigTime == null) {
            return true;
        }
        ZoneId zone = zoneId();
        ZonedDateTime periodStart = oncePerDuration.startOfCurrentPeriod(now.withZoneSameInstant(zone));
        return !lastTrigTime.atZoneSameInstant(zone).isAfter(periodStart);
    }

    /** Time zone of the job's country/region. */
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
