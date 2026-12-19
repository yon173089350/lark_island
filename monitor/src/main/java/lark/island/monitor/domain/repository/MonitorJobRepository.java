package lark.island.monitor.domain.repository;

import lark.island.monitor.domain.model.JobId;
import lark.island.monitor.domain.model.MonitorJob;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** 监控任务聚合的仓储端口，由基础设施层实现。 */
public interface MonitorJobRepository {

    List<MonitorJob> findAll();

    /**
     * 在单个事务中锁定指定任务（SELECT ... FOR UPDATE SKIP LOCKED）并执行 work。
     * <p>
     * work 收到已加锁的聚合，返回 true 表示聚合已被修改（写回并提交），返回 false 表示无需写回（回滚释放锁）。
     *
     * @return Optional.empty()：任务不存在或正被其他实例锁定；
     *         Optional.of(true)：已修改并提交；
     *         Optional.of(false)：work 未修改聚合，已回滚。
     */
    Optional<Boolean> executeLocked(JobId jobId, Predicate<MonitorJob> work);
}
