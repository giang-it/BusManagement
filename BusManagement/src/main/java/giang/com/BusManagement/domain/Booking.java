package giang.com.BusManagement.domain;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.time.LocalDateTime;

/**
 * Một lượt đặt vé vào một KHUNG (tuyến + ngày + giờ tròn) — Phase 9, docs/development/booking_decisions.md.
 *
 * Đặt vé ở đây không phải cửa hàng (không thanh toán, không chọn số ghế, không huỷ vé — ĐV-14): nó chỉ ghi lại
 * ai muốn đi khung nào, lúc nào, và có chỗ hay không. Dòng BOOKED trỏ vào chuyến đã nhận cả nhóm; dòng REFUSED
 * không trỏ vào chuyến nào, nên khung được giữ riêng ở route + slotStart — cùng cách gom (tuyến, ngày, giờ) của
 * dự báo, job 10 giây và bước đóng khung.
 *
 * Là entity độc lập trỏ về Trip/Route, không thêm collection vào Trip (cùng lý do với Incident). Chỉ
 * BookingService ghi bảng này; Trip.ticketsSold vẫn là bộ đếm (ĐV-3), tăng cùng giao dịch với dòng BOOKED.
 * Lịch sử sinh trước Phase 9 không có dòng nào ở đây.
 */
@Entity
@Table(name = "bookings", indexes = @Index(name = "idx_bookings_route_slot", columnList = "route_id, slot_start"))
@Data
@EqualsAndHashCode(onlyExplicitlyIncluded = true) // equals/hashCode CHỈ theo id — xem quy ước ở User.driver
public class Booking {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    // Hai association bên dưới đều LAZY và @ToString.Exclude — xem quy ước ở User.driver.

    /** Tuyến của khung — bắt buộc, kể cả khi bị từ chối (không có chuyến). */
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private Route route;

    /** Đầu khung: ngày + giờ tròn của các chuyến trong khung (18:00 cho cả chuyến 18:00 lẫn 18:30). */
    @Column(name = "slot_start", nullable = false)
    private LocalDateTime slotStart;

    /** Chuyến đã nhận cả nhóm; null khi bị từ chối. */
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_id")
    private Trip trip;

    /** Số vé của lượt đặt — khách ảo luôn 1 (ĐV-9), người thật là cả nhóm (không bị tách, ĐV-1). */
    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false)
    private BookingOutcome outcome;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false)
    private BookingSource source;

    /**
     * Thời điểm đặt. Gán tường minh, không @CreationTimestamp: khách ảo mang giờ chạy của job đêm (ĐV-8, và giờ
     * chạy bù thật khi chạy bù — ĐV-10), người thật mang giờ bấm Bán.
     */
    @Column(name = "booked_at", nullable = false)
    private LocalDateTime bookedAt;

    /** Tên khách ở quầy — không bắt buộc (ĐV-14); khách ảo để trống. */
    @Column(name = "customer_name", length = 100)
    private String customerName;

    /** Số điện thoại khách ở quầy — không bắt buộc (ĐV-14); khách ảo để trống. */
    @Column(name = "customer_phone", length = 20)
    private String customerPhone;
}
