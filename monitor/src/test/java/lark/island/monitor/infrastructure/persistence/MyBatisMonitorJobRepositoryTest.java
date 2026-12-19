package lark.island.monitor.infrastructure.persistence;

import lark.island.database.util.DatastoreFactory;
import lark.island.monitor.domain.model.JobId;
import lark.island.monitor.domain.model.MonitorJob;
import lark.island.monitor.domain.repository.MonitorJobRepository;
import org.apache.ibatis.session.SqlSession;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MyBatisMonitorJobRepositoryTest {
    private static final JobId JOB_A = new JobId("jobA", "HK");
    private static final JobId JOB_C = new JobId("jobC", "HK");
    private static final MonitorJobRepository repository =
            new MyBatisMonitorJobRepository(new MonitorJobTranslator());

    @BeforeAll
    static void initDatabase() {
        System.setProperty("connectionURL", "jdbc:h2:mem:monitor_repo;DB_CLOSE_DELAY=-1");
        System.setProperty("userId", "sa");
        System.setProperty("password", "sa");
        System.setProperty("driverClass", "org.h2.Driver");
        DatastoreFactory.init();
        try (SqlSession session = DatastoreFactory.openSession();
             Statement stmt = session.getConnection().createStatement()) {
            stmt.execute("DROP TABLE IF EXISTS monitor_job");
            stmt.execute("CREATE TABLE monitor_job" +
                    "(" +
                    "    job_id CHARACTER VARYING," +
                    "    country_region_code CHARACTER VARYING," +
                    "    cron_json CHARACTER VARYING," +
                    "    once_per_duration CHARACTER VARYING," +
                    "    hold_start_time TIMESTAMP WITH TIME ZONE," +
                    "    hold_end_time TIMESTAMP WITH TIME ZONE," +
                    "    last_trig_time TIMESTAMP WITH TIME ZONE" +
                    ")");
            stmt.execute("INSERT INTO monitor_job(job_id, country_region_code, cron_json, once_per_duration) " +
                    "VALUES ('jobA', 'HK', '[\"0 0/5 * * * ?\"]', 'MINUTES')");
            try (PreparedStatement ps = session.getConnection().prepareStatement(
                    "INSERT INTO monitor_job(job_id, country_region_code, cron_json, once_per_duration, last_trig_time) " +
                            "VALUES (?, ?, ?, ?, ?)")) {
                ps.setString(1, "jobC");
                ps.setString(2, "HK");
                ps.setString(3, "[\"0 0/5 * * * ?\",\"0 30/5 * * * ?\"]");
                ps.setString(4, "MINUTES");
                ps.setObject(5, OffsetDateTime.of(2026, 12, 20, 10, 0, 20, 0, ZoneOffset.UTC));
                ps.executeUpdate();
            }
            session.commit();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void findAll_mapsRecordsToDomainAggregates() {
        List<MonitorJob> jobs = repository.findAll();

        assertEquals(2, jobs.size());
        MonitorJob jobC = find(jobs, JOB_C);
        assertEquals(List.of("0 0/5 * * * ?", "0 30/5 * * * ?"), jobC.schedule().expressions());
        assertEquals("MINUTES", jobC.oncePerDuration().toString());
        assertTrue(jobC.lastTrigTime() != null);
    }

    @Test
    void executeLocked_dueJob_updatesLastTrigTime() {
        ZonedDateTime now = ZonedDateTime.of(2026, 12, 20, 11, 0, 30, 0, ZoneOffset.UTC);

        assertEquals(Optional.of(true), repository.executeLocked(JOB_A, job -> job.claim(now)));

        MonitorJob reloaded = find(repository.findAll(), JOB_A);
        assertEquals(now.toInstant(), reloaded.lastTrigTime().toInstant());
    }

    @Test
    void executeLocked_alreadyTriggeredInCurrentPeriod_returnsFalse() {
        ZonedDateTime now = ZonedDateTime.of(2026, 12, 20, 10, 0, 30, 0, ZoneOffset.UTC);

        assertEquals(Optional.of(false), repository.executeLocked(JOB_C, job -> job.claim(now)));

        MonitorJob reloaded = find(repository.findAll(), JOB_C);
        assertEquals(OffsetDateTime.of(2026, 12, 20, 10, 0, 20, 0, ZoneOffset.UTC).toInstant(),
                reloaded.lastTrigTime().toInstant());
    }

    @Test
    void executeLocked_unknownJob_returnsEmpty() {
        assertEquals(Optional.empty(), repository.executeLocked(new JobId("missing", "HK"), job -> true));
    }

    private static MonitorJob find(List<MonitorJob> jobs, JobId jobId) {
        return jobs.stream()
                .filter(job -> job.id().equals(jobId))
                .findFirst()
                .orElseThrow();
    }
}
