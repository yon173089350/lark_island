package lark.island.monitor.application;

import lark.island.monitor.application.port.JobScheduler;
import lark.island.monitor.domain.model.CronSchedule;
import lark.island.monitor.domain.model.JobId;
import lark.island.monitor.domain.model.MonitorJob;
import lark.island.monitor.domain.model.OncePerDuration;
import lark.island.monitor.support.InMemoryMonitorJobRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JobRegistrationServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-20T10:00:30Z");
    private static final JobId JOB_ID = new JobId("jobB", "UK");

    private InMemoryMonitorJobRepository repository;
    private RecordingScheduler scheduler;
    private JobRegistrationService service;

    @BeforeEach
    void setUp() {
        repository = new InMemoryMonitorJobRepository();
        scheduler = new RecordingScheduler();
        JobTriggerService triggerService = new JobTriggerService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
        service = new JobRegistrationService(repository, scheduler, triggerService);
    }

    @Test
    void registerAll_registersOneScheduledJobPerCronExpression() {
        repository.add(job("0 0 * * * ?", "0 30 * * * ?"));

        service.registerAll();

        assertEquals(List.of("jobB_UK_0", "jobB_UK_1"), new ArrayList<>(scheduler.tasks.keySet()));
        assertEquals("0 0 * * * ?", scheduler.crons.get("jobB_UK_0"));
        assertEquals("0 30 * * * ?", scheduler.crons.get("jobB_UK_1"));
    }

    @Test
    void registeredTask_triggersJobThroughTriggerService() {
        repository.add(job("0 0 * * * ?"));

        service.registerAll();
        scheduler.tasks.get("jobB_UK_0").run();

        assertEquals(NOW, repository.get(JOB_ID).lastTrigTime().toInstant());
        assertEquals(1, repository.updateCount());
    }

    @Test
    void registerAll_noJobs_registersNothing() {
        service.registerAll();

        assertEquals(0, scheduler.tasks.size());
        assertEquals(List.of(), scheduler.scheduledJobs());
    }

    private static MonitorJob job(String... cronExpressions) {
        return MonitorJob.restore(JOB_ID, new CronSchedule(List.of(cronExpressions)), OncePerDuration.parse("HOURS"),
                null, null, null);
    }

    private static final class RecordingScheduler implements JobScheduler {
        private final Map<String, Runnable> tasks = new LinkedHashMap<>();
        private final Map<String, String> crons = new LinkedHashMap<>();

        @Override
        public void schedule(String scheduledJobName, String cron, Runnable task) {
            tasks.put(scheduledJobName, task);
            crons.put(scheduledJobName, cron);
        }

        @Override
        public List<String> scheduledJobs() {
            return List.copyOf(crons.keySet());
        }
    }
}
