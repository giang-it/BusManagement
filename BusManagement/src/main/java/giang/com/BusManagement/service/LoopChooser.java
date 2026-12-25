package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Bus;
import giang.com.BusManagement.domain.Driver;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.Station;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.dto.LoopLegKind;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * CHỌN CẢ VÒNG CHO MỘT CHUYẾN THÊM — route pairs CT7c (CM-24, cách PA-A); dùng chung từ LD-12 (2026-12-25).
 *
 * <p>Một chuyến thêm làm xe rời bến nhà thì phải có lượt về; xe ở đầu kia thì phải được đưa tới trước. Lớp này trả
 * lời đúng một câu: <b>chuyến thêm này chạy kèm lượt nào, bằng một xe và một tài xế nào?</b> Hai nơi hỏi:
 * <ul>
 * <li>màn Đề xuất ({@link RecommendationService}), và qua nó job đêm ({@link ForecastLoopService}) — chuyến thêm mà
 * DỰ BÁO đòi, đúng giờ khung;</li>
 * <li>job 10 giây ({@link TripService#scanAndSuggestExtraTrips}) — chuyến thêm mà VÉ BÁN THẬT đòi, sau giờ khung 30
 * phút. Trước LD-12 job này tìm xe cho một lượt đi: từ khi lịch thường lệ phủ 45 ngày thì xe nào đang ở bến nhà cũng có
 * chuyến kế tiếp đi từ bến nhà, nên luật vị trí loại hết và job không gán được chiếc nào.</li>
 * </ul>
 *
 * <p>Không có luật nào ở đây: xe và tài xế do {@link TripService#selectLoop} /
 * {@link TripService#selectBestAvailableBus} / {@link TripService#selectBestAvailableDriver} chọn, giờ của lượt đi kèm do
 * {@link LoopEconomics} liệt kê, cổng cuối là hai bản dry-run của {@link TripService}. TripService được truyền vào thay
 * vì inject, vì chính nó cũng là một nơi gọi. Không ghi DB, không giữ chỗ — việc đó của nơi gọi.
 */
final class LoopChooser {

    private LoopChooser() {
    }

    /**
     * Một vòng (CT7c, CM-24 PA-A): loại lượt đi kèm, các lượt theo giờ (chuyến thêm và lượt đi kèm, nếu có), và MỘT xe
     * + MỘT tài xế cho cả vòng. bus null = không có xe; driver null = có xe mà không có tài xế.
     */
    record Loop(LoopLegKind kind, List<Trip> legs, Trip companion, Bus bus, Driver driver) {
        boolean isComplete() {
            return bus != null && driver != null;
        }
    }

    /**
     * Vòng của một chuyến thêm. Một vòng là một khối bến nhà → bến nhà, chọn MỘT LẦN cho một xe và một tài xế
     * ({@link TripService#selectLoop}):
     * <ul>
     *   <li>chuyến thêm rời bến nhà → "về ngay" (RETURN): khung chiều ngược sớm nhất mà cùng xe và cùng tài
     *       xế chạy được cả vòng — đúng luật H1 của lịch sử (QĐ-21 (d));</li>
     *   <li>chuyến thêm về bến nhà → xe đang đứng ở bến xa thì chỉ một lượt (NONE); không có thì "đưa xe
     *       tới trước" (BRING): khung chiều đi muộn nhất còn kịp, cùng xe và cùng tài xế;</li>
     *   <li>tuyến không có đúng một tuyến chiều ngược → chỉ chọn cho chuyến thêm, chiều về tính như một
     *       lượt rỗng (ASSUMED_RETURN).</li>
     * </ul>
     * Không xếp được cả vòng thì trả vòng thiếu (bus hay driver null) — như luật H1 không chạy chuyến thêm khi không có
     * lượt về. Không có gì bị giữ chỗ ở đây.
     *
     * @param candidate   chuyến thêm: tuyến, giờ đi, giờ đến ({@link #candidate})
     * @param reverse     tuyến chiều ngược duy nhất, hay null
     * @param plannedKind loại lượt đi kèm theo kế hoạch ({@link LoopEconomics#plannedKind})
     * @param now         lượt đưa xe tới không khởi hành trước lúc này
     */
    static Loop choose(TripService tripService, Trip candidate, Route reverse, LoopLegKind plannedKind,
            AvailabilityContext availability, LocalDateTime now) {
        if (reverse == null) {
            return single(tripService, LoopLegKind.ASSUMED_RETURN, candidate, availability);
        }
        if (plannedKind == LoopLegKind.RETURN) {
            return firstLoop(tripService, LoopLegKind.RETURN, candidate, reverse,
                    LoopEconomics.returnTimes(candidate.getArrivalTimeExpected()), availability);
        }
        Loop home = single(tripService, LoopLegKind.NONE, candidate, availability);
        if (home.isComplete() && endsAtHome(home.bus(), candidate.getRoute())) {
            return home;
        }
        Loop bring = firstLoop(tripService, LoopLegKind.BRING, candidate, reverse,
                LoopEconomics.bringTimes(candidate.getDepartureTime(), LoopEconomics.durationMinutes(reverse), now),
                availability);
        return bring.isComplete() || bring.bus() != null ? bring : home;
    }

    /**
     * Vòng có lượt đi kèm cụ thể: thử các giờ theo thứ tự (về ngay: sớm trước; đưa xe tới: muộn trước), giờ
     * đầu tiên mà cả vòng có xe + tài xế thì lấy. Không giờ nào được thì trả vòng thiếu, giữ xe của giờ đầu
     * tiên có xe (để ghi vào thẻ).
     */
    private static Loop firstLoop(TripService tripService, LoopLegKind kind, Trip candidate, Route reverse,
            List<LocalDateTime> times, AvailabilityContext availability) {
        Loop partial = new Loop(kind, List.of(candidate), null, null, null);
        for (LocalDateTime time : times) {
            Trip companion = candidate(reverse, time);
            List<Trip> legs = kind == LoopLegKind.BRING ? List.of(companion, candidate) : List.of(candidate, companion);
            TripService.LoopChoice choice = tripService.selectLoop(legs, availability);
            if (choice.isComplete()) {
                return new Loop(kind, legs, companion, choice.bus(), choice.driver());
            }
            if (choice.bus() != null && partial.bus() == null) {
                partial = new Loop(kind, legs, companion, choice.bus(), null);
            }
        }
        return partial;
    }

    /** Vòng một lượt: chỉ chuyến thêm, chọn bằng đúng bộ chọn một chuyến của TripService. */
    private static Loop single(TripService tripService, LoopLegKind kind, Trip candidate,
            AvailabilityContext availability) {
        Bus bus = tripService.selectBestAvailableBus(candidate, candidate.getDepartureTime(),
                candidate.getArrivalTimeExpected(), availability);
        Driver driver = bus != null ? driverFor(tripService, candidate, availability) : null;
        return new Loop(kind, List.of(candidate), null, bus, driver);
    }

    /** Tài xế chính cho một lượt, đúng bộ chọn của TripService (luật 8 giờ, nghỉ 30 phút, vị trí). */
    private static Driver driverFor(TripService tripService, Trip trip, AvailabilityContext availability) {
        double hours = LoopEconomics.durationMinutes(trip.getRoute()) / 60.0;
        return tripService.selectBestAvailableDriver(trip.getDepartureTime(), trip.getArrivalTimeExpected(), hours,
                LoopEconomics.requiredDrivers(hours), List.of(), false, availability, trip.getRoute());
    }

    /**
     * Cổng Business Rule Validation (Phase 3) cho một lượt: gán xe, tài xế, số ghế theo xe, rồi chạy hai
     * bản dry-run. Trả null khi qua; ngược lại là lý do của validator.
     */
    static String gate(TripService tripService, Trip trip, Bus bus, Driver driver) {
        Integer capacity = TripService.seatCapacityOf(bus);
        trip.setBus(bus);
        trip.setDriver(driver);
        trip.setTotalSeats(capacity != null ? capacity : 0);
        ValidationResult busGate = tripService.validateBusForTripDryRun(bus, trip, null);
        if (!busGate.isValid()) {
            return busGate.getFailureReason();
        }
        ValidationResult staffGate = tripService.validateStaffForTripDryRun(trip, null);
        return staffGate.isValid() ? null : staffGate.getFailureReason();
    }

    /** Chuyến tạm (không lưu) trên tuyến route lúc departure, giờ đến suy từ estimatedDuration. */
    static Trip candidate(Route route, LocalDateTime departure) {
        Trip trip = new Trip();
        trip.setRoute(route);
        trip.setDepartureTime(departure);
        trip.setArrivalTimeExpected(departure.plusMinutes(LoopEconomics.durationMinutes(route)));
        return trip;
    }

    /** Các bến nhà của đội xe (QĐ-23): nơi lượt đi kèm theo kế hoạch giả định xe dự phòng đang đứng. */
    static Set<Long> homeStations(Collection<Bus> buses) {
        return buses.stream()
                .map(Bus::getHomeStation)
                .filter(Objects::nonNull)
                .map(Station::getId)
                .collect(Collectors.toSet());
    }

    /** Chuyến trên tuyến route đưa xe về đúng bến nhà của nó (xe chưa có bến nhà thì không). */
    private static boolean endsAtHome(Bus bus, Route route) {
        Station home = bus.getHomeStation();
        Station end = route.getDestinationStation();
        return home != null && end != null && Objects.equals(home.getId(), end.getId());
    }
}
