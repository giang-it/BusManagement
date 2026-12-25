package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Bus;
import giang.com.BusManagement.domain.BusStatus;
import giang.com.BusManagement.domain.BusType;
import giang.com.BusManagement.domain.Driver;
import giang.com.BusManagement.domain.Role;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.RouteStation;
import giang.com.BusManagement.domain.RouteStationId;
import giang.com.BusManagement.domain.Station;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.domain.User;
import giang.com.BusManagement.repository.BusRepository;
import giang.com.BusManagement.repository.BusTypeRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.RouteStationRepository;
import giang.com.BusManagement.repository.StationRepository;
import giang.com.BusManagement.repository.TripRepository;
import giang.com.BusManagement.repository.UserRepository;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * LD-12 (chủ dự án duyệt 2026-12-25) — job 10 giây chọn xe cho CẢ VÒNG đi và về, cùng luật với màn Đề xuất và job đêm
 * ({@link LoopChooser}). Trước đó nó tìm xe cho một lượt đi: lịch thường lệ phủ 45 ngày thì xe nào ở bến nhà cũng có
 * chuyến kế tiếp đi từ bến nhà, nên 53/53 khung đầy vé trên bản sao DB thật không có xe.
 *
 * <p>Bối cảnh: cặp "Bến nhà" ↔ "Bến xa", 100 km, 2 giờ, xe 22 chỗ. Khung nóng là 06:00 hoặc 18:00 sau 5 ngày, bán 40/40.
 * Chuyến thêm chạy sau giờ khung 30 phút, lượt đi kèm chạy đúng giờ khung của chiều ngược.
 */
@SpringBootTest
@Transactional
class TripServiceScanLoopTest {

    private static final BigDecimal PRICE = new BigDecimal("100000");
    private static final BigDecimal BACK_PRICE = new BigDecimal("90000");

    @Autowired private TripService tripService;
    @Autowired private TripRepository tripRepository;
    @Autowired private BusRepository busRepository;
    @Autowired private BusTypeRepository busTypeRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStationRepository routeStationRepository;
    @Autowired private StationRepository stationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private EntityManager em;

    private final LocalDate day = LocalDate.now().plusDays(5);
    private Station home;
    private Station far;
    private BusType type;
    private Route out;
    private Route back;
    private Bus bus;
    private Driver driver;

    @BeforeEach
    void setUp() {
        home = station("Bến nhà SL");
        far = station("Bến xa SL");
        type = new BusType();
        type.setTypeName("SL 22 " + System.nanoTime());
        type.setCapacity(22);
        type = busTypeRepository.save(type);
        out = route(home, far, 120);
        back = route(far, home, 120);
        bus = bus("SL-A");
        driver = driver("sl-1");
    }

    /**
     * Đúng tình huống A1: xe đang ở bến nhà, chuyến kế tiếp (18:00 cùng ngày) cũng đi từ bến nhà. Một lượt đi thì xe bị
     * loại; cả vòng thì chạy được: 06:30 đi, 12:00 về, 14:00 tới nơi. Hai lượt chờ duyệt, nối thành vòng của job 10 giây,
     * cùng xe, cùng tài xế, số ghế theo xe, gốc và giá của lượt về là của chuyến chính khung 12:00.
     */
    @Test
    void aBusWhoseNextTripLeavesHome_getsTheExtraAndItsReturn_asOnePendingLoop() {
        Trip main = hotTrip(out, day.atTime(6, 0));
        Trip mainBack = trip(back, day.atTime(12, 0), null, null);
        mainBack.setPrice(BACK_PRICE);
        tripRepository.save(mainBack);
        tripRepository.save(trip(out, day.atTime(18, 0), bus, driver));
        assertNull(tripService.selectBestAvailableBus(LoopChooser.candidate(out, day.atTime(6, 30)), day.atTime(6, 30),
                day.atTime(8, 30), null), "tiền đề: một lượt đi thì không xe nào vừa chuỗi vị trí");

        tripService.scanAndSuggestExtraTrips();
        flushAndClear();

        List<Trip> legs = pendingExtras();
        assertEquals(2, legs.size(), "chuyến thêm và lượt về");
        Trip extra = legs.get(0);
        Trip companion = legs.get(1);
        assertEquals(day.atTime(6, 30), extra.getDepartureTime(), "chuyến thêm vẫn sau giờ khung 30 phút");
        assertEquals(main.getId(), extra.getOriginalTrip().getId());
        assertEquals(back.getId(), companion.getRoute().getId());
        assertEquals(day.atTime(12, 0), companion.getDepartureTime(), "về bằng khung sớm nhất còn kịp");
        assertEquals(day.atTime(14, 0), companion.getArrivalTimeExpected());
        assertEquals(mainBack.getId(), companion.getOriginalTrip().getId(), "gốc là chuyến chính của khung chiều về");
        assertEquals(0, BACK_PRICE.compareTo(companion.getPrice()), "bán đúng giá của khung chiều về");
        for (Trip leg : legs) {
            assertEquals(bus.getId(), leg.getBus().getId(), "cả vòng một xe");
            assertEquals(driver.getUserId(), leg.getDriver().getUserId(), "cả vòng một tài xế");
            assertEquals(22, leg.getTotalSeats(), "số ghế theo xe");
            assertTrue(leg.isExtraTrip());
            assertEquals(extra.getId(), leg.getForecastLoopId(), "nối bằng id của chuyến thêm");
            assertTrue(leg.isScanLoop());
            assertFalse(leg.isHeldForecastLoop());
            assertEquals("vòng theo vé bán #" + extra.getId(), leg.getLoopLabel());
        }

        tripService.scanAndSuggestExtraTrips();
        assertEquals(2, pendingExtras().size(), "khung đã có vòng chờ duyệt: quét lại không tạo thêm");
    }

    /**
     * Chuyến kế tiếp của xe đi lúc 12:00, trước khi vòng nào về kịp: không ép. Chuyến thêm vẫn được đề xuất, không xe,
     * không thuộc vòng nào — Admin chọn tay như trước.
     */
    @Test
    void whenNoRoundTripFits_theExtraIsProposedAlone_withoutABus() {
        hotTrip(out, day.atTime(6, 0));
        tripRepository.save(trip(out, day.atTime(12, 0), bus, driver));

        tripService.scanAndSuggestExtraTrips();
        flushAndClear();

        List<Trip> legs = pendingExtras();
        assertEquals(1, legs.size());
        assertNull(legs.get(0).getBus());
        assertNull(legs.get(0).getForecastLoopId());
        assertNull(legs.get(0).getLoopLabel());
        assertEquals(40, legs.get(0).getTotalSeats(), "chưa có xe: số ghế tạm của chuyến gốc");
    }

    /**
     * Khung nóng đi từ bến xa, xe đứng ở bến nhà: đưa xe tới trước bằng khung muộn nhất còn kịp (12:00, tới 14:00), rồi
     * chạy chuyến thêm 18:30. Id vòng vẫn là id của chuyến thêm, không phải của lượt chạy trước.
     */
    @Test
    void aHotSlotFromTheFarEnd_bringsTheBusThereFirst() {
        hotTrip(back, day.atTime(18, 0));

        tripService.scanAndSuggestExtraTrips();
        flushAndClear();

        List<Trip> legs = pendingExtras();
        assertEquals(2, legs.size());
        Trip bring = legs.get(0);
        Trip extra = legs.get(1);
        assertEquals(out.getId(), bring.getRoute().getId());
        assertEquals(day.atTime(12, 0), bring.getDepartureTime());
        assertEquals(back.getId(), extra.getRoute().getId());
        assertEquals(day.atTime(18, 30), extra.getDepartureTime());
        assertEquals(extra.getId(), bring.getForecastLoopId());
        assertEquals(extra.getId(), extra.getForecastLoopId());
        assertEquals(bus.getId(), bring.getBus().getId());
        assertEquals(bus.getId(), extra.getBus().getId());
        assertNull(bring.getOriginalTrip(), "khung 12:00 chưa có chuyến chính");
        assertEquals(0, PRICE.compareTo(bring.getPrice()), "nên lấy giá của chuyến thêm");
    }

    /** Xe và người đang đứng sẵn ở bến xa: chuyến thêm đưa họ về bến nhà, không cần lượt đi kèm — như trước LD-12. */
    @Test
    void aBusAlreadyAtTheFarEnd_takesTheExtraHome_withoutACompanionLeg() {
        tripRepository.save(trip(out, day.minusDays(1).atTime(18, 0), bus, driver));
        hotTrip(back, day.atTime(6, 0));

        tripService.scanAndSuggestExtraTrips();
        flushAndClear();

        List<Trip> legs = pendingExtras();
        assertEquals(1, legs.size());
        assertEquals(bus.getId(), legs.get(0).getBus().getId());
        assertEquals(driver.getUserId(), legs.get(0).getDriver().getUserId());
        assertNull(legs.get(0).getForecastLoopId());
    }

    /** Hai khung nóng cùng lúc, một xe: vòng đầu giữ xe tới khi về, khung kia không được gán trùng xe đó. */
    @Test
    void twoHotSlotsInOneScan_neverShareTheOnlyBus() {
        hotTrip(out, day.atTime(6, 0));
        hotTrip(out, day.atTime(12, 0));

        tripService.scanAndSuggestExtraTrips();
        flushAndClear();

        List<Trip> withBus = pendingExtras().stream().filter(t -> t.getBus() != null).toList();
        List<Trip> withoutBus = pendingExtras().stream().filter(t -> t.getBus() == null).toList();
        assertEquals(2, withBus.size(), "một vòng hai lượt");
        assertEquals(withBus.get(0).getForecastLoopId(), withBus.get(1).getForecastLoopId());
        assertEquals(1, withoutBus.size(), "khung còn lại chờ phân công tay");
    }

    /**
     * Vòng 06:30 đi – 12:00 về đã đưa xe về bến nhà lúc 14:00. Khung 18:00 của chiều về cũng nóng thì không được coi xe
     * còn đứng ở bến xa: lượt đi kèm cũng được giữ chỗ trong lượt quét, không chỉ chuyến thêm.
     */
    @Test
    void theReturnLeg_isAlsoCounted_soALaterSlotDoesNotFindTheBusStillFarAway() {
        hotTrip(out, day.atTime(6, 0));
        hotTrip(back, day.atTime(18, 0));

        tripService.scanAndSuggestExtraTrips();
        flushAndClear();

        List<Trip> withBus = pendingExtras().stream().filter(t -> t.getBus() != null).toList();
        assertEquals(2, withBus.size(), "một xe chỉ chạy được một vòng");
        assertEquals(withBus.get(0).getForecastLoopId(), withBus.get(1).getForecastLoopId());
    }

    /**
     * Chiều ngược lại: vòng 12:00 đi – 18:30 về đã đưa xe về bến nhà lúc 20:30. Khung 06:00 sáng hôm sau từ bến xa không
     * được coi xe còn ngủ ở bến xa: chuyến thêm cũng được giữ chỗ trong lượt quét, không chỉ lượt đi kèm.
     */
    @Test
    void theExtraItself_isAlsoCounted_soTheNextMorningDoesNotFindTheBusStillFarAway() {
        hotTrip(back, day.atTime(18, 0));
        hotTrip(back, day.plusDays(1).atTime(6, 0));

        tripService.scanAndSuggestExtraTrips();
        flushAndClear();

        List<Trip> withBus = pendingExtras().stream().filter(t -> t.getBus() != null).toList();
        assertEquals(2, withBus.size(), "một xe chỉ chạy được một vòng");
        assertEquals(withBus.get(0).getForecastLoopId(), withBus.get(1).getForecastLoopId());
    }

    /** Km cả vòng chạm mốc 90% bảo trì thì không được chọn: luật bảo trì xét cả vòng, không chỉ chuyến thêm. */
    @Test
    void theMaintenanceLimit_countsBothLegs() {
        bus.setOdometer(1000.0);
        bus.setLastMaintenanceOdometer(1000.0);
        bus.setMaintenanceThreshold(210.0); // mốc 90% là 189 km: đủ một lượt 100 km, không đủ cả vòng 200 km
        busRepository.save(bus);
        hotTrip(out, day.atTime(6, 0));

        tripService.scanAndSuggestExtraTrips();
        flushAndClear();

        assertEquals(1, pendingExtras().size());
        assertNull(pendingExtras().get(0).getBus());
    }

    /** Tuyến trên 8 giờ cần hai tài xế, ngoài phạm vi của vòng một tài xế (QĐ-27): phân công một lượt như trước. */
    @Test
    void aRouteOverEightHours_keepsTheOneWayAssignment_withACoDriver() {
        Route longOut = route(home, station("Bến rất xa SL"), 600);
        Route longBack = route(longOut.getDestinationStation(), home, 600);
        assertNotNull(longBack);
        driver("sl-2");
        driver("sl-3");
        hotTrip(longOut, day.atTime(6, 0));

        tripService.scanAndSuggestExtraTrips();
        flushAndClear();

        List<Trip> legs = pendingExtras();
        assertEquals(1, legs.size());
        assertNotNull(legs.get(0).getBus());
        assertEquals(1, legs.get(0).getCoDrivers().size());
        assertNotNull(legs.get(0).getAssistant());
        assertNull(legs.get(0).getForecastLoopId());
    }

    // =====================================================================
    // Vòng đời: mọi luật "cả vòng" của vòng dự báo áp cho vòng này
    // =====================================================================

    /** Xác nhận một lượt là mở bán cả vòng; ghế của chuyến thêm góp vào khung nên job không đề xuất tiếp. */
    @Test
    void confirmingOneLeg_opensBothForSale_andTheSlotIsNoLongerHot() {
        hotTrip(out, day.atTime(6, 0));
        tripService.scanAndSuggestExtraTrips();
        flushAndClear();
        List<Trip> legs = pendingExtras();

        tripService.confirmAutoAssignedTrip(legs.get(1).getId());
        flushAndClear();

        assertTrue(pendingExtras().isEmpty());
        for (Trip leg : legs) {
            Trip after = tripRepository.findById(leg.getId()).orElseThrow();
            assertEquals(TripStatus.ACTIVE, after.getStatus());
            assertNotNull(after.getSaleOpenedAt());
        }
        tripService.scanAndSuggestExtraTrips();
        assertTrue(pendingExtras().isEmpty(), "40/62 = 65%");
    }

    /**
     * Từ chối một lượt là từ chối cả vòng, không để xe kẹt ở lượt còn lại; khung vẫn đầy nên job được đề xuất lại một
     * vòng mới (TC_AI_009, như chuyến tăng cường một lượt).
     */
    @Test
    void rejectingOneLeg_cancelsBoth_andTheJobMayProposeAgain() {
        hotTrip(out, day.atTime(6, 0));
        tripService.scanAndSuggestExtraTrips();
        flushAndClear();
        List<Trip> legs = pendingExtras();

        tripService.rejectTrip(legs.get(0).getId());
        flushAndClear();

        for (Trip leg : legs) {
            assertEquals(TripStatus.CANCELLED, tripRepository.findById(leg.getId()).orElseThrow().getStatus());
        }
        tripService.scanAndSuggestExtraTrips();
        flushAndClear();
        assertEquals(2, pendingExtras().size());
        assertFalse(pendingExtras().get(0).getForecastLoopId().equals(legs.get(0).getForecastLoopId()));
    }

    /** Vòng chờ duyệt khoá kíp và giờ ở form Sửa; câu nhắc chỉ đúng cách đổi kíp của vòng này (Xóa thì job lập lại y hệt). */
    @Test
    void aPendingScanLoop_isLockedInTheEditForm_andSaysHowToChangeTheCrew() {
        hotTrip(out, day.atTime(6, 0));
        tripService.scanAndSuggestExtraTrips();
        flushAndClear();
        Trip leg = pendingExtras().get(0);

        assertTrue(tripService.crewLockReason(leg).contains("vòng theo vé bán #" + leg.getForecastLoopId()));
        assertTrue(tripService.crewLockReason(leg).contains("Xác nhận cả vòng"));
        assertNotNull(tripService.routeTimeLockReason(leg));
        assertNotNull(tripService.loopStatusRefusalReason(leg, TripStatus.ACTIVE));
    }

    /**
     * Không ai duyệt tới lúc lượt đầu khởi hành: job đêm hủy cả vòng, kể cả lượt chưa tới giờ — không để Admin duyệt
     * được một chuyến mà xe không có mặt. Lượt kia tới lượt mình thì không bị đếm lần hai.
     */
    @Test
    void whenTheFirstLegExpires_theWholeScanLoopIsCancelled_onceOnly() {
        hotTrip(out, day.atTime(6, 0));
        tripService.scanAndSuggestExtraTrips();
        flushAndClear();
        List<Trip> legs = pendingExtras();

        assertEquals(2, tripService.cancelExpiredPending(legs.get(0).getId()));
        assertEquals(0, tripService.cancelExpiredPending(legs.get(1).getId()));
        flushAndClear();
        for (Trip leg : legs) {
            assertEquals(TripStatus.CANCELLED, tripRepository.findById(leg.getId()).orElseThrow().getStatus());
        }
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    /** Các chuyến tăng cường chờ duyệt của test, theo giờ khởi hành. */
    private List<Trip> pendingExtras() {
        return tripRepository.findAll().stream()
                .filter(t -> t.isExtraTrip() && t.getStatus() == TripStatus.PENDING_APPROVAL)
                .sorted(java.util.Comparator.comparing(Trip::getDepartureTime))
                .toList();
    }

    /** Chuyến chính bán hết 40/40, mở bán 3 ngày; xe và người của nó không quan trọng nên để trống. */
    private Trip hotTrip(Route route, LocalDateTime departure) {
        Trip t = trip(route, departure, null, null);
        t.setTicketsSold(40);
        return tripRepository.save(t);
    }

    private Trip trip(Route route, LocalDateTime departure, Bus bus, Driver driver) {
        Trip t = new Trip();
        t.setRoute(route);
        t.setBus(bus);
        t.setDriver(driver);
        t.setDepartureTime(departure);
        t.setArrivalTimeExpected(departure.plusMinutes(route.getEstimatedDuration()));
        t.setTotalSeats(40);
        t.setPrice(PRICE);
        t.setStatus(TripStatus.ACTIVE);
        t.setSaleOpenedAt(LocalDateTime.now().minusDays(3));
        return t;
    }

    private Station station(String name) {
        Station s = new Station();
        s.setStationName(name + " " + System.nanoTime());
        return stationRepository.save(s);
    }

    private Route route(Station from, Station to, int minutes) {
        Route r = new Route();
        r.setDistanceKm(100.0);
        r.setEstimatedDuration(minutes);
        r.setSuitableBusType(type);
        Route saved = routeRepository.save(r);
        stop(saved, from, 1);
        stop(saved, to, 2);
        em.flush();
        em.refresh(saved);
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

    private Driver driver(String username) {
        User user = new User();
        user.setUsername(username);
        user.setFullName("Driver " + username);
        user.setPassword("x");
        user.setRole(Role.ROLE_DRIVER);
        Driver d = new Driver();
        d.setUser(user);
        d.setLicenseNumber("LIC-" + username);
        d.setExperienceYears(5);
        d.setTotalDrivingHours24h(0.0);
        d.setIsActive(true);
        d.setLicenseExpiryDate(LocalDate.now().plusYears(1));
        d.setHomeStation(home);
        user.setDriver(d);
        return userRepository.save(user).getDriver();
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }
}
