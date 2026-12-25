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
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * LD-13 — mỗi người nghỉ ít nhất 2 ngày một tháng: cổng lưu từ chối, ô chọn không mời, máy không chọn. Cách đếm ngày
 * nghỉ nằm ở RestDayRuleTest; ở đây là mọi cửa có hỏi đúng luật đó không.
 *
 * <p>Bối cảnh: người "bận" lái một lượt đi–về mỗi ngày của tháng, trừ hai ngày cuối tháng, tức vừa đủ 2 ngày nghỉ. Người "rảnh"
 * chưa có chuyến nào. Cả hai cùng bến nhà.
 */
@SpringBootTest
@Transactional
class TripServiceRestDayTest {

    @Autowired private TripService tripService;
    @Autowired private TripRepository tripRepository;
    @Autowired private BusRepository busRepository;
    @Autowired private BusTypeRepository busTypeRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStationRepository routeStationRepository;
    @Autowired private StationRepository stationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private EntityManager em;

    /** Hai tháng nữa: xa hôm nay, nên mốc 72 giờ và giờ nền của hôm nay không chen vào, dù chạy test ngày nào. */
    private final YearMonth month = YearMonth.now().plusMonths(2);
    private final int length = month.lengthOfMonth();
    private Station home;
    private Station far;
    private BusType type;
    private Route out;
    private Route back;
    private Bus bus;
    private Driver busy;
    private Driver idle;

    @BeforeEach
    void setUp() {
        home = station("Bến nhà NN");
        far = station("Bến xa NN");
        type = new BusType();
        type.setTypeName("NN 22 " + System.nanoTime());
        type.setCapacity(22);
        type = busTypeRepository.save(type);
        out = route(home, far, 120);
        back = route(far, home, 120);
        bus = bus("NN-A");
        busy = driver("nn-busy");
        idle = driver("nn-idle");
    }

    private LocalDate freeDay() {
        return month.atDay(length - 1);
    }

    // =====================================================================
    // Cổng lưu
    // =====================================================================

    /** Đủ mọi vai: lái chính, lái phụ, phụ xe đều cần ngày nghỉ (trần 8 giờ thì phụ xe được miễn). */
    @Test
    void theGateRefusesATripThatTakesAwayOneOfTheTwoRestDays_inEveryRole() {
        worksEveryDay(busy, 1, length - 2);
        Trip asDriver = trip(out, freeDay().atTime(6, 0), bus, busy);
        Trip asAssistant = trip(out, freeDay().atTime(6, 0), bus, idle);
        asAssistant.setAssistant(busy);
        Trip asCoDriver = trip(out, freeDay().atTime(6, 0), bus, idle);
        asCoDriver.getCoDrivers().add(busy);

        assertFalse(tripService.validateStaffForTripDryRun(asDriver, null).isValid());
        assertFalse(tripService.validateStaffForTripDryRun(asAssistant, null).isValid());
        assertFalse(tripService.validateStaffForTripDryRun(asCoDriver, null).isValid());
        assertTrue(tripService.validateStaffForTripDryRun(trip(out, freeDay().atTime(6, 0), bus, idle), null).isValid());
        assertThrows(IllegalArgumentException.class, () -> tripService.createManualTrip(asDriver));
    }

    /** Ngày đã có việc thì chuyến thứ hai không lấy đi ngày nghỉ nào. */
    @Test
    void theGateAllowsASecondTripOnADayAlreadyWorked() {
        worksEveryDay(busy, 1, length - 2);
        assertTrue(tripService.validateStaffForTripDryRun(trip(out, month.atDay(3).atTime(18, 0), bus, busy), null).isValid());
    }

    /**
     * Lịch xếp từ trước khi có luật: người này làm cả tháng. Sửa giá mà giữ người thì vẫn lưu được; dời chuyến sang ngày
     * khác, hay đưa người khác cũng hết ngày nghỉ vào, thì bị từ chối.
     */
    @Test
    void aTripFromBeforeTheRule_canStillBeEdited_whileItsCrewAndDaysStay() {
        worksEveryDay(busy, 1, length - 1);
        Trip old = tripRepository.save(trip(out, month.atDay(length).atTime(6, 0), bus, busy));
        flushAndClear();

        Trip trip = tripRepository.findById(old.getId()).orElseThrow();
        TripService.EditBaseline before = TripService.EditBaseline.of(trip);
        trip.setPrice(new BigDecimal("150000"));
        tripService.updateManualTrip(trip, before);
        assertNull(tripService.saveRefusal(trip), "câu hỏi trước khi lưu trả lời giống lúc lưu");

        Trip fresh = trip(out, month.atDay(length).atTime(6, 0), bus, busy);
        assertFalse(tripService.validateStaffForTripDryRun(fresh, old.getId()).isValid(), "gán mới thì vẫn bị từ chối");
    }

    /** Dời một chuyến sang ngày nghỉ của chính người đó là lấy đi một ngày nghỉ: không được miễn. */
    @Test
    void movingATripOntoARestDay_isRefused_whenNoneIsLeft() {
        worksEveryDay(busy, 1, length - 2);
        tripRepository.save(trip(out, month.atDay(3).atTime(18, 0), bus, busy)); // ngày 3 vẫn là ngày làm khi chuyến kia dời đi
        Trip moved = tripRepository.save(trip(back, month.atDay(3).atTime(21, 0), bus, busy));
        flushAndClear();

        Trip trip = tripRepository.findById(moved.getId()).orElseThrow();
        TripService.EditBaseline before = TripService.EditBaseline.of(trip);
        trip.setDepartureTime(freeDay().atTime(6, 0));
        trip.setArrivalTimeExpected(freeDay().atTime(8, 0));
        assertThrows(IllegalArgumentException.class, () -> tripService.updateManualTrip(trip, before));
    }

    // =====================================================================
    // Ô chọn tay và bộ chọn của máy
    // =====================================================================

    /** Bốn ô chọn (form Tạo, màn Duyệt; tài xế, phụ xe): không mời người mà cổng sẽ từ chối, và chỉ trong ngày đó. */
    @Test
    void theDropdownsDoNotOfferSomeoneTheGateWouldRefuse() {
        worksEveryDay(busy, 1, length - 2);
        Trip onFreeDay = tripRepository.save(trip(out, freeDay().atTime(18, 0), null, null));
        Trip onWorkedDay = tripRepository.save(trip(out, month.atDay(3).atTime(18, 0), null, null));
        flushAndClear();

        for (List<Driver> offered : List.of(tripService.getAvailableDriversForTrip(onFreeDay.getId()),
                tripService.getAvailableAssistantsForTrip(onFreeDay.getId()),
                tripService.getAvailableDriversForTimeRange(freeDay().atTime(18, 0), freeDay().atTime(20, 0)),
                tripService.getAvailableAssistantsForTimeRange(freeDay().atTime(18, 0), freeDay().atTime(20, 0)))) {
            assertFalse(offered.contains(busy));
            assertTrue(offered.contains(idle));
        }
        for (List<Driver> offered : List.of(tripService.getAvailableDriversForTrip(onWorkedDay.getId()),
                tripService.getAvailableAssistantsForTrip(onWorkedDay.getId()),
                tripService.getAvailableDriversForTimeRange(month.atDay(3).atTime(18, 0), month.atDay(3).atTime(20, 0)),
                tripService.getAvailableAssistantsForTimeRange(month.atDay(3).atTime(18, 0), month.atDay(3).atTime(20, 0)))) {
            assertTrue(offered.contains(busy), "ngày đã có việc: vẫn được mời");
        }
    }

    /** Máy bỏ qua người hết ngày nghỉ; hỏi qua context hay hỏi thẳng DB, câu trả lời như nhau ở mọi ngày trong tháng. */
    @Test
    void theMachinePassesOver_whoeverHasNoRestDayToSpare_withAndWithoutTheContext() {
        worksEveryDay(busy, 1, length - 2);
        idle.setIsActive(false);
        flushAndClear();
        AvailabilityContext ctx = tripService.buildAvailabilityContext(month.atDay(1).atStartOfDay(),
                month.plusMonths(1).atDay(1).atStartOfDay());

        for (int day = 1; day <= length; day++) {
            LocalDateTime departure = month.atDay(day).atTime(18, 0);
            Driver fromContext = pick(departure, ctx);
            assertEquals(pick(departure, null), fromContext, "ngày " + day);
            assertEquals(day <= length - 2 ? busy : null, fromContext, "ngày " + day);
        }
    }

    /** Bằng giờ lái thì người đã làm ít ngày hơn được chọn, dù đứng sau trong danh sách: ngày nghỉ được chia xoay vòng. */
    @Test
    void whenDrivingHoursAreEqual_thePersonWithFewerWorkedDaysIsChosen() {
        dayTrip(1, busy);
        flushAndClear();
        assertTrue(busy.getUserId() < idle.getUserId(), "tiền đề: người bận đứng trước trong danh sách");

        assertEquals(idle, pick(month.atDay(2).atTime(6, 0), null));
        assertEquals(idle, pick(month.atDay(2).atTime(6, 0), tripService.buildAvailabilityContext(
                month.atDay(1).atStartOfDay(), month.atDay(3).atStartOfDay())));
        assertEquals(idle, tripService.getAvailableDriversForTimeRange(month.atDay(2).atTime(6, 0),
                month.atDay(2).atTime(8, 0)).get(0), "ô chọn cũng xếp người đó lên đầu");
    }

    /** Phụ xe là người hôm đó đã có việc, để người đang nghỉ được nghỉ tiếp; tài xế thì vẫn là người ít giờ lái hơn. */
    @Test
    void theAssistantIsSomeoneAlreadyWorkingThatDay_soNobodyElseLosesARestDay() {
        dayTrip(2, busy);
        flushAndClear();
        LocalDateTime evening = month.atDay(2).atTime(18, 0);

        for (AvailabilityContext ctx : java.util.Arrays.asList(null, tripService.buildAvailabilityContext(
                month.atDay(1).atStartOfDay(), month.atDay(3).atStartOfDay()))) {
            assertEquals(busy, tripService.selectBestAvailableDriver(evening, evening.plusHours(2), 2.0, 1, List.of(), true, ctx, null));
            assertEquals(idle, pick(evening, ctx));
        }
    }

    /** Giữ xe ở bến xa từ ngày 10 tới ngày 14: các ngày chờ là ngày làm, cả khi vòng đã lưu lẫn khi mới giữ chỗ. */
    @Test
    void theWaitingDaysOfAHeldLoop_countAsWorked() {
        Trip go = trip(out, month.atDay(10).atTime(6, 0), bus, busy);
        Trip comeBack = trip(back, month.atDay(14).atTime(6, 0), bus, busy);
        AvailabilityContext ctx = tripService.buildAvailabilityContext(month.atDay(1).atStartOfDay(),
                month.plusMonths(1).atDay(1).atStartOfDay());
        ctx.reserveLoop(List.of(go, comeBack));
        assertEquals(5, giang.com.BusManagement.domain.RestDayRule.workedDays(ctx.shiftsOfPerson(busy.getUserId())).size());

        go = tripRepository.save(go);
        go.setForecastLoopId(go.getId());
        comeBack.setForecastLoopId(go.getId());
        tripRepository.save(comeBack);
        flushAndClear();
        Map<Long, Set<LocalDate>> worked = tripService.workedDaysByPerson(month, 1);
        assertEquals(Set.of(month.atDay(10), month.atDay(11), month.atDay(12), month.atDay(13), month.atDay(14)),
                worked.get(busy.getUserId()));
    }

    // =====================================================================
    // Dựng dữ liệu
    // =====================================================================

    /** Không kèm tuyến thì luật vị trí không xét, chỉ còn các luật của người (bằng lái, giờ lái, trùng giờ, ngày nghỉ). */
    private Driver pick(LocalDateTime departure, AvailabilityContext ctx) {
        return tripService.selectBestAvailableDriver(departure, departure.plusHours(2), 2.0, 1, List.of(), false, ctx, null);
    }

    /** Một lượt đi–về trong ngày: 06:00 đi, 12:00 về; người này lái chính cả hai. */
    private List<Trip> dayTrip(int day, Driver person) {
        return List.of(tripRepository.save(trip(out, month.atDay(day).atTime(6, 0), bus, person)),
                tripRepository.save(trip(back, month.atDay(day).atTime(12, 0), bus, person)));
    }

    private void worksEveryDay(Driver person, int firstDay, int lastDay) {
        for (int day = firstDay; day <= lastDay; day++) {
            dayTrip(day, person);
        }
    }

    private Trip trip(Route route, LocalDateTime departure, Bus bus, Driver driver) {
        Trip t = new Trip();
        t.setRoute(route);
        t.setBus(bus);
        t.setDriver(driver);
        t.setDepartureTime(departure);
        t.setArrivalTimeExpected(departure.plusMinutes(route.getEstimatedDuration()));
        t.setTotalSeats(22);
        t.setPrice(new BigDecimal("100000"));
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
