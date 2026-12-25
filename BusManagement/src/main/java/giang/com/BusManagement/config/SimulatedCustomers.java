package giang.com.BusManagement.config;

import giang.com.BusManagement.config.HistorySimulation.RouteProfile;
import giang.com.BusManagement.domain.BookingSource;
import giang.com.BusManagement.domain.Holiday;
import giang.com.BusManagement.domain.HolidayCalendar;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.repository.BookingRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.TripRepository;
import giang.com.BusManagement.service.BookingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * KHÁCH ẢO ĐẶT VÉ (Phase 9 P9-3; docs/development/booking_decisions.md ĐV-2, ĐV-8…ĐV-13, ĐV-15) — bước ĐẦU TIÊN của
 * job đêm, trước bước đóng khung (ĐV-11). App không có khách thật mỗi ngày, nên khách mô phỏng đặt dần trong những ngày
 * mở bán, qua đúng BookingService của quầy — cùng luật xếp chuyến, cùng khoá, cùng cách ghi từ chối:
 *
 * <ul>
 * <li>Tổng khách D của một KHUNG (tuyến × ngày N × giờ khung) = {@link HistorySimulation#demand} — CÙNG mô hình,
 * CÙNG hạt giống ({@link HistoricalDataBackfill#RANDOM_SEED}) mà bộ sinh lịch sử và bước đóng khung dùng; D của một
 * khung không đổi dù bộ sinh được dựng ở đêm nào (HistorySimulation chạy tới hết năm sau).</li>
 * <li>Khách đặt theo đường {@link #GROUP_PERCENT} 15/25/60 [GIẢ ĐỊNH] trên ba nhóm ngày N-6…N-4, N-3…N-2, N-1…N,
 * chia bằng phép tính, không bốc thăm ({@link #dailyShares}, ĐV-12).</li>
 * <li>Khung trong cửa sổ TẾT ({@link #isTet}) thì đặt sớm hơn (LD-6, docs/development/long_schedule_decisions.md) [GIẢ
 * ĐỊNH]: {@link #TET_EARLY_PERCENT}% khách đặt rải đều từ N-30 tới N-7, phần còn lại theo đường 15/25/60 trên. Tổng D
 * không đổi, chỉ đổi lúc đặt. Các dịp lễ khác vẫn dùng chung đường ngày thường.</li>
 * <li>Mỗi lần chạy, mỗi khung: "tới hôm nay lẽ ra đã có bao nhiêu khách ảo đặt" ({@link #dueBy}) trừ "đã ghi bao
 * nhiêu" (dòng SIMULATED, cả đặt lẫn bị từ chối) — thiếu thì đặt nốt, mỗi khách 1 vé (ĐV-9). Nên chạy lại cùng đêm
 * không đặt trùng, và tắt máy vài ngày thì lần chạy bù đặt dồn mọi ngày bị lỡ (ĐV-10), kể cả lần chạy đầu tiên sau
 * khi có tính năng (ĐV-15). Vé người thật (COUNTER) không nằm trong phép trừ: người thật CỘNG THÊM vào D (ĐV-7).</li>
 * <li>Khung chưa có chuyến đang bán hay đã khởi hành (chỉ có chuyến chờ duyệt): khách CHỜ đêm sau, không bị từ chối
 * (ĐV-13). Khung tới lúc được đóng mà chưa từng có chuyến bán thì không ai đặt — giống hôm nay.</li>
 * <li>Chuyến đã khởi hành mà chưa được đóng vẫn nhận khách ảo đặt bù (ĐV-10): bước này chạy trước bước đóng khung.</li>
 * </ul>
 *
 * Mỗi khung một giao dịch (qua BookingService.bookSimulated), nên bước này không mang @Transactional: một khung lỗi
 * không làm mất các khung đã đặt. Thời điểm đặt = giờ chạy của job (ĐV-8). Chỉ các tuyến của lịch thường lệ và các
 * giờ khung {@link HistorySimulation#DEPARTURE_HOURS} — như bước đóng khung. Bật / tắt cùng bước đóng khung bằng
 * {@code dispatch.nightly.simulate-operations}. Số khách là MÔ PHỎNG và phải được nói rõ như vậy khi bảo vệ.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SimulatedCustomers {

    /** Phần trăm khách của ba nhóm ngày (ĐV-12) [GIẢ ĐỊNH]: đặt sớm, đặt vừa, đặt muộn. Tổng 100. */
    static final int[] GROUP_PERCENT = { 15, 25, 60 };

    /** Số ngày của từng nhóm, theo cùng thứ tự: N-6…N-4, N-3…N-2, N-1…N. */
    static final int[] GROUP_DAYS = { 3, 2, 2 };

    /** Ngày đặt sớm nhất của khung ngày thường là N-6 (ĐV-11, ĐV-12). */
    static final int FIRST_BOOKING_DAY_BEFORE = 6;

    /**
     * Vé Tết (LD-6) [GIẢ ĐỊNH]: phần trăm khách đặt TRƯỚC tuần cuối. Cơ sở: khoảng 60% vé Tết tại TP.HCM đã bán khi
     * còn chừng 11 ngày tới Tết 2026 (VTV, 06/02/2026) — một con số của báo, không phải một đường đặt vé đã đo.
     */
    static final int TET_EARLY_PERCENT = 60;

    /** Vé Tết: ngày đặt sớm nhất là N-30; phần đặt sớm rải đều từ đó tới hết N-7 (24 ngày). */
    static final int TET_FIRST_BOOKING_DAY_BEFORE = 30;

    /** Chuyến của khung mà bước này nhìn: đang bán, đã khởi hành (nhận khách), chờ duyệt (khách chờ). */
    private static final List<TripStatus> SLOT_STATUSES = List.of(TripStatus.ACTIVE, TripStatus.DEPARTED,
            TripStatus.PENDING_APPROVAL);
    private static final Set<TripStatus> TAKES_CUSTOMERS = EnumSet.of(TripStatus.ACTIVE, TripStatus.DEPARTED);

    private final TripRepository tripRepository;
    private final RouteRepository routeRepository;
    private final BookingRepository bookingRepository;
    private final BookingService bookingService;

    /** Các tuyến của lịch thường lệ — cùng khoá cấu hình với bộ sinh và bước đóng khung (CM-4). */
    @Value(giang.com.BusManagement.domain.RegularTimetable.ROUTE_IDS_PROPERTY)
    private List<Long> routeIds;

    /**
     * @param slots        số khung có khách ảo đặt trong lần chạy này
     * @param booked       số khách có chỗ (mỗi khách 1 vé)
     * @param refused      số khách bị từ chối (cả khung hết chỗ)
     * @param waitingSlots số khung có khách tới hạn nhưng chưa có chuyến đang bán — khách chờ đêm sau
     * @param skipped      lý do không làm gì, hay null
     */
    public record Result(int slots, int booked, int refused, int waitingSlots, String skipped) {
        static Result skipped(String reason) {
            return new Result(0, 0, 0, 0, reason);
        }
    }

    /** Một khung: tuyến + đầu khung (ngày + giờ tròn). */
    private record SlotRef(long routeId, LocalDateTime start) {
    }

    public Result bookDueCustomers(LocalDateTime now) {
        return bookDueCustomers(now, routeIds);
    }

    /** Như trên, cho một danh sách tuyến cho trước (test truyền tuyến của chính nó). */
    Result bookDueCustomers(LocalDateTime now, List<Long> routeIdsToRun) {
        LocalDate today = now.toLocalDate();
        if (!HolidayCalendar.covers(today)) {
            return Result.skipped("ngày " + today + " nằm ngoài lịch ngày lễ của mô phỏng");
        }
        List<Route> routes = routeRepository.findAllWithStations().stream()
                .filter(route -> routeIdsToRun != null && routeIdsToRun.contains(route.getId()))
                .toList();
        if (routes.isEmpty()) {
            return Result.skipped("không có tuyến nào của lịch thường lệ");
        }

        // Khung → có chuyến nhận khách chưa. Khung N > hôm nay + 30 chưa có ai tới hạn, nên không cần xét.
        LocalDateTime until = today.plusDays(TET_FIRST_BOOKING_DAY_BEFORE + 1).atStartOfDay();
        Map<SlotRef, Boolean> slots = new TreeMap<>(Comparator.comparing(SlotRef::start)
                .thenComparing(SlotRef::routeId));
        for (Route route : routes) {
            for (Trip trip : tripRepository.findPlanTrips(List.of(route.getId()), SLOT_STATUSES,
                    HistorySimulation.EPOCH.atStartOfDay(), until)) {
                if (HistorySimulation.DEPARTURE_HOURS.contains(trip.getDepartureTime().getHour())) {
                    slots.merge(new SlotRef(route.getId(), trip.getDepartureTime().truncatedTo(ChronoUnit.HOURS)),
                            TAKES_CUSTOMERS.contains(trip.getStatus()), Boolean::logicalOr);
                }
            }
        }
        if (slots.isEmpty()) {
            return new Result(0, 0, 0, 0, null);
        }

        Map<SlotRef, Integer> alreadyBooked = new HashMap<>();
        for (Object[] row : bookingRepository.sumQuantityBySlot(BookingSource.SIMULATED,
                routes.stream().map(Route::getId).toList(), slots.keySet().iterator().next().start(), until)) {
            alreadyBooked.put(new SlotRef(((Number) row[0]).longValue(), (LocalDateTime) row[1]),
                    ((Number) row[2]).intValue());
        }

        Map<Long, RouteProfile> profiles = HistoricalDataBackfill.profilesOf(routes);
        HistorySimulation simulation = new HistorySimulation(HistoricalDataBackfill.RANDOM_SEED,
                List.copyOf(profiles.values()), today);
        int slotsBooked = 0;
        int booked = 0;
        int refused = 0;
        int waiting = 0;
        for (Map.Entry<SlotRef, Boolean> entry : slots.entrySet()) {
            SlotRef slot = entry.getKey();
            if (!HolidayCalendar.covers(slot.start().toLocalDate())) {
                continue; // khung sau cuối lịch ngày lễ: bộ sinh không có nhu cầu của ngày đó
            }
            int demand = simulation.demand(profiles.get(slot.routeId()), slot.start().toLocalDate(),
                    HistorySimulation.DEPARTURE_HOURS.indexOf(slot.start().getHour()));
            int missing = dueBy(demand, slot.start().toLocalDate(), today) - alreadyBooked.getOrDefault(slot, 0);
            if (missing <= 0) {
                continue;
            }
            if (!entry.getValue()) {
                waiting++;
                continue;
            }
            BookingService.SimulatedOutcome outcome = bookingService.bookSimulated(slot.routeId(), slot.start(),
                    missing, now);
            if (!outcome.onSale()) {
                waiting++; // chuyến vừa đổi trạng thái giữa lúc đọc và lúc khoá: để đêm sau
                continue;
            }
            slotsBooked++;
            booked += outcome.booked();
            refused += outcome.refused();
        }
        log.info("🌙 [Job đêm] Khách ảo: {} khách có chỗ, {} bị từ chối, ở {} khung; {} khung chờ chuyến mở bán",
                booked, refused, slotsBooked, waiting);
        return new Result(slotsBooked, booked, refused, waiting, null);
    }

    /**
     * Số khách ảo của khung ngày {@code departureDay} lẽ ra đã đặt tới hết ngày {@code today} (cộng dồn theo
     * {@link #dailyShares}): 0 trước N-6, đủ {@code demand} từ ngày N trở đi. Khung Tết (LD-6): cộng thêm phần đặt
     * sớm từ N-30, và đường 15/25/60 chỉ chia phần khách còn lại — ví dụ 100 khách: 60 người đặt từ N-30 tới N-7
     * (tới N-12 đã có 48), rồi 40 người chia 6 / 10 / 24 cho tuần cuối.
     */
    static int dueBy(int demand, LocalDate departureDay, LocalDate today) {
        int early = isTet(departureDay) ? (demand * TET_EARLY_PERCENT + 50) / 100 : 0;
        int[] shares = dailyShares(demand - early);
        int due = earlyDueBy(early, departureDay, today);
        for (int i = 0; i < shares.length; i++) {
            LocalDate bookingDay = departureDay.minusDays(FIRST_BOOKING_DAY_BEFORE - i);
            if (!bookingDay.isAfter(today)) {
                due += shares[i];
            }
        }
        return due;
    }

    /**
     * Chia {@code demand} khách cho 7 ngày đặt N-6…N (phần tử 0 là N-6), bằng phép tính (ĐV-12):
     * <ol>
     * <li>mỗi nhóm nhận phần nguyên của {@code demand × phần trăm}; số khách còn lẻ trao cho nhóm có phần dư lớn hơn,
     * bằng nhau thì nhóm sớm hơn — tổng luôn đúng bằng {@code demand};</li>
     * <li>mỗi nhóm chia đều cho các ngày của nhóm, phần dư cho ngày sớm hơn.</li>
     * </ol>
     * Ví dụ 50 khách: 7,5 / 12,5 / 30 → 8 / 12 / 30 → 3, 3, 2, 6, 6, 15, 15.
     */
    static int[] dailyShares(int demand) {
        int groups = GROUP_PERCENT.length;
        int[] groupTotal = new int[groups];
        int[] remainder = new int[groups];
        int given = 0;
        for (int g = 0; g < groups; g++) {
            groupTotal[g] = demand * GROUP_PERCENT[g] / 100;
            remainder[g] = demand * GROUP_PERCENT[g] % 100;
            given += groupTotal[g];
        }
        for (int left = demand - given; left > 0; left--) {
            int best = 0;
            for (int g = 1; g < groups; g++) {
                if (remainder[g] > remainder[best]) {
                    best = g;
                }
            }
            groupTotal[best]++;
            remainder[best] = -1;
        }
        int[] shares = new int[FIRST_BOOKING_DAY_BEFORE + 1];
        int day = 0;
        for (int g = 0; g < groups; g++) {
            int days = GROUP_DAYS[g];
            for (int k = 0; k < days; k++) {
                shares[day + k] = groupTotal[g] / days + (k < groupTotal[g] % days ? 1 : 0);
            }
            day += days;
        }
        return shares;
    }

    /** Khung có nằm trong cửa sổ Tết Nguyên đán không — cùng cửa sổ mà bộ sinh và mô hình dự báo dùng. */
    static boolean isTet(LocalDate departureDay) {
        return HolidayCalendar.covers(departureDay) && HolidayCalendar.holidaysOn(departureDay).stream()
                .anyMatch(day -> day.holiday() == Holiday.LUNAR_NEW_YEAR);
    }

    /**
     * Phần đặt sớm của khung Tết đã tới hạn vào {@code today}: {@code early} khách chia đều cho 24 ngày N-30…N-7, phần
     * dư cho ngày sớm hơn (cùng cách với dailyShares).
     */
    private static int earlyDueBy(int early, LocalDate departureDay, LocalDate today) {
        int days = TET_FIRST_BOOKING_DAY_BEFORE - FIRST_BOOKING_DAY_BEFORE;
        long passed = ChronoUnit.DAYS.between(departureDay.minusDays(TET_FIRST_BOOKING_DAY_BEFORE), today) + 1;
        int bookingDays = (int) Math.max(0, Math.min(days, passed));
        return early / days * bookingDays + Math.min(early % days, bookingDays);
    }
}
