package lark.island.monitor.support;

import lark.island.monitor.domain.model.JobId;
import lark.island.monitor.domain.model.MonitorJob;
import lark.island.monitor.domain.repository.MonitorJobRepository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/** In-memory repository for tests. */
public class InMemoryMonitorJobRepository implements MonitorJobRepository {
    private final Map<JobId, MonitorJob> jobs = new LinkedHashMap<>();
    private int updateCount;

    public void add(MonitorJob job) {
        jobs.put(job.id(), job);
    }

    public MonitorJob get(JobId jobId) {
        return jobs.get(jobId);
    }

    public int updateCount() {
        return updateCount;
    }

    @Override
    public List<MonitorJob> findAll() {
        return List.copyOf(jobs.values());
    }

    @Override
    public Optional<Boolean> executeLocked(JobId jobId, Predicate<MonitorJob> work) {
        MonitorJob job = jobs.get(jobId);
        if (job == null) {
            return Optional.empty();
        }
        boolean changed = work.test(job);
        if (changed) {
            updateCount++;
        }
        return Optional.of(changed);
    }
}
