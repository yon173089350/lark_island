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

/** MyBatis 行记录（{@link MonitorJobRecord}）与领域聚合（{@link MonitorJob}）之间的翻译器。 */
@ApplicationScoped
public class MonitorJobTranslator {
    private static final Type CRON_LIST_TYPE = new TypeToken<ArrayList<String>>() {
    }.getType();

    private final Gson gson = new Gson();

    public MonitorJob toDomain(MonitorJobRecord record) {
        List<String> cronExpressions = gson.fromJson(record.getCronJson(), CRON_LIST_TYPE);
        return MonitorJob.restore(
                new JobId(record.getJobId(), record.getCountryRegionCode()),
                new CronSchedule(cronExpressions),
                OncePerDuration.parse(record.getOncePerDuration()),
                record.getHoldStartTime(),
                record.getHoldEndTime(),
                record.getLastTrigTime());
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
