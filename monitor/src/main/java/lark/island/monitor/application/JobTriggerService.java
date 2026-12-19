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
 * 应用服务：触发一次任务。
 * <p>
 * 通过仓储在行锁保护下读取聚合，并调用 {@code MonitorJob#claim} 决定是否真正触发，
 * 从而保证多实例部署时同一周期内只有一个实例成功触发。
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
