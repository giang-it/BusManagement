package giang.com.BusManagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Strategic Analytics — tab "Chuyến tăng cường".
 * Suy ra từ Trip.isExtraTrip + Trip.status, không có entity/audit riêng cho đề xuất của máy; không tính lịch sử mô phỏng
 * (TripRepository.countAiSuggestionsByStatus). Đơn vị là CHUYẾN: một vòng dự báo hai lượt đếm là hai.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AiStatsDto {
    private long totalSuggested;
    private long activatedCount;
    /** Chuyến CANCELLED: bị từ chối lúc duyệt, hoặc hủy sau khi đã duyệt — trạng thái không phân biệt hai ca. */
    private long cancelledCount;
    private long pendingCount;
    /** Doughnut: activated / cancelled / pending. */
    private ChartSeriesDto outcomeChart;
}
