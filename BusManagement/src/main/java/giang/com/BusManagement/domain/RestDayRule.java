package giang.com.BusManagement.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Luật ngày nghỉ DUY NHẤT của hệ thống (LD-13 trong docs/development/long_schedule_decisions.md): mỗi tài xế, phụ xe nghỉ
 * ít nhất 2 ngày trong một tháng dương lịch — đề cương gốc, mục I.2.b ("không cho phép gán tài xế … chưa nghỉ đủ 2
 * ngày/tháng") và I.3.b (Dashboard liệt kê người đã đủ / chưa đủ). Bộ chọn của máy, ô chọn tay, cổng lưu và Dashboard
 * cùng gọi lớp này, để không nơi nào đếm "ngày nghỉ" theo cách khác.
 *
 * <p><b>Ngày nghỉ</b> là ngày dương lịch mà người đó không có chuyến nào chạm vào, ở bất kỳ vai nào (lái chính, lái phụ,
 * phụ xe). Hai điểm dễ đếm sai:
 * <ul>
 * <li>chuyến tới nơi đúng 00:00 không chạm ngày hôm sau; tới nơi 00:30 thì có;</li>
 * <li>giữ xe ở bến xa chờ lượt về (vòng giữ xe, CT9) thì những ngày chờ KHÔNG phải ngày nghỉ: kíp ở lại cùng xe
 * (QĐ-26) và được trả tiền chờ.</li>
 * </ul>
 *
 * <p>Ngày chưa xếp lịch được đếm là ngày nghỉ: lịch đầy dần tới 45 ngày, và luật chỉ hỏi "nhận thêm chuyến này thì
 * tháng đó còn đủ 2 ngày không". Hàm thuần, không đọc DB — cùng tinh thần {@link LocationRule}.
 */
public final class RestDayRule {

    /** Số ngày nghỉ ít nhất trong một tháng dương lịch, cho mỗi người. */
    public static final int MIN_REST_DAYS_PER_MONTH = 2;

    private RestDayRule() {
    }

    /** Một ca làm: chuyến nào (null = chuyến chưa lưu), thuộc vòng nào (null = không thuộc vòng), từ lúc nào tới lúc nào. */
    public record Shift(Long tripId, Long loopId, LocalDateTime departure, LocalDateTime arrival) {

        /** Ca của một chuyến; chuyến chưa có giờ đến thì tính tới giờ đi + 5 giờ, như luật giờ lái của TripService. */
        public static Shift of(Trip trip) {
            return of(trip.getId(), trip.getForecastLoopId(), trip.getDepartureTime(), trip.getArrivalTimeExpected());
        }

        public static Shift of(Long tripId, Long loopId, LocalDateTime departure, LocalDateTime arrival) {
            return new Shift(tripId, loopId, departure, arrival != null ? arrival : departure.plusHours(5));
        }
    }

    /** Những ngày có làm, theo các ca đã cho của MỘT người; các lượt cùng một vòng tính liền từ lượt đầu tới lượt cuối. */
    public static Set<LocalDate> workedDays(Collection<Shift> shifts) {
        Set<LocalDate> days = new HashSet<>();
        Map<Long, Shift> loops = new HashMap<>();
        for (Shift shift : shifts) {
            if (shift.loopId() == null) {
                addDays(days, shift);
            } else {
                loops.merge(shift.loopId(), shift, (a, b) -> new Shift(null, a.loopId(),
                        a.departure().isBefore(b.departure()) ? a.departure() : b.departure(),
                        a.arrival().isAfter(b.arrival()) ? a.arrival() : b.arrival()));
            }
        }
        loops.values().forEach(loop -> addDays(days, loop));
        return days;
    }

    private static void addDays(Set<LocalDate> days, Shift shift) {
        LocalDate first = shift.departure().toLocalDate();
        LocalDate last = shift.arrival().minusNanos(1).toLocalDate(); // tới nơi 00:00 thì hôm sau vẫn trọn ngày nghỉ
        for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
            days.add(day);
        }
        days.add(first);
    }

    /** Số ngày nghỉ trong tháng, theo những ngày có làm. */
    public static int restDays(Set<LocalDate> workedDays, YearMonth month) {
        return month.lengthOfMonth() - workedIn(workedDays, month);
    }

    /** Số ngày có làm trong tháng. */
    public static int workedIn(Set<LocalDate> workedDays, YearMonth month) {
        return (int) workedDays.stream().filter(day -> YearMonth.from(day).equals(month)).count();
    }

    /**
     * Nhận thêm ca {@code added} thì tháng nào không còn đủ ngày nghỉ? null = không tháng nào. Chỉ xét tháng mà ca này
     * lấy đi ít nhất một ngày nghỉ: thêm chuyến vào một ngày đã có việc thì không ai mất ngày nghỉ, nên không từ chối —
     * kể cả khi tháng đó vốn đã thiếu.
     */
    public static YearMonth monthLeftShort(Collection<Shift> current, Shift added) {
        Set<LocalDate> before = workedDays(current);
        Collection<Shift> all = new java.util.ArrayList<>(current);
        all.add(added);
        Set<LocalDate> after = workedDays(all);
        return after.stream().filter(day -> !before.contains(day)).map(YearMonth::from).distinct().sorted()
                .filter(month -> restDays(after, month) < MIN_REST_DAYS_PER_MONTH)
                .findFirst().orElse(null);
    }
}
