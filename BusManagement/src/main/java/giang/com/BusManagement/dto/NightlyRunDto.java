package giang.com.BusManagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Kết quả một lần chạy job đêm (route pairs CT8, QĐ-24): ai kích hoạt, mỗi bước làm được gì, bước nào lỗi. Chỉ
 * giữ trong bộ nhớ (lần chạy gần nhất), hiện trên màn Đề xuất.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class NightlyRunDto {

    /** "hẹn giờ 01:00", "chạy bù khi khởi động", "Admin bấm Chạy ngay". */
    private String trigger;
    private LocalDateTime startedAt;
    private long elapsedMillis;

    // ── Bước khách ảo đặt vé (Phase 9 P9-3, ĐV-11): chạy đầu tiên, cùng công tắc với bước 1 ──
    /** Số khách ảo có chỗ (mỗi khách 1 vé). */
    private int customersBooked;
    /** Số khách ảo bị từ chối vì cả khung hết chỗ. */
    private int customersRefused;
    /** Số khung có khách ảo đặt trong lần chạy. */
    private int customerSlots;
    /** Số khung có khách tới hạn mà chưa có chuyến đang bán — khách chờ đêm sau (ĐV-13). */
    private int customerSlotsWaiting;

    // ── Bước 1: vận hành mô phỏng (CM-23) ──
    /** Hai bước mô phỏng (khách ảo đặt vé, đóng khung) có bật không (công tắc dispatch.nightly.simulate-operations). */
    private boolean simulated;
    private int closedTrips;
    private int closedSlots;
    /** Tổng vé của các chuyến vừa đóng: khách ảo cộng vé quầy (từ P9-4 bước đóng khung không tự thêm vé). */
    private int closedTickets;
    private int cancelledPending;
    private List<String> serviced = new ArrayList<>();
    private int waitingSlots;
    /** Khung chưa đóng vì xe còn chuyến trước đang chạy (lỗi #29) — "khung …: lý do"; tự đóng ở lần chạy sau. */
    private List<String> blockedSlots = new ArrayList<>();

    // ── Bước 2: lịch thường lệ luôn đủ tới D+45 (CM-14, LD-1) ──
    private int timetableCreated;
    private int timetablePending;
    private int maintenancePlanned;

    // ── Bước 4: vòng dự báo (QĐ-24, CM-26…28) ──
    private List<String> loopsCreated = new ArrayList<>();
    private int loopsKept;
    private List<String> loopsWithdrawnByForecast = new ArrayList<>();
    private List<String> loopsWithdrawnByDeadline = new ArrayList<>();
    /** Lý do không tự tạo vòng (thiếu dữ liệu, dữ liệu cũ), hay null. */
    private String loopsSkipped;
    /** Thẻ đáng tạo nhưng không tạo vì Admin đã từ chối vòng dự báo của khung đó. */
    private int loopsRefusedSkipped;

    /** Mỗi bước lỗi một dòng: bước, lý do. Bước lỗi không chặn các bước sau. */
    private List<String> errors = new ArrayList<>();
}
