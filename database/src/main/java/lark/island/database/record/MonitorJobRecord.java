package lark.island.database.record;

import java.time.OffsetDateTime;
import lombok.Builder;
import lombok.Data;

/** monitor_job 表行记录（持久化模型，由 MyBatis Generator 生成/维护；领域模型见 monitor 模块）。 */
@Data
@Builder
public class MonitorJobRecord {
    private String jobId;

    private String countryRegionCode;

    private String cronJson;

    private String oncePerDuration;

    private OffsetDateTime holdStartTime;

    private OffsetDateTime holdEndTime;

    private OffsetDateTime lastTrigTime;
}
