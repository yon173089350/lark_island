package lark.island.monitor.application;

import lark.island.monitor.domain.model.CronSchedule;
import lark.island.monitor.domain.model.JobId;
import lark.island.monitor.domain.model.MonitorJob;
import lark.island.monitor.domain.model.OncePerDuration;
import lark.island.monitor.support.InMemoryMonitorJobRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class JobTriggerServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-20T10:00:30Z");
    private static final JobId JOB_ID = new JobId("jobA", "HK");

    private InMemoryMonitorJobRepository repository;
    private JobTriggerService service;

    @BeforeEach
    void setUp() {
        repository = new InMemoryMonitorJobRepository();
        service = new JobTriggerService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void trigger_dueJob_updatesLastTrigTime() {
        repository.add(job(null));

        service.trigger(JOB_ID);

        assertEquals(NOW, repository.get(JOB_ID).lastTrigTime().toInstant());
        assertEquals(1, repository.updateCount());
    }

    @Test
    void trigger_alreadyTriggeredInCurrentPeriod_keepsLastTrigTime() {
        OffsetDateTime lastTrigTime = OffsetDateTime.ofInstant(NOW.minusSeconds(10), ZoneOffset.UTC);
        repository.add(job(lastTrigTime));

        service.trigger(JOB_ID);

        assertEquals(lastTrigTime, repository.get(JOB_ID).lastTrigTime());
        assertEquals(0, repository.updateCount());
    }

    @Test
    void trigger_unknownJob_doesNothing() {
        service.trigger(JOB_ID);

        assertNull(repository.get(JOB_ID));
        assertEquals(0, repository.updateCount());
    }

    private static MonitorJob job(OffsetDateTime lastTrigTime) {
        return MonitorJob.restore(JOB_ID, new CronSchedule(List.of("0 0/5 * * * ?")), OncePerDuration.parse("MINUTES"),
                null, null, lastTrigTime);
    }
}
