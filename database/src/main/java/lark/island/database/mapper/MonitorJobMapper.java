package lark.island.database.mapper;

import java.util.List;

import lark.island.database.record.MonitorJobRecord;
import org.apache.ibatis.annotations.Param;

public interface MonitorJobMapper {
    MonitorJobRecord selectByPrimaryKey(@Param("jobId") String jobId, @Param("countryRegionCode") String countryRegionCode);

    MonitorJobRecord selectByPrimaryKeySkipLocked(@Param("jobId") String jobId, @Param("countryRegionCode") String countryRegionCode);

    List<MonitorJobRecord> selectAll();

    int updateByPrimaryKey(MonitorJobRecord row);
}