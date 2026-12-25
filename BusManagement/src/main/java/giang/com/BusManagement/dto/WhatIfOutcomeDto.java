package giang.com.BusManagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * PHASE 8 — MỘT cột kết quả mô phỏng (dùng cho cả "hiện trạng" lẫn "kịch bản"),
 * để giao diện đặt hai cột cạnh nhau so sánh.
 *
 * Mọi con số ở đây là ước tính TỔNG HỢP, tính bằng số học trên các đại lượng
 * tổng (đội xe, tài xế, dự báo, tham số chi phí) — KHÔNG chạy lại engine phân
 * công. Xem honesty banner trên màn và Developer Notes trong THESIS_ROADMAP.md.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WhatIfOutcomeDto {

    // --- Nguồn lực trong kịch bản ---
    private int availableBuses;
    private int activeDrivers;
    /** Tổng ghế của đội xe khả dụng trong kịch bản (READY + Δxe × sức chứa TB). */
    private long totalSeats;

    // --- Năng lực suy ra ---
    private double busThroughputPerDay;
    private double driverThroughputPerDay;
    /** min(busThroughput, driverThroughput) — số chuyến/ngày đội xe kham được. */
    private double servablePerDay;
    /** Trung bình mỗi ngày, số chuyến đã có trong lịch (LD-14); không đổi theo cần gạt. */
    private double scheduledPerDay;
    /** Trung bình mỗi ngày, năng lực còn lại cho chuyến thêm sau lịch đã có; tính theo TỪNG ngày rồi mới lấy trung bình. */
    private double sparePerDay;
    /** Có ngày mà năng lực không đủ cho cả lịch đã có. */
    private boolean scheduleShort;
    /** Bên bó nhỏ hơn khi thiếu năng lực — "mua xe hay tuyển tài xế". */
    private WhatIfBottleneck bottleneck;

    // --- Nhu cầu vs độ phủ (đơn vị: chuyến thêm, từ GĐ6 — QĐ-17) ---
    /** Số ngày-khung vượt ngưỡng tăng cường tại hệ số nhu cầu của kịch bản. */
    private int hotSlots;
    /**
     * Số chuyến thêm các khung đó cần = Σ (số chuyến cần − 1). Ở 100% bằng số chuyến thêm còn thiếu của màn Đề Xuất
     * (số thẻ + số vòng giữ xe, CT9).
     */
    private int extraTripsNeeded;
    /**
     * Số chuyến thêm phủ được, cộng dồn THEO TỪNG NGÀY:
     * {@code floor(Σ_ngày min(số chuyến thêm cần trong ngày, năng lực còn lại của ngày đó))}.
     *
     * Cố ý KHÔNG phải {@code min(extraTripsNeeded, servablePerDay × số ngày)} — công
     * thức gộp đó cho năng lực nhàn rỗi của ngày vắng "cho vay" sang ngày cao điểm, và
     * vì nhu cầu dự báo dồn cục nên nó báo đủ năng lực trong khi thực tế đang
     * thiếu. Xem javadoc của {@code WhatIfSimulationService} và
     * docs/todo/current_bugs_found.md mục #7.
     */
    private int coverable;
    /** extraTripsNeeded − coverable — số chuyến thêm cần nhưng không phủ nổi. */
    private int gap;
    /** coverable ÷ extraTripsNeeded (%). null khi không cần chuyến thêm nào. */
    private Double coveragePct;

    // --- Tài chính của kế hoạch PHỦ ĐƯỢC (theo tham số chi phí của cột này) ---
    /** null nếu thiếu tham số/quãng đường cho mọi chuyến. */
    private BigDecimal estimatedCost;
    /** Theo khách tràn của từng chuyến thêm; null nếu không khung nào có giá vé lịch sử. */
    private BigDecimal estimatedRevenue;
    /** revenue − cost; null khi thiếu doanh thu. Có thể âm (hiển thị đỏ). */
    private BigDecimal estimatedProfit;

    /** Trong kế hoạch phủ được, số chuyến thêm có lãi kỳ vọng dương. */
    private int profitableTrips;
    /** Lãi nếu chỉ chạy các chuyến đó; null khi không chuyến nào có lãi. */
    private BigDecimal profitableProfit;
}
