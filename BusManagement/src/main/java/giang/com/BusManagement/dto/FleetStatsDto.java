package giang.com.BusManagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Strategic Analytics — tab "Đội xe".
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FleetStatsDto {
    private long totalBuses;
    private long readyCount;
    private long travelingCount;
    private long repairingCount;
    /** Số xe có chuyến hôm nay, không tính chuyến đã hủy (lỗi #54) — không phải số xe đang mang trạng thái TRAVELING. */
    private long busesWithTripToday;
    /** busesWithTripToday / totalBuses. */
    private double utilizationRate;
    /** Doughnut: phân bố theo BusStatus. */
    private ChartSeriesDto statusChart;
    /** Bar: số xe theo từng BusType. */
    private ChartSeriesDto busTypeChart;
}
