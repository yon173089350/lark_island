package lark.island.database.record;

import java.time.OffsetDateTime;
import lombok.Builder;
import lombok.Data;

/** Row record for the monitor_job table (persistence model, generated/maintained by MyBatis Generator; see the monitor module for the domain model). */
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
