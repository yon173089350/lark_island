package lark.island.monitor.domain.model;

/** 任务标识值对象：jobId + countryRegionCode 共同构成聚合根的唯一标识。 */
public record JobId(String jobId, String countryRegionCode) {
    public JobId {
        if (jobId == null || jobId.isBlank()) {
            throw new IllegalArgumentException("jobId must not be blank");
        }
        if (countryRegionCode == null || countryRegionCode.isBlank()) {
            throw new IllegalArgumentException("countryRegionCode must not be blank");
        }
    }

    /** 日志展示用标识，如 jobA-HK。 */
    public String label() {
        return jobId + "-" + countryRegionCode;
    }

    /** 调度器注册用任务名，如 jobA_HK_0。 */
    public String scheduledJobName(int index) {
        return jobId + "_" + countryRegionCode + "_" + index;
    }
}
