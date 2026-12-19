package lark.island.monitor.infrastructure.persistence;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import lark.island.database.mapper.MonitorJobMapper;
import lark.island.database.record.MonitorJobRecord;
import lark.island.database.util.DatastoreFactory;
import lark.island.monitor.domain.model.JobId;
import lark.island.monitor.domain.model.MonitorJob;
import lark.island.monitor.domain.repository.MonitorJobRepository;
import org.apache.ibatis.session.SqlSession;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** MyBatis implementation of {@link MonitorJobRepository}. */
@ApplicationScoped
public class MyBatisMonitorJobRepository implements MonitorJobRepository {
    private final MonitorJobTranslator translator;

    @Inject
    public MyBatisMonitorJobRepository(MonitorJobTranslator translator) {
        this.translator = translator;
    }

    @Override
    public List<MonitorJob> findAll() {
        try (SqlSession session = DatastoreFactory.openSession()) {
            return session.getMapper(MonitorJobMapper.class).selectAll().stream()
                    .map(translator::toDomain)
                    .toList();
        }
    }

    @Override
    public Optional<Boolean> executeLocked(JobId jobId, Predicate<MonitorJob> work) {
        try (SqlSession session = DatastoreFactory.openSession()) {
            MonitorJobMapper mapper = session.getMapper(MonitorJobMapper.class);
            MonitorJobRecord row = mapper.selectByPrimaryKeySkipLocked(jobId.jobId(), jobId.countryRegionCode());
            if (row == null) {
                return Optional.empty();
            }
            MonitorJob job = translator.toDomain(row);
            if (!work.test(job)) {
                // Aggregate not modified: do not commit; closing the session rolls back and releases the row lock
                return Optional.of(false);
            }
            mapper.updateByPrimaryKey(translator.toRecord(job));
            session.commit();
            return Optional.of(true);
        }
    }
}
