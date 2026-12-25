package giang.com.BusManagement.domain;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Soft-delete design:
 *   - @SQLDelete : mọi lệnh JPA delete() sẽ chạy UPDATE trips SET is_deleted=true
 *                  thay vì DELETE vật lý, bảo toàn toàn vẹn FK và lịch sử giao dịch.
 *   - @SQLRestriction: Hibernate tự động thêm WHERE is_deleted=false vào MỌI câu
 *                  SELECT, khiến các chuyến đã xóa vô hình với toàn bộ query layer.
 *
 * @DynamicUpdate (Phase 9 P9-2, F-1 trong docs/development/booking_decisions.md): câu UPDATE chỉ ghi những cột
 * thật sự đổi. Từ khi có đặt vé, tickets_sold là bộ đếm do BookingService tăng dưới khoá (ĐV-3); một lối khác
 * nạp chuyến, đổi một trường (trạng thái ở bảng điều hành, giá ở form Sửa…) rồi lưu sẽ không còn ghi lại số
 * vé cũ mà nó đọc trước đó, nên không xoá mất vé vừa bán giữa hai bước. Lối nào cố ý đổi số vé thì vẫn ghi.
 * Cổng Sửa cũng cần nó: Hibernate flush phiên trước câu khoá TripRepository.lockTicketsSold, và lần flush đó
 * không được chép lại số vé cũ (xem javadoc của câu đó).
 */
@DynamicUpdate
@SQLDelete(sql = "UPDATE trips SET is_deleted = true WHERE id = ?")
@SQLRestriction("is_deleted = false")
@Entity
@Table(name = "trips", indexes = @jakarta.persistence.Index(name = "idx_trips_forecast_loop", columnList = "forecast_loop_id"))
@Data
@EqualsAndHashCode(onlyExplicitlyIncluded = true) // equals/hashCode CHỈ theo id — xem quy ước ở User.driver
public class Trip {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    // Các association bên dưới đều LAZY và được @ToString.Exclude: log một Trip
    // không kéo cả route/bus/driver/coDrivers... và không lazy-load. Chúng cũng
    // không nằm trong equals/hashCode (chỉ id được Include). Xem quy ước ở
    // User.driver.

    // Liên kết với Route
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "route_id")
    private Route route;

    // Xe được gán
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bus_id")
    private Bus bus;

    // Tài xế chính
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "driver_id")
    private Driver driver;

    // === PHỤ XE (mới thêm) ===
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assistant_id")
    private Driver assistant; // Phụ xe/Conductor (cũng là Driver nhưng vai trò khác)

    // === TÀI XẾ PHỤ (mới thêm để hỗ trợ chuyến đi > 8h) ===
    @ToString.Exclude
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "trip_co_drivers", joinColumns = @JoinColumn(name = "trip_id"), inverseJoinColumns = @JoinColumn(name = "user_id"))
    private java.util.List<Driver> coDrivers = new java.util.ArrayList<>();

    @Column(name = "departure_time")
    private LocalDateTime departureTime;

    @Column(name = "arrival_time_expected")
    private LocalDateTime arrivalTimeExpected;

    @Column(name = "total_seats")
    private int totalSeats;

    @Column(name = "tickets_sold", columnDefinition = "INT DEFAULT 0")
    private int ticketsSold = 0;

    @Column(name = "price", precision = 10, scale = 2)
    private BigDecimal price;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private TripStatus status = TripStatus.PENDING_APPROVAL;

    // Self-reference: Chuyến gốc (nếu đây là chuyến tăng cường)
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "original_trip_id")
    private Trip originalTrip;

    @Column(name = "is_extra_trip", columnDefinition = "BOOLEAN DEFAULT FALSE")
    private boolean isExtraTrip = false;

    @Column(name = "sale_opened_at")
    private LocalDateTime saleOpenedAt;

    /**
     * Thời điểm bản ghi chuyến được tạo. Hibernate tự đóng dấu khi INSERT
     * (@CreationTimestamp), không bao giờ set thủ công và không đổi khi UPDATE
     * (updatable = false).
     *
     * Khác với saleOpenedAt (mốc nghiệp vụ — thời điểm mở bán vé, do FSM đóng
     * dấu khi chuyển sang ACTIVE): createdAt là mốc kỹ thuật (thời điểm bản ghi
     * được insert), phục vụ audit và các phân tích dựa trên tốc độ đặt vé
     * (booking velocity) sau này. KHÔNG dùng làm trục thời gian cho Demand
     * Forecast (Phase 6) — trục đó là departureTime, vì backfill dữ liệu lịch
     * sử (Phase 5) không thể set createdAt về quá khứ (@CreationTimestamp
     * luôn đóng dấu lúc INSERT, không phụ thuộc giá trị gán thủ công).
     *
     * LƯU Ý: các chuyến đã tồn tại trong DB trước khi cột này được thêm sẽ có
     * giá trị NULL (@CreationTimestamp chỉ điền lúc INSERT). Nơi nào đọc field
     * này phải xử lý null.
     */
    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    /**
     * Cờ xóa mềm. TRUE = đã bị xóa (ẩn khỏi mọi query do @SQLRestriction).
     * Không bao giờ nên được đặt trực tiếp — luôn dùng tripRepository.delete(trip)
     * hoặc TripService.deleteTrip() để kích hoạt @SQLDelete.
     */
    @Column(name = "is_deleted", nullable = false, columnDefinition = "BOOLEAN DEFAULT FALSE")
    private boolean isDeleted = false;

    // === HELPER METHODS ===

    // Tính tỉ lệ lấp đầy ghế
    public double getOccupancyRate() {
        if (totalSeats == 0)
            return 0;
        return (double) ticketsSold / totalSeats;
    }

    // Kiểm tra có cần tăng cường không (> 90% ghế)
    public boolean needsReinforcement() {
        return exceedsReinforcementThreshold(ticketsSold, totalSeats);
    }

    // Tính thời gian chuyến (giờ)
    public double getTripDurationHours() {
        if (departureTime == null || arrivalTimeExpected == null)
            return 0;
        return java.time.Duration.between(departureTime, arrivalTimeExpected).toMinutes() / 60.0;
    }

    /** Hours the trip has been open for sale (0 if not yet opened). */
    public long getHoursOnSale() {
        if (saleOpenedAt == null)
            return 0;
        return java.time.Duration.between(saleOpenedAt, LocalDateTime.now()).toHours();
    }

    /** Hours until departure from now (negative = already departed). */
    public long getHoursUntilDeparture() {
        if (departureTime == null)
            return 0;
        return java.time.Duration.between(LocalDateTime.now(), departureTime).toHours();
    }

    /**
     * Ngưỡng "cần tăng cường" (> 90% ghế) — định nghĩa DUY NHẤT, cho một chuyến (needsReinforcement) và cho
     * cả một khung (job 10 giây từ route pairs CT8c: tổng vé ÷ tổng ghế của mọi chuyến đang bán trong khung).
     */
    public static boolean exceedsReinforcementThreshold(int sold, int seats) {
        return seats > 0 && (double) sold / seats > 0.90;
    }

    /**
     * Vòng tăng cường do máy tạo — job đêm từ dự báo (route pairs CT8b, CM-26 cách K1), hay job 10 giây từ vé bán
     * thật (LD-12, {@link #loopByScan}): id của chuyến thêm của vòng — chuyến thêm trỏ vào chính nó, lượt đi kèm (về
     * ngay / đưa xe tới) trỏ vào chuyến thêm. Null = chuyến không thuộc vòng nào. Cột cho phép null, thêm bằng ddl-auto=update; đặt
     * ở cuối lớp để không xê dịch số dòng mà các bài học đang trích.
     */
    @jakarta.persistence.Column(name = "forecast_loop_id")
    private Long forecastLoopId;

    /**
     * Route pairs CT9 (CM-29): true ở mọi lượt của một VÒNG GIỮ XE do job đêm tạo — chuyến thêm đi, xe và kíp
     * chờ ở bến xa, rồi chuyến thêm về; lượt thứ hai cũng là một chuyến thêm của khung nó, không phải lượt đi
     * kèm chở khách còn tràn. Job đêm cần biết điều đó để giữ / rút vòng theo cả hai khung và để không đề xuất
     * lại hai khung khi Admin từ chối; null / false = vòng dự báo thường (CT8b) hay không phải vòng dự báo.
     * Cột cho phép null, thêm bằng ddl-auto=update, ở cuối lớp như forecastLoopId.
     */
    @jakarta.persistence.Column(name = "forecast_loop_hold")
    private Boolean forecastLoopHold;

    /** Lượt này thuộc một vòng giữ xe do job đêm tạo (CT9). */
    public boolean isHeldForecastLoop() {
        return Boolean.TRUE.equals(forecastLoopHold);
    }

    /**
     * LD-12 (2026-12-25): true ở mọi lượt của một vòng do JOB 10 GIÂY tạo — khung bán vé thật quá 90% — thay vì do job
     * đêm tạo từ dự báo. Hai loại vòng dùng chung {@link #forecastLoopId} và mọi luật "cả vòng" (duyệt, từ chối, hủy,
     * xóa, khoá form Sửa, nhắc đổi theo). Chỉ khác ai được rút nó: job đêm rút và đếm vòng DỰ BÁO theo dự báo, nên không
     * được đụng tới vòng này, và Admin từ chối vòng này không khoá khung của dự báo. null / false = vòng dự báo hay
     * không thuộc vòng nào. Cột cho phép null, thêm bằng ddl-auto=update, như forecastLoopHold.
     */
    @jakarta.persistence.Column(name = "loop_by_scan")
    private Boolean loopByScan;

    /** Lượt này thuộc một vòng do job 10 giây tạo theo vé bán thật (LD-12). */
    public boolean isScanLoop() {
        return Boolean.TRUE.equals(loopByScan);
    }

    /** Tên vòng cho mọi câu báo và nhãn: "vòng dự báo #12" (job đêm), "vòng theo vé bán #12" (job 10 giây); null = không thuộc vòng. */
    public String getLoopLabel() {
        return forecastLoopId == null ? null : (isScanLoop() ? "vòng theo vé bán #" : "vòng dự báo #") + forecastLoopId;
    }

}