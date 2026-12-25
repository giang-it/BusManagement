package giang.com.BusManagement.domain;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Luật giờ DUY NHẤT của hai thao tác vận hành (lỗi #51 trong docs/todo/current_bugs_found.md): một chuyến chỉ Xuất phát
 * được từ 30 phút trước giờ đi, và chỉ Hoàn thành được từ 30 phút trước giờ đến dự kiến. Trước luật này, Bảng điều hành
 * cho bấm Xuất phát rồi Hoàn thành ngay một chuyến của ngày mốt: quãng đường vào odometer khi xe chưa lăn bánh, và dự
 * báo học một chuyến chưa bán xong vé.
 *
 * <p>Chỉ có cận dưới, không có cận trên: chuyến trễ giờ vẫn Xuất phát, Hoàn thành muộn được. Với hai chuyến liền nhau của
 * một xe, luật này không khoá lẫn nhau với luật "xe chưa về" (#29): xe nghỉ ít nhất 1 giờ giữa hai chuyến, nên chuyến
 * trước hoàn thành được trước khi chuyến sau tới giờ bấm. Ví dụ tới nơi 14:00, đi tiếp 15:00: Hoàn thành từ 13:30, Xuất
 * phát từ 14:30.
 *
 * <p>Mọi hàm nhận {@code now}: job đêm đóng chuyến theo đồng hồ của lần chạy, không theo giờ máy. Hàm thuần, không đọc DB
 * — cùng tinh thần {@link RestDayRule}.
 */
public final class TripTimingRule {

    /** Được bấm sớm tối đa bao nhiêu phút, cho cả Xuất phát lẫn Hoàn thành. */
    public static final int EARLY_MINUTES = 30;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM");

    private TripTimingRule() {
    }

    /** Từ lúc nào chuyến này Xuất phát được. */
    public static LocalDateTime departFrom(LocalDateTime departure) {
        return departure.minusMinutes(EARLY_MINUTES);
    }

    /** Từ lúc nào chuyến này Hoàn thành được. */
    public static LocalDateTime completeFrom(Trip trip) {
        return expectedArrival(trip).minusMinutes(EARLY_MINUTES);
    }

    /** Giờ đến dự kiến; chuyến không ghi giờ đến thì giờ đi cộng thời lượng của tuyến. */
    public static LocalDateTime expectedArrival(Trip trip) {
        if (trip.getArrivalTimeExpected() != null) {
            return trip.getArrivalTimeExpected();
        }
        Integer minutes = trip.getRoute() != null ? trip.getRoute().getEstimatedDuration() : null;
        return trip.getDepartureTime().plusMinutes(minutes != null ? minutes : 0);
    }

    /** Câu từ chối Xuất phát vì còn quá sớm, hoặc null. */
    public static String departRefusal(LocalDateTime departure, LocalDateTime now) {
        if (departure == null || !now.isBefore(departFrom(departure))) {
            return null;
        }
        return String.format("Chưa tới giờ: chuyến đi lúc %s, bấm Xuất phát được từ %s (sớm nhất %d phút trước giờ đi).",
                departure.format(TIME), departFrom(departure).format(TIME), EARLY_MINUTES);
    }

    /** Câu từ chối Hoàn thành vì xe chưa thể tới nơi, hoặc null. */
    public static String completeRefusal(Trip trip, LocalDateTime now) {
        if (trip.getDepartureTime() == null || !now.isBefore(completeFrom(trip))) {
            return null;
        }
        return String.format("Xe chưa thể tới nơi: chuyến #%d dự kiến đến lúc %s, bấm Hoàn thành được từ %s (sớm nhất %d "
                + "phút trước giờ đến).", trip.getId(), expectedArrival(trip).format(TIME),
                completeFrom(trip).format(TIME), EARLY_MINUTES);
    }
}
