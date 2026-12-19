package lark.island.monitor.domain.repository;

import lark.island.monitor.domain.model.JobId;
import lark.island.monitor.domain.model.MonitorJob;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** Repository port for the monitor job aggregate, implemented by the infrastructure layer. */
public interface MonitorJobRepository {

    List<MonitorJob> findAll();

    /**
     * Locks the given job within a single transaction (SELECT ... FOR UPDATE SKIP LOCKED) and runs work.
     * <p>
     * work receives the locked aggregate and returns true when the aggregate was modified (write back and commit),
     * or false when no write-back is needed (roll back and release the lock).
     *
     * @return Optional.empty(): the job does not exist or is locked by another instance;
     *         Optional.of(true): modified and committed;
     *         Optional.of(false): work did not modify the aggregate, rolled back.
     */
    Optional<Boolean> executeLocked(JobId jobId, Predicate<MonitorJob> work);
}
