package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.BookingOutcome;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.dto.SlotOutcomeViewDto;
import giang.com.BusManagement.dto.SlotOutcomeViewDto.RowDto;
import giang.com.BusManagement.dto.SlotOutcomeViewDto.TotalsDto;
import giang.com.BusManagement.repository.BookingRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.TripRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * KHUNG ĐÃ CHẠY (Phase 9 P9-5, docs/development/booking_decisions.md ĐV-5) — bảng đo sau khi khung chạy xong: mỗi
 * khung trong 7 hay 30 ngày gần nhất có bao nhiêu ghế, bao nhiêu vé, bao nhiêu người bị từ chối, bao nhiêu ghế trống.
 * Trả lời câu "dự báo và điều chuyến phục vụ được bao nhiêu phần nhu cầu" cho chương đánh giá.
 *
 * <ul>
 * <li>Khung = các chuyến COMPLETED cùng tuyến, ngày, giờ khởi hành — đúng cách dự báo gom
 * ({@link ForecastService#aggregateSlots}): chuyến tăng cường 18:30 nằm trong khung 18:00. Khung có chuyến bị hủy
 * hay chưa chạy xong thì chỉ các chuyến đã COMPLETED được đếm.</li>
 * <li>Số bị từ chối lấy từ dòng đặt vé REFUSED (khách ảo lẫn quầy). Khung không có dòng đặt vé nào — lịch sử mô
 * phỏng, các khung chạy trước Phase 9, tuyến ngoài lịch thường lệ — thì KHÔNG BIẾT số bị từ chối (để null, màn hình
 * hiện "—"), và không vào tỉ lệ "phục vụ được": tính chúng là 0 sẽ thổi phồng tỉ lệ đó. Khung chạy từ Phase 9 mà
 * cả ngày không có khách nào đặt cũng hiện "—" — hiếm, và khi đó không có gì để phục vụ.</li>
 * <li>Mục 4A: "khung đông" được đo theo số ghế của xe chuẩn của tuyến, không theo xe thật chạy khung. Khung chạy ít
 * ghế hơn một xe chuẩn được đánh dấu, để thấy người bị từ chối ở đó là do xe nhỏ chứ không do dự báo.</li>
 * </ul>
 *
 * Chỉ đọc. Câu truy vấn chọn cột, không nạp entity chuyến (Hidden Cost #4); hai câu tổng theo khung của bảng đặt vé
 * dùng lại đúng câu dự báo đọc ({@link BookingRepository#sumQuantityBySlotWithOutcome}).
 */
@Service
@RequiredArgsConstructor
public class SlotOutcomeService {

    /** Hai cửa sổ của màn hình; số ngày khác quy về {@link #DEFAULT_DAYS}. */
    static final List<Integer> WINDOWS = List.of(7, 30);
    static final int DEFAULT_DAYS = 7;

    private final TripRepository tripRepository;
    private final BookingRepository bookingRepository;
    private final RouteRepository routeRepository;

    /** Một khung: tuyến + đầu khung (ngày + giờ tròn). */
    record SlotRef(long routeId, LocalDateTime start) {
    }

    /** Tên và ghế xe chuẩn của một tuyến — phần duy nhất của Route mà bảng cần. */
    record RouteInfo(String label, Integer standardSeats) {
    }

    /** Bảng của cửa sổ {@code days} ngày kết thúc hôm nay (7 hay 30; số khác quy về 7). */
    @Transactional(readOnly = true)
    public SlotOutcomeViewDto build(int days) {
        return build(days, LocalDate.now());
    }

    SlotOutcomeViewDto build(int days, LocalDate today) {
        int window = WINDOWS.contains(days) ? days : DEFAULT_DAYS;
        LocalDate from = today.minusDays(window - 1L);
        List<Object[]> tripRows = tripRepository.findDemandHistoryByStatusBetween(TripStatus.COMPLETED,
                from.atStartOfDay(), today.plusDays(1).atStartOfDay());

        Map<Long, RouteInfo> routes = new HashMap<>();
        for (Route route : routeRepository.findAllWithStations()) {
            Integer standard = route.getSuitableBusType() != null && route.getSuitableBusType().getCapacity() > 0
                    ? route.getSuitableBusType().getCapacity()
                    : null;
            routes.put(route.getId(),
                    new RouteInfo(route.getDeparturePointDisplay() + " → " + route.getDestinationPointDisplay(), standard));
        }

        List<RowDto> rows = rows(tripRows,
                bookingRepository.sumQuantityBySlotWithOutcome(BookingOutcome.REFUSED),
                bookingRepository.sumQuantityBySlotWithOutcome(BookingOutcome.BOOKED),
                routes);
        return new SlotOutcomeViewDto(window, from, today, rows, totals(rows));
    }

    /**
     * Gom chuyến thành khung và gắn số bị từ chối. Tách riêng, không cần DB, để test chốt được luật.
     *
     * @param tripRows    (routeId, departureTime, ticketsSold, totalSeats) như
     *                    TripRepository.findDemandHistoryByStatusBetween(COMPLETED, …) trả về
     * @param refusedRows (routeId, slotStart, tổng) của dòng REFUSED; dòng của khung không có trong tripRows bị bỏ
     * @param bookedRows  (routeId, slotStart, tổng) của dòng BOOKED — chỉ dùng để biết khung có dòng đặt vé không
     * @param routes      tên và ghế xe chuẩn theo id tuyến; tuyến không có trong đây hiện "Tuyến #id"
     * @return mỗi khung một dòng: khung mới nhất trước, cùng giờ thì theo tên tuyến
     */
    static List<RowDto> rows(List<Object[]> tripRows, List<Object[]> refusedRows, List<Object[]> bookedRows,
            Map<Long, RouteInfo> routes) {
        Map<SlotRef, int[]> slots = new HashMap<>(); // {số chuyến, ghế, vé}
        for (Object[] row : tripRows) {
            if (row[0] == null || row[1] == null || row[2] == null || row[3] == null) {
                continue;
            }
            SlotRef slot = new SlotRef(((Number) row[0]).longValue(),
                    ((LocalDateTime) row[1]).truncatedTo(ChronoUnit.HOURS));
            int[] total = slots.computeIfAbsent(slot, key -> new int[3]);
            total[0]++;
            total[1] += ((Number) row[3]).intValue();
            total[2] += ((Number) row[2]).intValue();
        }

        Map<SlotRef, Integer> refused = sumBySlot(refusedRows);
        Set<SlotRef> withBookings = new HashSet<>(refused.keySet());
        withBookings.addAll(sumBySlot(bookedRows).keySet());

        List<RowDto> out = new ArrayList<>();
        for (Map.Entry<SlotRef, int[]> e : slots.entrySet()) {
            SlotRef slot = e.getKey();
            int[] total = e.getValue();
            RouteInfo route = routes.get(slot.routeId());
            String label = route != null ? route.label() : "Tuyến #" + slot.routeId();
            Integer standard = route != null ? route.standardSeats() : null;
            Integer refusedHere = withBookings.contains(slot) ? refused.getOrDefault(slot, 0) : null;
            out.add(new RowDto(slot.routeId(), label, slot.start(), total[0], total[1], standard, total[2], refusedHere,
                    total[1] - total[2], standard != null && total[1] < standard));
        }
        out.sort(Comparator.comparing(RowDto::getSlotStart).reversed()
                .thenComparing(RowDto::getRouteLabel)
                .thenComparingLong(RowDto::getRouteId));
        return out;
    }

    /** Dòng tổng. Số bị từ chối và tỉ lệ phục vụ chỉ tính trên các khung có dòng đặt vé. */
    static TotalsDto totals(List<RowDto> rows) {
        TotalsDto t = new TotalsDto();
        for (RowDto r : rows) {
            t.setSlots(t.getSlots() + 1);
            t.setTrips(t.getTrips() + r.getTrips());
            t.setSeats(t.getSeats() + r.getSeats());
            t.setTickets(t.getTickets() + r.getTickets());
            t.setEmptySeats(t.getEmptySeats() + r.getEmptySeats());
            if (r.getRefused() != null) {
                t.setSlotsWithBookings(t.getSlotsWithBookings() + 1);
                t.setTicketsWithBookings(t.getTicketsWithBookings() + r.getTickets());
                t.setRefused(t.getRefused() + r.getRefused());
                if (r.getRefused() > 0) {
                    t.setSlotsWithRefusals(t.getSlotsWithRefusals() + 1);
                }
            }
            if (r.isBelowStandard()) {
                t.setSlotsBelowStandard(t.getSlotsBelowStandard() + 1);
                t.setRefusedBelowStandard(t.getRefusedBelowStandard() + (r.getRefused() != null ? r.getRefused() : 0));
            }
        }
        t.setLoadFactor(t.getSeats() > 0 ? 100.0 * t.getTickets() / t.getSeats() : null);
        int demand = t.getTicketsWithBookings() + t.getRefused();
        t.setServedShare(t.getSlotsWithBookings() > 0 && demand > 0 ? 100.0 * t.getTicketsWithBookings() / demand : null);
        return t;
    }

    private static Map<SlotRef, Integer> sumBySlot(List<Object[]> rows) {
        Map<SlotRef, Integer> sums = new HashMap<>();
        for (Object[] row : rows) {
            if (row[0] == null || row[1] == null || row[2] == null) {
                continue;
            }
            sums.merge(new SlotRef(((Number) row[0]).longValue(), (LocalDateTime) row[1]),
                    ((Number) row[2]).intValue(), Integer::sum);
        }
        return sums;
    }
}
