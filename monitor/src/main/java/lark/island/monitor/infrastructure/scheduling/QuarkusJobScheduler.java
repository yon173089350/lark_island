package lark.island.monitor.infrastructure.scheduling;

import io.quarkus.scheduler.Scheduler;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import lark.island.monitor.application.port.JobScheduler;

import java.util.List;

/** Quarkus Scheduler implementation of {@link JobScheduler}. */
@ApplicationScoped
public class QuarkusJobScheduler implements JobScheduler {
    private final Scheduler scheduler;

    @Inject
    public QuarkusJobScheduler(Scheduler scheduler) {
        this.scheduler = scheduler;
    }

    @Override
    public void schedule(String scheduledJobName, String cron, Runnable task) {
        scheduler.newJob(scheduledJobName)
                .setCron(cron)
                .setTask(_ -> task.run())
                .schedule();
    }

    @Override
    public List<String> scheduledJobs() {
        return scheduler.getScheduledJobs().stream().map(Object::toString).toList();
    }
}
