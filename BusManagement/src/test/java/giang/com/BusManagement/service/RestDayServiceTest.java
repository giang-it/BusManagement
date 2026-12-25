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
import giang.com.BusManagement.dto.DriverRecommendationDto;
import giang.com.BusManagement.dto.DriverRecommendationViewDto;
import giang.com.BusManagement.dto.RestDayShareDto;
import giang.com.BusManagement.dto.RestDayViewDto;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * LD-13 — bảng ngày nghỉ (đề cương I.3.b), nút "Chia lại ngày nghỉ", và màn Đề xuất tài xế khả dụng.
 *
 * <p>Bối cảnh: người "bận" lái một lượt đi–về mỗi ngày của tháng (0 ngày nghỉ, như lịch thật tháng 1/2027). Người "rảnh"
 * chưa có chuyến nào. Cả hai cùng bến nhà.
 */
@SpringBootTest
@Transactional
class RestDayServiceTest {

    @Autowired private RestDayService restDayService;
    @Autowired private DriverRecommendationService driverRecommendationService;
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

    /** Bấm nút mười ngày trước đầu tháng: mọi chuyến của tháng đều xa hơn 72 giờ. */
    private LocalDateTime tenDaysBefore() {
        return month.atDay(1).minusDays(10).atTime(9, 0);
    }

    private RestDayShareDto share(LocalDateTime now) {
        RestDayShareDto result = restDayService.shareRestDays(now, month.atEndOfMonth());
        flushAndClear();
        return result;
    }

    private int restDaysOf(Driver person) {
        RestDayViewDto view = restDayService.overview(month.atDay(1), month.atEndOfMonth());
        return view.getRows().stream().filter(row -> row.getUserId().equals(person.getUserId())).findFirst().orElseThrow()
                .getRestDays().get(0);
    }

    /** Mỗi người đang hoạt động một dòng, ít ngày nghỉ nhất trước; người đã nghỉ việc không có trong bảng. */
    @Test
    void theTableListsActivePeople_fewestRestDaysFirst() {
        worksEveryDay(busy, 1, length - 1);
        Driver gone = driver("nn-gone");
        gone.setIsActive(false);
        flushAndClear();

        RestDayViewDto view = restDayService.overview(month.atDay(15), month.plusMonths(1).atDay(1));

        assertEquals(List.of(month, month.plusMonths(1)), view.getMonths());
        assertEquals(List.of(busy.getUserId(), idle.getUserId()), view.getRows().stream().map(RestDayViewDto.Row::getUserId).toList());
        assertEquals(List.of(1, month.plusMonths(1).lengthOfMonth()), view.getRows().get(0).getRestDays());
        assertEquals(1, view.shortCount(0));
        assertEquals(0, view.shortCount(1));
    }

    /** Hai lượt đi–về sang người rảnh, cả lượt đi lẫn lượt về; xe, giờ và vé của mọi chuyến giữ nguyên. */
    @Test
    void whoeverIsShort_handsOverWholeRoundTrips_andNothingElseChanges() {
        worksEveryDay(busy, 1, length);
        tripRepository.findAll().forEach(trip -> trip.setTicketsSold(7));
        flushAndClear();

        RestDayShareDto result = share(tenDaysBefore());

        assertEquals(1, result.getShortBefore());
        assertEquals(List.of(), result.getStillShort());
        assertEquals(4, result.getChangedTrips(), "hai ngày, mỗi ngày hai chuyến");
        assertEquals(2, restDaysOf(busy));
        assertEquals(length - 2, restDaysOf(idle));
        for (Trip trip : tripRepository.findAll()) {
            assertEquals(bus, trip.getBus());
            assertEquals(7, trip.getTicketsSold());
            assertEquals(TripStatus.ACTIVE, trip.getStatus());
            assertEquals(trip.getRoute().getDepartureStation().getId(),
                    tripService.personStationAt(trip.getDriver(), trip.getDepartureTime(), null), "người đứng đúng bến");
        }
        assertEquals(0, share(tenDaysBefore()).getShortBefore(), "bấm lần nữa: không còn gì để đổi");
    }

    /** Người thay giữ đúng vai: phụ xe thay phụ xe, tài xế vẫn là người cũ. */
    @Test
    void aStandInTakesTheSameRole() {
        Driver wheel = driver("nn-wheel");
        Driver wheel2 = driver("nn-wheel2");
        for (int day = 1; day <= length; day++) {
            for (Trip trip : dayTrip(day, day % 2 == 0 ? wheel : wheel2)) {
                trip.setAssistant(busy);
            }
        }
        flushAndClear();

        assertEquals(List.of(), share(tenDaysBefore()).getStillShort());

        assertEquals(2, restDaysOf(busy));
        for (Trip trip : tripRepository.findAll()) {
            assertEquals(trip.getDepartureTime().getDayOfMonth() % 2 == 0 ? wheel : wheel2, trip.getDriver());
        }
    }

    /** Không ai thay được (bằng lái hết hạn): giữ nguyên lịch và nêu tên, không đổi nửa chừng. */
    @Test
    void whenNobodyCanStandIn_thePersonIsNamed_andNothingChanges() {
        worksEveryDay(busy, 1, length);
        idle.setLicenseExpiryDate(LocalDate.now());
        flushAndClear();

        RestDayShareDto result = share(tenDaysBefore());

        assertEquals(1, result.getStillShort().size());
        assertTrue(result.getStillShort().get(0).startsWith(busy.getUser().getFullName()));
        assertEquals(0, result.getChangedTrips());
        assertTrue(tripRepository.findAll().stream().allMatch(trip -> trip.getDriver().equals(busy)));
    }

    /** Người thay cũng phải giữ đủ 2 ngày nghỉ của chính mình: ai chỉ còn đúng 2 ngày thì không được chọn để nhường việc. */
    @Test
    void someoneWithOnlyTwoRestDaysLeft_isNeverTheStandIn() {
        worksEveryDay(busy, 1, length);
        Bus other = bus("NN-B");
        for (int day = 1; day <= length; day++) {
            if (day != 4 && day != 9) {
                tripRepository.save(trip(out, month.atDay(day).atTime(6, 0), other, idle));
                tripRepository.save(trip(back, month.atDay(day).atTime(12, 0), other, idle));
            }
        }
        flushAndClear();

        RestDayShareDto result = share(tenDaysBefore());

        assertEquals(1, result.getStillShort().size());
        assertEquals(0, restDaysOf(busy));
        assertEquals(2, restDaysOf(idle));
    }

    /**
     * Ba loại chuyến giữ nguyên người: trong 72 giờ tới (ngày 1–4), tăng cường (5–10), chờ duyệt (từ 11). Chỉ hai ngày cuối
     * tháng nhường được — để ở cuối vì nút luôn thử ngày sớm nhất trước.
     */
    @Test
    void nearTrips_extrasAndPendingTrips_keepTheirCrew() {
        for (int day = 1; day <= length; day++) {
            for (Trip trip : dayTrip(day, busy)) {
                trip.setExtraTrip(day >= 5 && day <= 10);
                trip.setStatus(day >= 11 && day <= length - 2 ? TripStatus.PENDING_APPROVAL : TripStatus.ACTIVE);
            }
        }
        flushAndClear();

        RestDayShareDto result = share(month.atDay(2).atTime(5, 0)); // 72 giờ sau là 05:00 ngày 5

        assertEquals(List.of(), result.getStillShort());
        assertEquals(List.of(length - 1, length - 1, length, length), tripRepository.findAll().stream().filter(trip -> trip.getDriver().equals(idle))
                .map(trip -> trip.getDepartureTime().getDayOfMonth()).sorted().toList());
    }

    /** Hai ngày liền không ai thay trọn, nhưng hai ngày rời thì được: vẫn đủ 2 ngày nghỉ. */
    @Test
    void whenNoTwoDaysInARowAreCovered_twoSeparateDaysStillWork() {
        worksEveryDay(busy, 1, length);
        Bus other = bus("NN-B");
        for (int day = 1; day <= length; day++) { // người rảnh chỉ rảnh ngày 4 và ngày 9
            if (day != 4 && day != 9 && day <= length - 2) {
                tripRepository.save(trip(out, month.atDay(day).atTime(6, 0), other, idle));
                tripRepository.save(trip(back, month.atDay(day).atTime(12, 0), other, idle));
            }
        }
        flushAndClear();
        assertEquals(4, restDaysOf(idle));

        assertEquals(List.of(), share(tenDaysBefore()).getStillShort());

        assertEquals(2, restDaysOf(busy));
        assertEquals(2, restDaysOf(idle), "người thay cũng giữ đủ 2 ngày của mình");
    }

    /** Màn Đề xuất tài xế: người hết ngày nghỉ bị loại và được đếm riêng; ngày đã có việc thì vẫn được đề xuất. */
    @Test
    void theDriverRecommendation_leavesOutWhoeverMustRest() {
        worksEveryDay(busy, 1, length - 2);
        flushAndClear();

        DriverRecommendationViewDto free = driverRecommendationService.recommendAvailableDrivers(month.atDay(length));
        DriverRecommendationViewDto worked = driverRecommendationService.recommendAvailableDrivers(month.atDay(3));

        assertEquals(List.of(idle.getUserId()), ids(free));
        assertEquals(1, free.getRestBlockedCount());
        assertEquals(0, free.getNoCapacityCount());
        assertEquals(List.of(idle.getUserId(), busy.getUserId()), ids(worked));
        assertEquals(0, worked.getRestBlockedCount());
        assertEquals(2, worked.getRecommendations().get(1).getRestDaysInMonth());
    }

    private static List<Long> ids(DriverRecommendationViewDto view) {
        return view.getRecommendations().stream().map(DriverRecommendationDto::getUserId).toList();
    }

    // =====================================================================
    // Dựng dữ liệu
    // =====================================================================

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
