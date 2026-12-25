package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Driver;
import giang.com.BusManagement.domain.RestDayRule;
import giang.com.BusManagement.domain.Station;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.dto.RestDayShareDto;
import giang.com.BusManagement.dto.RestDayViewDto;
import giang.com.BusManagement.repository.DriverRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * NGÀY NGHỈ CỦA KÍP — LD-13 trong docs/development/long_schedule_decisions.md.
 * <ul>
 * <li>{@link #overview}: ai đã đủ, ai chưa đủ 2 ngày nghỉ trong tháng (đề cương I.3.b) — Dashboard và màn Lịch thường lệ;</li>
 * <li>{@link #shareRestDays}: nút "Chia lại ngày nghỉ". Cổng lưu chỉ chặn lần gán MỚI, nên lịch đã xếp trước khi có luật
 * vẫn để cả nhóm làm liền cả tháng (lịch thật ngày 25/12: tháng 1/2027 có 24 người không nghỉ ngày nào).</li>
 * </ul>
 * Đếm ngày nghỉ thế nào là việc của {@link RestDayRule}; ai nhận được chuyến nào là việc của {@link TripService}.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RestDayService {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");

    private final DriverRepository driverRepository;
    private final TripService tripService;

    /** Số ngày nghỉ của mỗi người đang hoạt động, trong mọi tháng từ ngày {@code from} tới {@code to}; ít nhất trước. */
    @Transactional(readOnly = true)
    public RestDayViewDto overview(LocalDate from, LocalDate to) {
        List<YearMonth> months = months(from, to);
        Map<Long, Set<LocalDate>> worked = tripService.workedDaysByPerson(months.get(0), months.size());
        List<RestDayViewDto.Row> rows = activePeople().stream()
                .map(person -> new RestDayViewDto.Row(person.getUserId(), nameOf(person), months.stream()
                        .map(month -> RestDayRule.restDays(worked.getOrDefault(person.getUserId(), Set.of()), month))
                        .toList()))
                .sorted(Comparator.comparingInt((RestDayViewDto.Row row) -> row.getRestDays().stream()
                        .mapToInt(Integer::intValue).min().orElse(0)).thenComparing(RestDayViewDto.Row::getFullName))
                .toList();
        return new RestDayViewDto(RestDayRule.MIN_REST_DAYS_PER_MONTH, months, rows);
    }

    // =========================================================================
    // CHIA LẠI NGÀY NGHỈ
    // =========================================================================
    //
    // Người thiếu ngày nghỉ nhường việc theo LƯỢT ĐI–VỀ: các chuyến liền nhau từ lúc rời bến nhà tới lúc về lại bến nhà. Cả
    // hai người đều bắt đầu và kết thúc ở bến nhà nên chuỗi vị trí của họ không đứt. Đổi từng chuyến lẻ thì không được: ai có
    // một vòng tăng cường cuối tháng đều mang "chuyến kế tiếp đi từ bến nhà", nên luật vị trí (QĐ-23) loại họ khỏi mọi chuyến
    // lẻ rời bến nhà — cùng hiện tượng với CM-24.
    //
    // Chỉ đụng chuyến thường lệ đang bán, khởi hành sau 72 giờ nữa: kíp của ba ngày tới giữ nguyên để không ai bị đổi lịch
    // sát giờ. Xe, giờ, giá, vé không đổi, nên khách không bị ảnh hưởng. Admin bấm thì mới chạy (QĐ-23: người quyết).

    /** Một lượt đi–về của một người; movable = đủ điều kiện nhường (xem trên). */
    private record Outing(List<Trip> trips, Set<LocalDate> days, boolean movable) {
    }

    /** Nghỉ liền các ngày windowDays bằng cách nhường những lượt này; cost = số ngày công người thay phải nhận. */
    private record Option(List<LocalDate> windowDays, List<Outing> outings, int cost) {
    }

    /**
     * Tìm thêm ngày nghỉ cho mọi người đang thiếu, trong các tháng từ hôm nay tới {@code lastDay}. Ai không có người thay thì
     * giữ nguyên và được nêu tên. Gọi trong giao dịch của RegularTimetableService, dưới khoá xếp lịch.
     */
    @Transactional
    public RestDayShareDto shareRestDays(LocalDateTime now, LocalDate lastDay) {
        LocalDateTime from = now.plusHours(TripService.MIN_HOURS_BEFORE_DEPARTURE);
        AvailabilityContext ctx = tripService.buildAvailabilityContext(now.toLocalDate().atStartOfDay(),
                lastDay.plusDays(2).atStartOfDay());
        int shortBefore = 0;
        List<String> stillShort = new ArrayList<>();
        Set<Trip> changed = new HashSet<>();
        for (YearMonth month : months(now.toLocalDate(), lastDay)) {
            for (Driver person : activePeople()) {
                int missing = missingDays(person, month, ctx);
                if (missing <= 0) {
                    continue;
                }
                shortBefore++;
                // Nghỉ liền các ngày còn thiếu trước (ít lượt phải nhường hơn), không được thì từng ngày một.
                if (!freeDays(person, month, missing, from, ctx, changed)) {
                    for (int day = 0; day < missing && freeDays(person, month, 1, from, ctx, changed); day++) {
                        log.debug("{} được thêm một ngày nghỉ trong tháng {}", nameOf(person), month);
                    }
                }
                if (missingDays(person, month, ctx) > 0) {
                    stillShort.add(nameOf(person) + " (" + month.format(MONTH) + ")");
                }
            }
        }
        // Bộ chọn chặt hơn cổng, nên không chuyến nào bị từ chối ở đây; nếu có thì thà không đổi gì.
        for (Trip trip : changed) {
            ValidationResult gate = tripService.validateStaffForTripDryRun(trip, trip.getId());
            if (!gate.isValid()) {
                throw new IllegalStateException("Chuyến #" + trip.getId() + ": " + gate.getFailureReason()
                        + " Không chuyến nào bị đổi.");
            }
        }
        log.info("👥 [Ngày nghỉ] {} lượt người thiếu ngày nghỉ → {}; đổi người ở {} chuyến", shortBefore, stillShort.size(),
                changed.size());
        return new RestDayShareDto(shortBefore, stillShort, changed.size());
    }

    private static int missingDays(Driver person, YearMonth month, AvailabilityContext ctx) {
        return RestDayRule.MIN_REST_DAYS_PER_MONTH
                - RestDayRule.restDays(RestDayRule.workedDays(ctx.shiftsOfPerson(person.getUserId())), month);
    }

    /** Cho người này nghỉ {@code count} ngày liền trong tháng: thử cách ít ngày công nhất trước. false = không cách nào được. */
    private boolean freeDays(Driver person, YearMonth month, int count, LocalDateTime from, AvailabilityContext ctx,
            Set<Trip> changed) {
        List<Outing> outings = outingsOf(person, from, ctx);
        List<Option> options = new ArrayList<>();
        for (int first = 1; first + count - 1 <= month.lengthOfMonth(); first++) {
            LocalDate start = month.atDay(first);
            List<LocalDate> window = start.datesUntil(start.plusDays(count)).toList();
            List<Outing> touched = outings.stream().filter(o -> window.stream().anyMatch(o.days()::contains)).toList();
            // Mỗi ngày của cửa sổ đang có việc, và mọi việc đó đều nhường được — không thì chẳng thêm được ngày nghỉ nào.
            if (touched.stream().allMatch(Outing::movable)
                    && window.stream().allMatch(day -> touched.stream().anyMatch(o -> o.days().contains(day)))) {
                options.add(new Option(window, touched, touched.stream().mapToInt(o -> o.days().size()).sum()));
            }
        }
        options.sort(Comparator.comparingInt(Option::cost).thenComparing(option -> option.windowDays().get(0)));
        return options.stream().anyMatch(option -> handOver(person, option.outings(), ctx, changed));
    }

    /** Nhường từng lượt cho người thay được; một lượt không ai thay thì trả lại hết, như chưa làm gì. */
    private boolean handOver(Driver person, List<Outing> outings, AvailabilityContext ctx, Set<Trip> changed) {
        Map<Outing, Driver> standIns = new LinkedHashMap<>();
        for (Outing outing : outings) {
            Driver standIn = tripService.standInFor(person, outing.trips(), ctx);
            if (standIn == null) {
                standIns.forEach((done, other) -> done.trips().forEach(trip -> swap(trip, other, person, ctx)));
                return false;
            }
            outing.trips().forEach(trip -> swap(trip, person, standIn, ctx));
            standIns.put(outing, standIn);
        }
        outings.forEach(outing -> changed.addAll(outing.trips()));
        return true;
    }

    /** Thay người này bằng người kia, giữ nguyên vai. */
    private static void swap(Trip trip, Driver from, Driver to, AvailabilityContext ctx) {
        if (from.equals(trip.getDriver())) {
            trip.setDriver(to);
        } else if (from.equals(trip.getAssistant())) {
            trip.setAssistant(to);
        } else {
            trip.getCoDrivers().replaceAll(person -> person.equals(from) ? to : person);
        }
        ctx.handOver(trip, from.getUserId(), to.getUserId());
    }

    /** Chia các chuyến của một người thành lượt đi–về; đoạn đầu và cuối lịch chưa khép ở bến nhà thì không nhường được. */
    private static List<Outing> outingsOf(Driver person, LocalDateTime from, AvailabilityContext ctx) {
        Station home = person.getHomeStation();
        List<Outing> outings = new ArrayList<>();
        List<Trip> open = new ArrayList<>();
        for (Trip trip : ctx.tripsOfPerson(person.getUserId()).stream()
                .sorted(Comparator.comparing(Trip::getDepartureTime)).toList()) {
            open.add(trip);
            Station end = trip.getRoute().getDestinationStation();
            if (home != null && end != null && home.getId().equals(end.getId())) {
                outings.add(outing(open, home, from));
                open = new ArrayList<>();
            }
        }
        if (!open.isEmpty()) {
            outings.add(new Outing(open, daysOf(open), false));
        }
        return outings;
    }

    private static Outing outing(List<Trip> trips, Station home, LocalDateTime from) {
        Station start = trips.get(0).getRoute().getDepartureStation();
        boolean movable = start != null && home.getId().equals(start.getId())
                && trips.stream().allMatch(trip -> trip.getStatus() == TripStatus.ACTIVE && !trip.isExtraTrip()
                        && !trip.getDepartureTime().isBefore(from));
        return new Outing(trips, daysOf(trips), movable);
    }

    private static Set<LocalDate> daysOf(List<Trip> trips) {
        return RestDayRule.workedDays(trips.stream().map(RestDayRule.Shift::of).toList());
    }

    // =========================================================================
    // TIỆN ÍCH
    // =========================================================================

    private List<Driver> activePeople() {
        return driverRepository.findAllWithUser().stream()
                .filter(person -> Boolean.TRUE.equals(person.getIsActive())).toList();
    }

    private static List<YearMonth> months(LocalDate from, LocalDate to) {
        return Stream.iterate(YearMonth.from(from), month -> !month.isAfter(YearMonth.from(to)), month -> month.plusMonths(1))
                .collect(Collectors.toList());
    }

    private static String nameOf(Driver person) {
        return person.getUser() != null && Objects.nonNull(person.getUser().getFullName()) ? person.getUser().getFullName()
                : "Tài xế #" + person.getUserId();
    }
}
