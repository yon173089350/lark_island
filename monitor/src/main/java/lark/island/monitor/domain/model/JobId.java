package lark.island.monitor.domain.model;

/** Job identity value object: jobId + countryRegionCode together form the aggregate root's unique identity. */
public record JobId(String jobId, String countryRegionCode) {
    public JobId {
        if (jobId == null || jobId.isBlank()) {
            throw new IllegalArgumentException("jobId must not be blank");
        }
        if (countryRegionCode == null || countryRegionCode.isBlank()) {
            throw new IllegalArgumentException("countryRegionCode must not be blank");
        }
    }

    /** Label used for logging, e.g. jobA-HK. */
    public String label() {
        return jobId + "-" + countryRegionCode;
    }

    /** Job name used for scheduler registration, e.g. jobA_HK_0. */
    public String scheduledJobName(int index) {
        return jobId + "_" + countryRegionCode + "_" + index;
    }
}
