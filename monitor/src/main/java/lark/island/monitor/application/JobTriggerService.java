package lark.island.monitor.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import lark.island.monitor.domain.model.JobId;
import lark.island.monitor.domain.repository.MonitorJobRepository;
import lombok.extern.log4j.Log4j2;

import java.time.Clock;
import java.time.ZonedDateTime;
import java.util.Optional;

/**
 * Application service: triggers a job once.
 * <p>
 * Loads the aggregate through the repository under a row lock and calls {@code MonitorJob#claim} to decide
 * whether to actually fire, ensuring that only one instance fires within the same period in a multi-instance deployment.
 */
@ApplicationScoped
@Log4j2
public class JobTriggerService {
    private final MonitorJobRepository repository;
    private final Clock clock;

    @Inject
    public JobTriggerService(MonitorJobRepository repository) {
        this(repository, Clock.systemDefaultZone());
    }

    JobTriggerService(MonitorJobRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public void trigger(JobId jobId) {
        ZonedDateTime now = ZonedDateTime.now(clock);
        Optional<Boolean> outcome = repository.executeLocked(jobId, job -> {
            if (job.claim(now)) {
                return true;
            }
            log.info("Job[{}] has been called successfully in {}", job.id().label(), job.oncePerDuration());
            return false;
        });
        if (outcome.isEmpty()) {
            log.info("Record not found for Job[{}], might being scheduled by other instance...", jobId.label());
        }
    }
}
