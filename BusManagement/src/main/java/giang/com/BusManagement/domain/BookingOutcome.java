package giang.com.BusManagement.domain;

/**
 * Kết quả của một lượt đặt vé (Phase 9, ĐV-1).
 */
public enum BookingOutcome {
    /** Có chỗ: cả nhóm được xếp vào một chuyến, số vé của chuyến đó tăng theo. */
    BOOKED,

    /**
     * Cả khung không còn chuyến nào đủ chỗ cho cả nhóm. Dòng đặt vé không trỏ vào chuyến nào; dự báo đọc
     * số này để biết nhu cầu "ít nhất = vé + số bị từ chối" (ĐV-4).
     */
    REFUSED
}
