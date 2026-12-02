package giang.com.BusManagement.domain;

/**
 * Ai tạo lượt đặt vé (Phase 9, ĐV-2). Hai nguồn đi qua cùng một BookingService, cùng luật xếp chuyến và cùng khoá.
 */
public enum BookingSource {
    /** Khách ảo do job đêm cho đặt, mỗi khách 1 vé (ĐV-9). Tổng khách lấy từ bộ sinh lịch sử. */
    SIMULATED,

    /** Người thật, bán ở form "Bán vé tại quầy" (ĐV-6). */
    COUNTER
}
