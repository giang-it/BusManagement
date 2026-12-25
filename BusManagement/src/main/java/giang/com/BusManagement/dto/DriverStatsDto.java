package giang.com.BusManagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Strategic Analytics — tab "Tài xế".
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DriverStatsDto {
    private long totalDrivers;
    private long activeDrivers;
    private long inactiveDrivers;
    private long expiringLicenseCount;
    private double avgExperienceYears;
    private List<DriverWorkloadDto> topLoadedDrivers;
    /** Doughnut: active vs inactive. */
    private ChartSeriesDto activeInactiveChart;
    /** Ai đã đủ, chưa đủ ngày nghỉ, tháng này và tháng sau (LD-13, đề cương I.3.b). */
    private RestDayViewDto restDays;
}
