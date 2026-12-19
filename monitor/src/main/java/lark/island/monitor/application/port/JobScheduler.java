package lark.island.monitor.application.port;

import java.util.List;

/** Scheduler port: registers jobs with the concrete scheduler implementation (currently Quarkus Scheduler). */
public interface JobScheduler {

    /**
     * Registers a scheduled job.
     *
     * @param scheduledJobName unique job name within the scheduler
     * @param cron             cron expression
     * @param task             action executed when the job is due
     */
    void schedule(String scheduledJobName, String cron, Runnable task);

    /** Descriptions of the registered jobs, used for logging. */
    List<String> scheduledJobs();
}
