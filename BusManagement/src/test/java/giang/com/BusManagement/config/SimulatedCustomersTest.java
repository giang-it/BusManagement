package giang.com.BusManagement.config;

import giang.com.BusManagement.config.HistorySimulation.RouteProfile;
import giang.com.BusManagement.domain.Booking;
import giang.com.BusManagement.domain.BookingOutcome;
import giang.com.BusManagement.domain.BookingSource;
import giang.com.BusManagement.domain.BusType;
import giang.com.BusManagement.domain.HolidayFlow;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.RouteStation;
import giang.com.BusManagement.domain.RouteStationId;
import giang.com.BusManagement.domain.Station;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.repository.BookingRepository;
import giang.com.BusManagement.repository.BusTypeRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.RouteStationRepository;
import giang.com.BusManagement.repository.StationRepository;
import giang.com.BusManagement.repository.TripRepository;
import giang.com.BusManagement.service.BookingService;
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
import java.util.function.IntPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 9 P9-3 — khách ảo đặt vé (SimulatedCustomers; ĐV-2, ĐV-7…ĐV-13 trong docs/development/booking_decisions.md):
 * mỗi lần chạy đặt đúng số khách tới hạn của khung (theo đường 15/25/60, D từ cùng bộ sinh và hạt giống với bước đóng
 * khung), chạy lại không đặt trùng, đêm sau chỉ thêm phần của đêm đó, khung đầy thì từ chối từng khách, khung chỉ có
 * chuyến chờ duyệt thì khách chờ, chạy bù sau giờ xe chạy vẫn đặt vào chuyến đã khởi hành, vé quầy cộng thêm chứ
 * không thế chỗ khách ảo. Chạy trên busmanagement_test, @Transactional nên mọi bản ghi được rollback.
 *
 * <p>Nhu cầu mô phỏng D phụ thuộc id tuyến (đổi theo thứ tự chạy test) và ngày, nên mỗi ca TỰ CHỌN một khung thoả
 * tiền đề của nó ({@link #pick}) thay vì cố định "khung 18:00 của tuyến đi" — cố định thì vài lần chạy sẽ trượt tiền
 * đề và đỏ dù code đúng. Bước khách ảo không đọc đồng hồ thật (nhận {@code now} làm tham số), nên ca được chọn cả
 * "hôm nay" của lần chạy.
 */
@SpringBootTest
@Transactional
class SimulatedCustomersTest {

    /** Ngày mốc để diễn đạt tiền đề theo khoảng cách N − hôm nay ({@code dueBy} chỉ phụ thuộc khoảng cách đó). */
    private static final LocalDate REF = LocalDate.of(2026, 1, 15);

    @Autowired private SimulatedCustomers simulatedCustomers;
    @Autowired private BookingService bookingService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private TripRepository tripRepository;
    @Autowired private BusTypeRepository busTypeRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStationRepository routeStationRepository;
    @Autowired private StationRepository stationRepository;
    @Autowired private EntityManager em;

    private BusType type;
    private Route out;
    private Route back;
    private Route outside;
    private List<Long> routeIds;

    @BeforeEach
    void setUp() {
        type = new BusType();
        type.setTypeName("SC 22 " + System.nanoTime());
        type.setCapacity(22);
        type = busTypeRepository.save(type);
        Station home = station("Bến nhà SC");
        Station far = station("Bến xa SC");
        out = route(home, far, HolidayFlow.LEAVING_HUB);
        back = route(far, home, HolidayFlow.TOWARD_HUB);
        outside = route(home, station("Bến ngoài SC"), HolidayFlow.LEAVING_HUB);
        routeIds = List.of(out.getId(), back.getId());
    }

    /**
     * Khung ngày N = hôm nay + 2: lần chạy 01:00 đặt đúng số khách tới hạn (nhóm sớm + nhóm vừa tới hôm nay), mỗi
     * khách 1 vé, một dòng. Chạy lại cùng đêm: không thêm ai.
     */
    @Test
    void aSlotOnSale_getsExactlyTheCustomersDueByToday_andARerunTheSameNightAddsNobody() {
        Slot s = pick(2, d -> SimulatedCustomers.dueBy(d, REF, REF.minusDays(2)) > 0);
        int due = SimulatedCustomers.dueBy(s.demand(), s.day(), s.today());
        Trip main = activeTrip(s.route(), s.start(), 500);
        flushAndClear();

        SimulatedCustomers.Result first = simulatedCustomers.bookDueCustomers(s.oneAm(), routeIds);
        flushAndClear();

        assertNull(first.skipped());
        assertEquals(new SimulatedCustomers.Result(1, due, 0, 0, null), first);
        List<Booking> rows = simulatedRows(s);
        assertEquals(due, rows.size(), "mỗi khách một dòng");
        assertTrue(rows.stream().allMatch(b -> b.getQuantity() == 1 && b.getOutcome() == BookingOutcome.BOOKED
                && b.getTrip().getId().equals(main.getId()) && s.oneAm().equals(b.getBookedAt())));
        assertEquals(due, sold(main));

        SimulatedCustomers.Result again = simulatedCustomers.bookDueCustomers(s.oneAm().plusHours(3), routeIds);
        flushAndClear();
        assertEquals(new SimulatedCustomers.Result(0, 0, 0, 0, null), again, "chạy lại không đặt trùng");
        assertEquals(due, simulatedRows(s).size());
    }

    /** Đêm sau chỉ thêm phần của đêm đó; tổng luôn bằng số tới hạn của đêm đang chạy. */
    @Test
    void theNextNight_addsOnlyThatNightsShare() {
        Slot s = pick(3, d -> SimulatedCustomers.dueBy(d, REF, REF.minusDays(2))
                > SimulatedCustomers.dueBy(d, REF, REF.minusDays(3)));
        Trip main = activeTrip(s.route(), s.start(), 500);
        flushAndClear();

        simulatedCustomers.bookDueCustomers(s.oneAm(), routeIds);
        SimulatedCustomers.Result next = simulatedCustomers.bookDueCustomers(s.oneAm().plusDays(1), routeIds);
        flushAndClear();

        int dueToday = SimulatedCustomers.dueBy(s.demand(), s.day(), s.today());
        int dueTomorrow = SimulatedCustomers.dueBy(s.demand(), s.day(), s.today().plusDays(1));
        assertEquals(dueTomorrow - dueToday, next.booked());
        assertEquals(dueTomorrow, simulatedRows(s).size());
        assertEquals(dueTomorrow, sold(main));
    }

    /** Ngày xe chạy (đủ D khách) mà khung chỉ có 2 ghế: 2 khách có chỗ, mỗi khách còn lại một dòng bị từ chối. */
    @Test
    void aFullSlot_refusesTheRestOfTheCustomers_oneRowEach() {
        Slot s = pick(0, d -> d > 2);
        Trip main = activeTrip(s.route(), s.start(), 2);
        flushAndClear();

        SimulatedCustomers.Result result = simulatedCustomers.bookDueCustomers(s.oneAm(), routeIds);
        flushAndClear();

        assertEquals(new SimulatedCustomers.Result(1, 2, s.demand() - 2, 0, null), result);
        List<Booking> rows = simulatedRows(s);
        assertEquals(s.demand(), rows.size());
        assertEquals(s.demand() - 2, rows.stream().filter(b -> b.getOutcome() == BookingOutcome.REFUSED
                && b.getTrip() == null).count());
        assertEquals(2, sold(main));
    }

    /**
     * Khung chỉ có chuyến chờ duyệt: không ai đặt, không ai bị từ chối — khung "chờ" (ĐV-13). Sau khi chuyến được
     * mở bán, lần chạy kế tiếp đặt một lần mọi khách đã tới hạn, kể cả của những đêm đã chờ.
     */
    @Test
    void aSlotWithOnlyAPendingTrip_waits_thenGetsEveryDueCustomerOnceOnSale() {
        Slot s = pick(2, d -> SimulatedCustomers.dueBy(d, REF, REF.minusDays(2)) > 0);
        int due = SimulatedCustomers.dueBy(s.demand(), s.day(), s.today());
        Trip pending = activeTrip(s.route(), s.start(), 500);
        pending.setStatus(TripStatus.PENDING_APPROVAL);
        tripRepository.save(pending);
        flushAndClear();

        SimulatedCustomers.Result waiting = simulatedCustomers.bookDueCustomers(s.oneAm(), routeIds);
        flushAndClear();
        assertEquals(new SimulatedCustomers.Result(0, 0, 0, 1, null), waiting);
        assertTrue(simulatedRows(s).isEmpty());

        Trip approved = tripRepository.findById(pending.getId()).orElseThrow();
        approved.setStatus(TripStatus.ACTIVE);
        tripRepository.save(approved);
        flushAndClear();
        SimulatedCustomers.Result later = simulatedCustomers.bookDueCustomers(s.oneAm().plusHours(9), routeIds);
        flushAndClear();
        assertEquals(due, later.booked());
        assertEquals(due, sold(approved));
    }

    /**
     * Chạy bù sau giờ xe chạy (ĐV-10): khung của hôm qua, chuyến đã khởi hành mà chưa được đóng — đủ D khách đặt
     * vào nó, trước khi bước đóng khung chạy.
     */
    @Test
    void catchUp_afterDeparture_booksEveryCustomerIntoTheDepartedTrip() {
        Slot s = pick(-1, d -> d > 0);
        Trip departed = activeTrip(s.route(), s.start(), 500);
        departed.setStatus(TripStatus.DEPARTED);
        tripRepository.save(departed);
        flushAndClear();

        SimulatedCustomers.Result result = simulatedCustomers.bookDueCustomers(s.oneAm(), routeIds);
        flushAndClear();

        assertEquals(s.demand(), result.booked());
        assertEquals(s.demand(), sold(departed));
    }

    /** Vé người thật CỘNG THÊM vào D (ĐV-7): khách ảo vẫn đặt đủ phần của mình, không trừ vé quầy. */
    @Test
    void counterTickets_addToTheSimulatedCustomers_notReplaceThem() {
        Slot s = pick(2, d -> SimulatedCustomers.dueBy(d, REF, REF.minusDays(2)) > 0);
        int due = SimulatedCustomers.dueBy(s.demand(), s.day(), s.today());
        Trip main = activeTrip(s.route(), s.start(), 500);
        flushAndClear();
        bookingService.bookAtCounter(s.route().getId(), s.start(), 5, null, null, s.oneAm().minusHours(2));
        flushAndClear();

        simulatedCustomers.bookDueCustomers(s.oneAm(), routeIds);
        flushAndClear();

        assertEquals(due, simulatedRows(s).size());
        assertEquals(due + 5, sold(main));
    }

    /** Tuyến ngoài lịch thường lệ và giờ ngoài khung (09:15) không có khách ảo — như bước đóng khung. */
    @Test
    void otherRoutes_andOffSlotHours_getNoSimulatedCustomers() {
        LocalDate today = LocalDate.now();
        LocalDate n = today.plusDays(1);
        Trip otherRoute = activeTrip(outside, n.atTime(18, 0), 500);
        Trip offHour = activeTrip(out, n.atTime(9, 15), 500);
        flushAndClear();

        simulatedCustomers.bookDueCustomers(today.atTime(1, 0), routeIds);
        flushAndClear();

        assertEquals(0, sold(otherRoute));
        assertEquals(0, sold(offHour));
        assertTrue(bookingRepository.findAll().stream().noneMatch(b -> b.getRoute().getId().equals(outside.getId())
                || b.getSlotStart().getHour() == 9));
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    /** Khung của một ca: tuyến, chỉ số giờ khung, ngày xe chạy N, "hôm nay" của lần chạy, và D của khung. */
    private record Slot(Route route, int hourIndex, LocalDate day, LocalDate today, int demand) {
        LocalDateTime start() {
            return day.atTime(HistorySimulation.DEPARTURE_HOURS.get(hourIndex), 0);
        }

        LocalDateTime oneAm() {
            return today.atTime(1, 0);
        }
    }

    /**
     * Chọn khung N = "hôm nay" + {@code daysAhead} (tuyến đi hay về, giờ khung 06/12/18, "hôm nay" dời dần từ ngày
     * thật) sao cho D thoả {@code demandOk}.
     */
    private Slot pick(int daysAhead, IntPredicate demandOk) {
        for (int shift = 0; shift < 60; shift++) {
            LocalDate today = LocalDate.now().plusDays(shift);
            LocalDate day = today.plusDays(daysAhead);
            for (Route route : List.of(out, back)) {
                for (int h = 0; h < HistorySimulation.DEPARTURE_HOURS.size(); h++) {
                    int demand = demandOf(route, day, h);
                    if (demandOk.test(demand)) {
                        return new Slot(route, h, day, today, demand);
                    }
                }
            }
        }
        throw new AssertionError("không tìm được khung thoả tiền đề trong 60 ngày");
    }

    private Map<Long, RouteProfile> profiles;
    private HistorySimulation simulation;

    /** Số khách của một khung — cùng hồ sơ tuyến, cùng hạt giống như bước khách ảo. */
    private int demandOf(Route route, LocalDate date, int hourIndex) {
        if (simulation == null) {
            flushAndClear();
            List<Route> routes = routeRepository.findAllWithStations().stream()
                    .filter(r -> routeIds.contains(r.getId())).toList();
            profiles = HistoricalDataBackfill.profilesOf(routes);
            simulation = new HistorySimulation(HistoricalDataBackfill.RANDOM_SEED, List.copyOf(profiles.values()),
                    LocalDate.now());
        }
        return simulation.demand(profiles.get(route.getId()), date, hourIndex);
    }

    private List<Booking> simulatedRows(Slot s) {
        return bookingRepository.findAll().stream()
                .filter(b -> b.getSource() == BookingSource.SIMULATED && b.getRoute().getId().equals(s.route().getId())
                        && b.getSlotStart().equals(s.start()))
                .toList();
    }

    private int sold(Trip trip) {
        return ((Number) em.createNativeQuery("SELECT tickets_sold FROM trips WHERE id = :id")
                .setParameter("id", trip.getId()).getSingleResult()).intValue();
    }

    private Trip activeTrip(Route route, LocalDateTime departure, int seats) {
        Trip t = new Trip();
        t.setRoute(route);
        t.setDepartureTime(departure);
        t.setArrivalTimeExpected(departure.plusMinutes(route.getEstimatedDuration()));
        t.setStatus(TripStatus.ACTIVE);
        t.setTotalSeats(seats);
        t.setPrice(new BigDecimal("100000"));
        return tripRepository.save(t);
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
