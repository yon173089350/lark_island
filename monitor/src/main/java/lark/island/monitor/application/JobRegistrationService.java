package lark.island.monitor.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import lark.island.monitor.application.port.JobScheduler;
import lark.island.monitor.domain.model.JobId;
import lark.island.monitor.domain.model.MonitorJob;
import lark.island.monitor.domain.repository.MonitorJobRepository;
import lombok.extern.log4j.Log4j2;

import java.util.List;

/** 应用服务：启动时把所有监控任务的每个 Cron 表达式注册到调度器。 */
@ApplicationScoped
@Log4j2
public class JobRegistrationService {
    private final MonitorJobRepository repository;
    private final JobScheduler scheduler;
    private final JobTriggerService triggerService;

    @Inject
    public JobRegistrationService(MonitorJobRepository repository, JobScheduler scheduler,
                                  JobTriggerService triggerService) {
        this.repository = repository;
        this.scheduler = scheduler;
        this.triggerService = triggerService;
    }

    public void registerAll() {
        repository.findAll().forEach(this::register);
        log.info("Scheduled jobs: {}", scheduler.scheduledJobs());
    }

    private void register(MonitorJob job) {
        JobId jobId = job.id();
        List<String> cronExpressions = job.schedule().expressions();
        for (int i = 0; i < cronExpressions.size(); i++) {
            scheduler.schedule(jobId.scheduledJobName(i), cronExpressions.get(i), () -> triggerService.trigger(jobId));
        }
    }
}
