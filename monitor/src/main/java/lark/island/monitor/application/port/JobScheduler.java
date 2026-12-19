package lark.island.monitor.application.port;

import java.util.List;

/** 调度器端口：把任务注册到具体调度实现（当前为 Quarkus Scheduler）。 */
public interface JobScheduler {

    /**
     * 注册一个调度任务。
     *
     * @param scheduledJobName 调度器内唯一任务名
     * @param cron             Cron 表达式
     * @param task             到期时执行的动作
     */
    void schedule(String scheduledJobName, String cron, Runnable task);

    /** 已注册任务的描述列表，用于日志展示。 */
    List<String> scheduledJobs();
}
