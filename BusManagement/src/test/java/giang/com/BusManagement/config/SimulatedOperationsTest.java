package giang.com.BusManagement.config;

import giang.com.BusManagement.config.HistorySimulation.RouteProfile;
import giang.com.BusManagement.domain.Bus;
import giang.com.BusManagement.domain.BusStatus;
import giang.com.BusManagement.domain.BusType;
import giang.com.BusManagement.domain.HolidayFlow;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.RouteStation;
import giang.com.BusManagement.domain.RouteStationId;
import giang.com.BusManagement.domain.Station;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.repository.BusRepository;
import giang.com.BusManagement.repository.BusTypeRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.RouteStationRepository;
import giang.com.BusManagement.repository.StationRepository;
import giang.com.BusManagement.repository.TripRepository;
import giang.com.BusManagement.service.TripService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Route pairs CT8a (CM-23 cách V4) — vận hành mô phỏng đóng các chuyến đã chạy xong qua FSM, với đúng số vé đã đặt
 * (Phase 9 P9-4; trước đó bước này rót số khách của mô hình nhu cầu bộ sinh lịch sử vào chuyến); chuyến chờ duyệt quá
 * giờ bị hủy; ngày bảo trì đã qua được ghi nhận đúng thứ tự giữa các chuyến của xe. Chủ dự án duyệt 2026-11-25.
 *
 * <p>Bối cảnh: một cặp "Bến nhà SO" ↔ "Bến xa SO", 100 km, 2 giờ, xe 22 chỗ; chỉ cặp này nằm trong danh sách
 * tuyến của lịch thường lệ (truyền thẳng danh sách tuyến). Số khách mô phỏng của khung tính lại bằng HistorySimulation
 * với cùng hồ sơ tuyến và cùng hạt giống — chỉ để chọn một ngày mà phép rót cũ sẽ đổi số vé.
 */
@SpringBootTest
@Transactional
class SimulatedOperationsTest {

    @Autowired private SimulatedOperations simulatedOperations;
    @Autowired private TripRepository tripRepository;
    @Autowired private BusRepository busRepository;
    @Autowired private BusTypeRepository busTypeRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStationRepository routeStationRepository;
    @Autowired private StationRepository stationRepository;
    @Autowired private EntityManager em;
    @Autowired private TripService tripService;

    private BusType type;
    private Station home;
    private Route out;
    private Route back;
    private Route outside;
    private List<Long> routeIds;

    @BeforeEach
    void setUp() {
        type = new BusType();
        type.setTypeName("SO 22 " + System.nanoTime());
        type.setCapacity(22);
        type = busTypeRepository.save(type);
        home = station("Bến nhà SO");
        Station far = station("Bến xa SO");
        out = route(home, far, HolidayFlow.LEAVING_HUB);
        back = route(far, home, HolidayFlow.TOWARD_HUB);
        outside = route(home, station("Bến ngoài SO"), HolidayFlow.LEAVING_HUB);
        routeIds = List.of(out.getId(), back.getId());
    }

    /**
     * Phase 9 P9-4: khung 06:00 của một ngày vừa qua có chuyến chính (22 ghế, 5 vé) và một chuyến tăng cường 06:30 (40
     * ghế, 2 vé), cả hai đã tới nơi: mỗi chuyến giữ ĐÚNG số vé đã đặt — bước đóng khung không rót số khách mô phỏng
     * của khung vào nữa. Ngày được chọn sao cho phép rót cũ đổi số vé (khách mô phỏng của khung > 5: chuyến chính sẽ
     * lên min(khách, 22)), nên test này đỏ nếu phép rót quay lại. Cả hai đi ACTIVE → DEPARTED → COMPLETED, xe về READY
     * và odometer cộng 100 km.
     */
    @Test
    void aFinishedSlot_isClosedWithExactlyTheTicketsBooked_throughTheStateMachine() {
        LocalDate day = null;
        for (int ago = 1; ago <= 30 && day == null; ago++) {
            if (demandOf(out, LocalDate.now().minusDays(ago), 0) > 5) {
                day = LocalDate.now().minusDays(ago);
            }
        }
        assertNotNull(day, "tiền đề: một ngày trong 30 ngày gần nhất có hơn 5 khách mô phỏng ở khung 06:00");
        Bus busA = bus("SO-A");
        Bus busB = bus("SO-B");
        Trip mainTrip = trip(out, day.atTime(6, 0), TripStatus.ACTIVE, busA, false);
        mainTrip.setTicketsSold(5);
        Trip main = tripRepository.save(mainTrip);
        Trip bigExtra = trip(out, day.atTime(6, 30), TripStatus.ACTIVE, busB, true);
        bigExtra.setTotalSeats(40);
        bigExtra.setTicketsSold(2);
        Trip extra = tripRepository.save(bigExtra);
        flushAndClear();

        SimulatedOperations.Result result = simulatedOperations.closeFinishedTrips(LocalDateTime.now(), routeIds);
        flushAndClear();

        assertNull(result.skipped());
        assertEquals(2, result.closedTrips());
        assertEquals(1, result.closedSlots());
        Trip closedMain = tripRepository.findById(main.getId()).orElseThrow();
        Trip closedExtra = tripRepository.findById(extra.getId()).orElseThrow();
        assertEquals(TripStatus.COMPLETED, closedMain.getStatus());
        assertEquals(TripStatus.COMPLETED, closedExtra.getStatus());
        assertEquals(5, closedMain.getTicketsSold(), "giữ đúng số vé đã đặt, khách mô phỏng=" + demandOf(out, day, 0));
        assertEquals(2, closedExtra.getTicketsSold(), "không rót người bị từ chối vào chuyến tăng cường");
        assertEquals(7, result.tickets());
        Bus after = busRepository.findById(busA.getId()).orElseThrow();
        assertEquals(BusStatus.READY, after.getStatus());
        assertEquals(1100.0, after.getOdometer(), 1e-9, "odometer cộng quãng đường tuyến qua FSM");
    }

    /**
     * Không đụng tới: khung còn chuyến chưa tới nơi (để lần sau), tuyến ngoài lịch thường lệ, giờ ngoài khung.
     * Chuyến chờ duyệt đã qua giờ khởi hành thì bị hủy.
     */
    @Test
    void unfinishedSlots_otherRoutes_andOffSlotHours_areLeftAlone_whilePastPendingTripsAreCancelled() {
        LocalDateTime now = LocalDateTime.now();
        Bus bus = bus("SO-C");
        // Khung 18:00 hôm qua mà chuyến chưa tới nơi (giờ đến kéo dài tới sau now) — không phụ thuộc giờ chạy test.
        Trip late = trip(out, now.toLocalDate().minusDays(1).atTime(18, 0), TripStatus.ACTIVE, bus, false);
        late.setArrivalTimeExpected(now.plusHours(1));
        Trip running = tripRepository.save(late);
        Trip otherRoute = tripRepository.save(trip(outside, now.minusDays(1).withHour(6).withMinute(0), TripStatus.ACTIVE,
                bus, false));
        Trip offHour = tripRepository.save(trip(out, now.minusDays(1).withHour(9).withMinute(15), TripStatus.ACTIVE,
                bus, false));
        Trip pending = tripRepository.save(trip(back, now.minusDays(1).withHour(12).withMinute(0),
                TripStatus.PENDING_APPROVAL, null, false));
        flushAndClear();

        SimulatedOperations.Result result = simulatedOperations.closeFinishedTrips(now, routeIds);
        flushAndClear();

        assertEquals(0, result.closedTrips());
        assertEquals(1, result.cancelledPending());
        assertEquals(TripStatus.ACTIVE, tripRepository.findById(otherRoute.getId()).orElseThrow().getStatus());
        assertEquals(TripStatus.ACTIVE, tripRepository.findById(offHour.getId()).orElseThrow().getStatus());
        assertEquals(TripStatus.CANCELLED, tripRepository.findById(pending.getId()).orElseThrow().getStatus());
        assertEquals(TripStatus.ACTIVE, tripRepository.findById(running.getId()).orElseThrow().getStatus());
        assertEquals(1, result.waitingSlots(), "khung có chuyến chưa tới nơi chờ lần sau");
    }

    /**
     * Ngày bảo trì dự kiến hôm kia: chuyến trước ngày đó vào km trước lần bảo trì, chuyến sau ngày đó vào km
     * sau — lần bảo trì được ghi nhận đúng chỗ giữa hai chuyến, và ngày dự kiến được bỏ.
     */
    @Test
    void aPastPlannedMaintenanceDay_isRecordedBetweenTheBusTripsInTimeOrder() {
        LocalDate serviceDay = LocalDate.now().minusDays(2);
        Bus bus = bus("SO-D");
        bus.setPlannedMaintenanceDate(serviceDay);
        busRepository.save(bus);
        tripRepository.save(trip(out, serviceDay.minusDays(1).atTime(6, 0), TripStatus.ACTIVE, bus, false));
        tripRepository.save(trip(back, serviceDay.minusDays(1).atTime(12, 0), TripStatus.ACTIVE, bus, false));
        tripRepository.save(trip(out, serviceDay.plusDays(1).atTime(6, 0), TripStatus.ACTIVE, bus, false));
        flushAndClear();

        SimulatedOperations.Result result = simulatedOperations.closeFinishedTrips(LocalDateTime.now(), routeIds);
        flushAndClear();

        Bus after = busRepository.findById(bus.getId()).orElseThrow();
        assertEquals(3, result.closedTrips());
        assertEquals(1, result.serviced().size(), result.serviced().toString());
        assertTrue(result.serviced().get(0).startsWith("SO-D"));
        assertNull(after.getPlannedMaintenanceDate(), "ngày dự kiến đã dùng");
        assertEquals(1300.0, after.getOdometer(), 1e-9);
        assertEquals(1200.0, after.getLastMaintenanceOdometer(), 1e-9, "bảo trì sau hai chuyến trước ngày đó");
        assertEquals(100.0, after.getKmSinceLastMaintenance(), 1e-9, "chỉ chuyến sau ngày bảo trì tính vào km mới");
    }

    /**
     * LD-5: máy tắt lâu nên hai ngày bảo trì đã qua, và còn một ngày ở tương lai. Mỗi lần bảo trì được ghi đúng chỗ
     * giữa các chuyến; km cuối cùng chỉ đếm từ lần bảo trì thứ hai, và ngày tương lai còn nguyên.
     */
    @Test
    void severalPastMaintenanceDays_areEachRecordedInTimeOrder_andFutureDaysAreKept() {
        LocalDate today = LocalDate.now();
        Bus bus = bus("SO-H");
        bus.addPlannedMaintenance(today.minusDays(6), today.minusDays(8));
        bus.addPlannedMaintenance(today.minusDays(3), today.minusDays(8));
        bus.addPlannedMaintenance(today.plusDays(9), today.minusDays(8));
        busRepository.save(bus);
        tripRepository.save(trip(out, today.minusDays(7).atTime(6, 0), TripStatus.ACTIVE, bus, false));
        tripRepository.save(trip(back, today.minusDays(5).atTime(12, 0), TripStatus.ACTIVE, bus, false));
        tripRepository.save(trip(out, today.minusDays(2).atTime(6, 0), TripStatus.ACTIVE, bus, false));
        flushAndClear();

        SimulatedOperations.Result result = simulatedOperations.closeFinishedTrips(LocalDateTime.now(), routeIds);
        flushAndClear();

        Bus after = busRepository.findById(bus.getId()).orElseThrow();
        assertEquals(2, result.serviced().size(), result.serviced().toString());
        assertEquals(1300.0, after.getOdometer(), 1e-9);
        assertEquals(1200.0, after.getLastMaintenanceOdometer(), 1e-9, "lần thứ hai: sau hai chuyến");
        assertEquals(today.plusDays(9), after.getPlannedMaintenanceDate());
        assertTrue(after.getLaterMaintenanceDates().isEmpty());
    }

    /**
     * Lỗi #29, tình huống B: chuyến 18:00 hôm qua của xe đã được Admin bấm Xuất phát và chưa tới nơi. Chuyến 12:00
     * cùng ngày của xe đó vẫn được đóng (ghi bù một chuyến đã chạy trước): không khung nào bị chặn, xe giữ TRAVELING
     * vì chuyến 18:00 còn trên đường, odometer cộng 100 km của chuyến 12:00.
     */
    @Test
    void aLaterTripAlreadyDeparted_doesNotStopClosingTheEarlierSlot_andTheBusStaysTravelling() {
        LocalDateTime now = LocalDateTime.now();
        LocalDate yesterday = now.toLocalDate().minusDays(1);
        Bus bus = bus("SO-E");
        bus.setStatus(BusStatus.TRAVELING);
        busRepository.save(bus);
        Trip noon = tripRepository.save(trip(out, yesterday.atTime(12, 0), TripStatus.ACTIVE, bus, false));
        Trip lateEvening = trip(back, yesterday.atTime(18, 0), TripStatus.DEPARTED, bus, false);
        lateEvening.setArrivalTimeExpected(now.plusHours(1));
        Trip evening = tripRepository.save(lateEvening);
        flushAndClear();

        SimulatedOperations.Result result = simulatedOperations.closeFinishedTrips(now, routeIds);
        flushAndClear();

        assertEquals(1, result.closedTrips());
        assertTrue(result.blockedSlots().isEmpty(), result.blockedSlots().toString());
        assertEquals(1, result.waitingSlots(), "khung 18:00 chờ chuyến tới nơi");
        assertEquals(TripStatus.COMPLETED, tripRepository.findById(noon.getId()).orElseThrow().getStatus());
        assertEquals(TripStatus.DEPARTED, tripRepository.findById(evening.getId()).orElseThrow().getStatus());
        Bus after = busRepository.findById(bus.getId()).orElseThrow();
        assertEquals(BusStatus.TRAVELING, after.getStatus(), "xe còn ở chuyến 18:00");
        assertEquals(1100.0, after.getOdometer(), 1e-9);
    }

    /**
     * Lỗi #29, tình huống C: xe còn một chuyến tay ở tuyến ngoài lịch, bấm Xuất phát ba ngày trước rồi quên Hoàn
     * thành. Khung 06:00 hôm qua có chuyến của xe đó thì bị bỏ qua CẢ khung (kể cả chuyến tăng cường 06:30 của xe
     * khác) và báo lý do; khung khác vẫn đóng — không để cả bước rollback. Hoàn thành chuyến bị quên rồi chạy lại thì
     * khung đó tự đóng và xe về READY.
     */
    @Test
    void aBusStillOnAnEarlierTrip_holdsBackOnlyItsSlot_untilThatTripIsCompleted() {
        LocalDateTime now = LocalDateTime.now();
        LocalDate yesterday = now.toLocalDate().minusDays(1);
        Bus stuck = bus("SO-F");
        stuck.setStatus(BusStatus.TRAVELING);
        busRepository.save(stuck);
        Bus free = bus("SO-G");
        Trip forgotten = tripRepository.save(trip(outside, now.toLocalDate().minusDays(3).atTime(9, 0),
                TripStatus.DEPARTED, stuck, false));
        Trip stuckTrip = tripRepository.save(trip(out, yesterday.atTime(6, 0), TripStatus.ACTIVE, stuck, false));
        Trip sameSlot = tripRepository.save(trip(out, yesterday.atTime(6, 30), TripStatus.ACTIVE, free, true));
        Trip otherSlot = tripRepository.save(trip(back, yesterday.atTime(12, 0), TripStatus.ACTIVE, free, false));
        flushAndClear();

        SimulatedOperations.Result first = simulatedOperations.closeFinishedTrips(now, routeIds);
        flushAndClear();

        assertEquals(1, first.closedTrips());
        assertEquals(1, first.closedSlots());
        assertEquals(1, first.blockedSlots().size());
        assertTrue(first.blockedSlots().get(0).contains("#" + forgotten.getId()), first.blockedSlots().get(0));
        assertEquals(TripStatus.ACTIVE, tripRepository.findById(stuckTrip.getId()).orElseThrow().getStatus());
        assertEquals(TripStatus.ACTIVE, tripRepository.findById(sameSlot.getId()).orElseThrow().getStatus(),
                "cả khung chờ, để dự báo không đọc nửa khung");
        assertEquals(TripStatus.COMPLETED, tripRepository.findById(otherSlot.getId()).orElseThrow().getStatus());
        assertEquals(BusStatus.TRAVELING, busRepository.findById(stuck.getId()).orElseThrow().getStatus());

        tripService.updateTripStatus(forgotten.getId(), TripStatus.COMPLETED);
        flushAndClear();
        SimulatedOperations.Result second = simulatedOperations.closeFinishedTrips(now, routeIds);
        flushAndClear();

        assertEquals(2, second.closedTrips());
        assertTrue(second.blockedSlots().isEmpty(), second.blockedSlots().toString());
        assertEquals(TripStatus.COMPLETED, tripRepository.findById(stuckTrip.getId()).orElseThrow().getStatus());
        assertEquals(TripStatus.COMPLETED, tripRepository.findById(sameSlot.getId()).orElseThrow().getStatus());
        assertEquals(BusStatus.READY, busRepository.findById(stuck.getId()).orElseThrow().getStatus());
    }

    /**
     * Lỗi #51: job đóng khung theo đồng hồ của LẦN CHẠY, không theo giờ máy. Chạy với giờ 01:00 ngày kia thì khung 06:00
     * ngày mai (chưa tới, nếu tính theo giờ máy) vẫn đóng được, km vẫn cộng. Chuyến tới nơi đúng giờ chạy cũng đóng.
     */
    @Test
    void theNightlyClosing_isNotHeldBackByTheTimingRule_becauseItUsesItsOwnClock() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        LocalDateTime run = tomorrow.plusDays(1).atTime(1, 0);
        Bus morning = bus("SO-T1");
        Bus night = bus("SO-T2");
        Trip early = tripRepository.save(trip(out, tomorrow.atTime(6, 0), TripStatus.ACTIVE, morning, false));
        Trip justArrived = trip(back, tomorrow.atTime(18, 0), TripStatus.ACTIVE, night, false);
        justArrived.setArrivalTimeExpected(run);
        Trip late = tripRepository.save(justArrived);
        flushAndClear();

        SimulatedOperations.Result result = simulatedOperations.closeFinishedTrips(run, routeIds);
        flushAndClear();

        assertEquals(2, result.closedTrips());
        assertTrue(result.blockedSlots().isEmpty(), result.blockedSlots().toString());
        assertEquals(TripStatus.COMPLETED, tripRepository.findById(early.getId()).orElseThrow().getStatus());
        assertEquals(TripStatus.COMPLETED, tripRepository.findById(late.getId()).orElseThrow().getStatus());
        assertEquals(1100.0, busRepository.findById(morning.getId()).orElseThrow().getOdometer(), 1e-9);
    }

    /**
     * LD-12: vòng của job 10 giây không ai duyệt mà lượt đầu (hôm qua) đã qua giờ — hủy cả lượt về ngày mai: chiếc xe
     * không có mặt ở bến xa. Vòng dự báo thì bước này chỉ hủy lượt đã qua, phần còn lại do ForecastLoopService rút.
     */
    @Test
    void anExpiredScanLoop_isCancelledWhole_whileAForecastLoopKeepsItsFutureLeg() {
        LocalDateTime now = LocalDateTime.now();
        Bus bus = bus("SO-L");
        Trip[] scan = pendingLoop(bus, now, true);
        Trip[] forecast = pendingLoop(bus, now, null);
        flushAndClear();

        SimulatedOperations.Result result = simulatedOperations.closeFinishedTrips(now, routeIds);
        flushAndClear();

        assertEquals(3, result.cancelledPending());
        assertEquals(TripStatus.CANCELLED, tripRepository.findById(scan[0].getId()).orElseThrow().getStatus());
        assertEquals(TripStatus.CANCELLED, tripRepository.findById(scan[1].getId()).orElseThrow().getStatus());
        assertEquals(TripStatus.CANCELLED, tripRepository.findById(forecast[0].getId()).orElseThrow().getStatus());
        assertEquals(TripStatus.PENDING_APPROVAL, tripRepository.findById(forecast[1].getId()).orElseThrow().getStatus());
    }

    /** Vòng chờ duyệt hai lượt: đi lúc 06:00 hôm qua, về lúc 06:00 ngày mai. */
    private Trip[] pendingLoop(Bus bus, LocalDateTime now, Boolean byScan) {
        Trip go = tripRepository.save(trip(out, now.toLocalDate().minusDays(1).atTime(6, 0),
                TripStatus.PENDING_APPROVAL, bus, true));
        Trip comeBack = trip(back, now.toLocalDate().plusDays(1).atTime(6, 0), TripStatus.PENDING_APPROVAL, bus, true);
        for (Trip leg : List.of(go, comeBack)) {
            leg.setForecastLoopId(go.getId());
            leg.setLoopByScan(byScan);
        }
        return new Trip[] { tripRepository.save(go), tripRepository.save(comeBack) };
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private Map<Long, RouteProfile> profiles;
    private HistorySimulation simulation;

    /** Nhu cầu mô phỏng của một khung — cùng hồ sơ tuyến, cùng hạt giống như bước vận hành; dựng một lần mỗi test. */
    private int demandOf(Route route, LocalDate date, int hourIndex) {
        if (simulation == null) {
            List<Route> routes = routeRepository.findAllWithStations().stream()
                    .filter(r -> routeIds.contains(r.getId())).toList();
            profiles = HistoricalDataBackfill.profilesOf(routes);
            simulation = new HistorySimulation(HistoricalDataBackfill.RANDOM_SEED, List.copyOf(profiles.values()),
                    LocalDate.now());
        }
        return simulation.demand(profiles.get(route.getId()), date, hourIndex);
    }

    private Trip trip(Route route, LocalDateTime departure, TripStatus status, Bus bus, boolean extra) {
        Trip t = new Trip();
        t.setRoute(route);
        t.setDepartureTime(departure);
        t.setArrivalTimeExpected(departure.plusMinutes(route.getEstimatedDuration()));
        t.setStatus(status);
        t.setTotalSeats(22);
        t.setPrice(new BigDecimal("100000"));
        t.setBus(bus);
        t.setExtraTrip(extra);
        return t;
    }

    private Bus bus(String plate) {
        Bus b = new Bus();
        b.setLicensePlate(plate);
        b.setBrand("TestBrand");
        b.setBusType(type);
        b.setOdometer(1000.0);
        b.setLastMaintenanceOdometer(1000.0);
        b.setMaintenanceThreshold(100000.0);
        b.setStatus(BusStatus.READY);
        b.setHomeStation(home);
        return busRepository.save(b);
    }

    private Station station(String name) {
        Station s = new Station();
        s.setStationName(name + " " + System.nanoTime());
        return stationRepository.save(s);
    }

    private Route route(Station from, Station to, HolidayFlow flow) {
        Route r = new Route();
        r.setDistanceKm(100.0);
        r.setEstimatedDuration(120);
        r.setSuitableBusType(type);
        r.setHolidayFlow(flow);
        Route saved = routeRepository.save(r);
        stop(saved, from, 1);
        stop(saved, to, 2);
        return saved;
    }

    private void stop(Route route, Station station, int order) {
        RouteStation rs = new RouteStation();
        rs.setId(new RouteStationId(route.getId(), station.getId()));
        rs.setRoute(route);
        rs.setStation(station);
        rs.setStopOrder(order);
        routeStationRepository.save(rs);
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }
}
