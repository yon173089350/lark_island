package lark.island.monitor.infrastructure.persistence;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import jakarta.enterprise.context.ApplicationScoped;
import lark.island.database.record.MonitorJobRecord;
import lark.island.monitor.domain.model.CronSchedule;
import lark.island.monitor.domain.model.JobId;
import lark.island.monitor.domain.model.MonitorJob;
import lark.island.monitor.domain.model.OncePerDuration;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

/** Translator between the MyBatis row record ({@link MonitorJobRecord}) and the domain aggregate ({@link MonitorJob}). */
@ApplicationScoped
public class MonitorJobTranslator {
    private static final Type CRON_LIST_TYPE = new TypeToken<ArrayList<String>>() {
    }.getType();

    private final Gson gson = new Gson();

    public MonitorJob toDomain(MonitorJobRecord row) {
        // `row` (not `record`): `record` is a restricted identifier in Java (sonar java:S6213)
        List<String> cronExpressions = gson.fromJson(row.getCronJson(), CRON_LIST_TYPE);
        return MonitorJob.restore(
                new JobId(row.getJobId(), row.getCountryRegionCode()),
                new CronSchedule(cronExpressions),
                OncePerDuration.parse(row.getOncePerDuration()),
                row.getHoldStartTime(),
                row.getHoldEndTime(),
                row.getLastTrigTime());
    }

    public MonitorJobRecord toRecord(MonitorJob job) {
        return MonitorJobRecord.builder()
                .jobId(job.id().jobId())
                .countryRegionCode(job.id().countryRegionCode())
                .cronJson(gson.toJson(job.schedule().expressions()))
                .oncePerDuration(job.oncePerDuration().toString())
                .holdStartTime(job.holdStartTime())
                .holdEndTime(job.holdEndTime())
                .lastTrigTime(job.lastTrigTime())
                .build();
    }
}
