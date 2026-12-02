package giang.com.BusManagement.dto;

import giang.com.BusManagement.domain.Trip;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Một khung (tuyến + ngày + giờ tròn) trên màn "Bán vé tại quầy" (Phase 9 P9-2, ĐV-6). Mọi con số được
 * BookingService tính sẵn; template chỉ hiển thị, không tự chép luật.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CounterSlotDto {

    /** Đầu khung: ngày + giờ tròn — giá trị form gửi lại khi bấm Bán. */
    private LocalDateTime slotStart;

    /** Các chuyến chưa hủy của khung, theo đúng thứ tự máy thử khi xếp (BookingService.PLACEMENT_ORDER). */
    private List<Trip> trips;

    /** Tổng vé và tổng ghế của các chuyến đang bán (ACTIVE) — cùng tỉ lệ mà job 10 giây xét cho khung. */
    private int soldActive;
    private int seatsActive;

    /** Quầy bán được lúc này: khung có ít nhất một chuyến đang bán chưa tới giờ chạy. */
    private boolean onSale;

    /** Nhóm lớn nhất còn xếp được ngay: số chỗ trống nhiều nhất trên một chuyến đang bán. 0 = hết chỗ. */
    private int largestRoom;

    /** Số vé tối đa một lượt: ghế của chuyến lớn nhất đang bán; quá số này là lỗi nhập (ĐV-14). */
    private int maxGroup;

    /** Vì sao chưa bán được; null khi bán được. */
    private String note;
}
