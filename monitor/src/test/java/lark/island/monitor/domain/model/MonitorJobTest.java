package lark.island.monitor.domain.model;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MonitorJobTest {
    private static final JobId JOB_ID = new JobId("jobA", "HK");
    private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 12, 20, 10, 0, 30, 0, ZoneOffset.UTC);

    @Test
    void claim_firstTrigger_marksLastTrigTime() {
        MonitorJob job = job(JOB_ID, null);

        assertTrue(job.claim(NOW));
        assertEquals(NOW.toOffsetDateTime(), job.lastTrigTime());
    }

    @Test
    void claim_secondTriggerInSamePeriod_returnsFalseAndKeepsLastTrigTime() {
        MonitorJob job = job(JOB_ID, NOW.toOffsetDateTime());

        assertFalse(job.claim(NOW.plusSeconds(10)));
        assertEquals(NOW.toOffsetDateTime(), job.lastTrigTime());
    }

    @Test
    void claim_nextPeriod_returnsTrueAndUpdatesLastTrigTime() {
        MonitorJob job = job(JOB_ID, NOW.toOffsetDateTime());
        ZonedDateTime nextMinute = NOW.plusMinutes(1);

        assertTrue(job.claim(nextMinute));
        assertEquals(nextMinute.toOffsetDateTime(), job.lastTrigTime());
    }

    @Test
    void zoneId_unknownCountryRegionCode_throws() {
        MonitorJob job = job(new JobId("jobX", "XX"), null);

        assertThrows(NullPointerException.class, job::zoneId);
    }

    @Test
    void jobId_labelAndScheduledJobName() {
        assertEquals("jobA-HK", JOB_ID.label());
        assertEquals("jobA_HK_2", JOB_ID.scheduledJobName(2));
    }

    @Test
    void jobId_blankPart_throws() {
        assertThrows(IllegalArgumentException.class, () -> new JobId(" ", "HK"));
        assertThrows(IllegalArgumentException.class, () -> new JobId("jobA", null));
    }

    @Test
    void cronSchedule_emptyExpressions_throws() {
        assertThrows(IllegalArgumentException.class, () -> new CronSchedule(List.of()));
    }

    @Test
    void oncePerDuration_invalidValue_throws() {
        assertThrows(IllegalArgumentException.class, () -> OncePerDuration.parse("FORTNIGHT"));
    }

    private static MonitorJob job(JobId id, OffsetDateTime lastTrigTime) {
        return MonitorJob.restore(id, new CronSchedule(List.of("0 0/5 * * * ?")), OncePerDuration.parse("MINUTES"),
                null, null, lastTrigTime);
    }
}
