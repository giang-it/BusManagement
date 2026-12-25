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
import giang.com.BusManagement.domain.User;
import giang.com.BusManagement.repository.BusRepository;
import giang.com.BusManagement.repository.BusTypeRepository;
import giang.com.BusManagement.repository.DriverRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.RouteStationRepository;
import giang.com.BusManagement.repository.StationRepository;
import giang.com.BusManagement.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Lỗi #52 — biển số xe, tên bến, số bằng lái, lộ trình tuyến không trùng bản ghi khác. Mỗi loại ba ca: tạo mới bị từ
 * chối (khác hoa thường, thừa khoảng trắng vẫn là trùng); đổi sang giá trị đã có bị từ chối và giá trị cũ còn nguyên; hai
 * bản ghi đang trùng sẵn (như 8 cặp bằng lái trên DB thật) vẫn sửa được các ô khác.
 *
 * <p>Chạy trên busmanagement_test, @Transactional nên mọi bản ghi được rollback.
 */
@SpringBootTest
@Transactional
class DuplicateRefusalTest {

    @Autowired private BusService busService;
    @Autowired private StationService stationService;
    @Autowired private DriverService driverService;
    @Autowired private RouteService routeService;
    @Autowired private BusRepository busRepository;
    @Autowired private BusTypeRepository busTypeRepository;
    @Autowired private StationRepository stationRepository;
    @Autowired private DriverRepository driverRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStationRepository routeStationRepository;

    private BusType type;
    private Station home;

    @BeforeEach
    void setUp() {
        type = new BusType();
        type.setTypeName("Dup-40-" + System.nanoTime());
        type.setCapacity(40);
        type = busTypeRepository.save(type);
        home = savedStation("Bến Đá Dup");
    }

    // ── Cách so ──

    @Test
    void theComparison_ignoresCaseAndExtraSpaces_butKeepsAccentsAndPunctuation() {
        assertEquals(SameText.key("29A-001.14"), SameText.key("  29a-001.14 "));
        assertEquals(SameText.key("Bến xe Mỹ Đình"), SameText.key("bến  XE\tmỹ\u00A0đình"));
        assertEquals("", SameText.key("   "));
        assertEquals("", SameText.key(null));
        assertEquals(false, SameText.key("Bến Đá").equals(SameText.key("Bến Da")), "DB coi hai tên này là một");
        assertEquals(false, SameText.key("29A-001.14").equals(SameText.key("29A-00114")));
    }

    // ── Xe ──

    @Test
    void aBus_cannotTakeThePlateOfAnotherBus() {
        savedBus("99D-111.11");
        Bus other = savedBus("99D-222.22");
        long before = busRepository.count();

        assertThrows(IllegalArgumentException.class, () -> busService.saveBus(busForm(" 99d-111.11 ")));
        assertThrows(IllegalArgumentException.class,
                () -> busService.updateBus(other.getId(), busForm("99D-111.11")));

        assertEquals(before, busRepository.count());
        assertEquals("99D-222.22", busRepository.findById(other.getId()).orElseThrow().getLicensePlate());
        assertDoesNotThrow(() -> busService.saveBus(busForm("99D-333.33")));
        assertDoesNotThrow(() -> busService.updateBus(other.getId(), busForm("99D-444.44")));
    }

    @Test
    void busesThatAlreadyShareAPlate_canStillBeEdited() {
        savedBus("99D-555.55");
        Bus twin = savedBus("99d-555.55");
        Bus form = busForm("99D-555.55");
        form.setBrand("Hãng mới");

        assertDoesNotThrow(() -> busService.updateBus(twin.getId(), form));

        assertEquals("Hãng mới", busRepository.findById(twin.getId()).orElseThrow().getBrand());
    }

    // ── Bến ──

    @Test
    void aStation_cannotTakeTheNameOfAnotherStation() {
        Station other = savedStation("Bến khác Dup");
        long before = stationRepository.count();

        assertThrows(IllegalArgumentException.class,
                () -> stationService.createStation(stationForm("bến  đá DUP", "Chỗ khác")));
        assertThrows(IllegalArgumentException.class,
                () -> stationService.updateStation(other.getId(), stationForm("Bến Đá Dup", "x")));

        assertEquals(before, stationRepository.count());
        assertEquals("Bến khác Dup", stationRepository.findById(other.getId()).orElseThrow().getStationName());
        assertDoesNotThrow(() -> stationService.createStation(stationForm("Bến Da Dup", "khác dấu là bến khác")));
    }

    @Test
    void stationsThatAlreadyShareAName_canStillBeEdited() {
        Station twin = savedStation("Bến đá dup");

        assertDoesNotThrow(() -> stationService.updateStation(twin.getId(), stationForm("Bến đá dup", "Địa chỉ mới")));

        assertEquals("Địa chỉ mới", stationRepository.findById(twin.getId()).orElseThrow().getAddress());
    }

    // ── Tài xế ──

    @Test
    void aDriver_cannotTakeTheLicenceOfAnotherDriver_evenALockedOne() {
        savedDriver("dup-locked", "DUP-001", false);
        Driver other = savedDriver("dup-other", "DUP-002", true);
        long users = userRepository.count();

        assertThrows(IllegalArgumentException.class,
                () -> driverService.createDriver(userForm("dup-new"), driverForm("dup-001 ")));
        assertThrows(IllegalArgumentException.class, () -> driverService.updateDriver(other.getUserId(),
                userForm("dup-other"), driverForm("DUP-001"), null));

        assertEquals(users, userRepository.count(), "bị từ chối thì không để lại tài khoản mồ côi");
        assertEquals("DUP-002", driverRepository.findById(other.getUserId()).orElseThrow().getLicenseNumber());
    }

    @Test
    void driversThatAlreadyShareALicence_canStillBeEdited() {
        savedDriver("dup-a", "DUP-003", true);
        Driver twin = savedDriver("dup-b", "DUP-003", true);
        Driver form = driverForm("DUP-003");
        form.setExperienceYears(9);

        assertDoesNotThrow(() -> driverService.updateDriver(twin.getUserId(), userForm("dup-b"), form, null));

        assertEquals(9, driverRepository.findById(twin.getUserId()).orElseThrow().getExperienceYears());
        assertDoesNotThrow(() -> driverService.updateDriver(twin.getUserId(), userForm("dup-b"),
                driverForm("DUP-004"), null), "đổi sang số chưa ai có là cách tự sửa dữ liệu trùng");
    }

    // ── Tuyến ──

    @Test
    void aRoute_cannotHaveExactlyTheStopsOfAnotherRoute() {
        Long a = home.getId();
        Long b = savedStation("Bến Dup B").getId();
        Long c = savedStation("Bến Dup C").getId();
        savedRoute(a, b);
        Route other = savedRoute(b, c);
        long before = routeRepository.count();

        assertThrows(IllegalArgumentException.class, () -> routeService.createRoute(routeForm(99.0), List.of(a, b)));
        assertThrows(IllegalArgumentException.class,
                () -> routeService.updateRoute(other.getId(), routeForm(99.0), List.of(a, b)));

        assertEquals(before, routeRepository.count());
        assertEquals(List.of(b, c), stops(other));
        assertDoesNotThrow(() -> routeService.createRoute(routeForm(99.0), List.of(b, a)), "chiều ngược là tuyến khác");
        assertDoesNotThrow(() -> routeService.createRoute(routeForm(99.0), List.of(a, c, b)),
                "cùng hai đầu, khác bến giữa");
    }

    @Test
    void routesThatAlreadyShareTheirStops_canStillBeEdited() {
        Long a = home.getId();
        Long b = savedStation("Bến Dup B").getId();
        savedRoute(a, b);
        Route twin = savedRoute(a, b);

        assertDoesNotThrow(() -> routeService.updateRoute(twin.getId(), routeForm(150.0), List.of(a, b)));

        assertEquals(150.0, routeRepository.findById(twin.getId()).orElseThrow().getDistanceKm());
    }

    // =====================================================================

    private Bus busForm(String plate) {
        Bus bus = new Bus();
        bus.setLicensePlate(plate);
        bus.setBrand("Dup");
        bus.setStatus(BusStatus.READY);
        bus.setBusType(type);
        bus.setHomeStation(home);
        bus.setOdometer(100.0);
        bus.setLastMaintenanceOdometer(100.0);
        bus.setMaintenanceThreshold(5000.0);
        return bus;
    }

    /** Ghi thẳng qua repository: dựng cả dữ liệu trùng có từ trước luật này. */
    private Bus savedBus(String plate) {
        return busRepository.save(busForm(plate));
    }

    private static Station stationForm(String name, String address) {
        Station station = new Station();
        station.setStationName(name);
        station.setAddress(address);
        return station;
    }

    private Station savedStation(String name) {
        return stationRepository.save(stationForm(name, "Dup"));
    }

    private static User userForm(String username) {
        User user = new User();
        user.setUsername(username);
        user.setPassword("x");
        user.setFullName("Tài xế " + username);
        return user;
    }

    private Driver driverForm(String licence) {
        Driver driver = new Driver();
        driver.setLicenseNumber(licence);
        driver.setLicenseExpiryDate(LocalDate.now().plusYears(1));
        driver.setExperienceYears(3);
        driver.setIsActive(true);
        driver.setHomeStation(home);
        return driver;
    }

    private Driver savedDriver(String username, String licence, boolean active) {
        User user = userForm(username);
        user.setRole(Role.ROLE_DRIVER);
        Driver driver = driverForm(licence);
        driver.setIsActive(active);
        driver.setUser(user);
        user.setDriver(driver);
        return userRepository.save(user).getDriver();
    }

    private static Route routeForm(double km) {
        Route route = new Route();
        route.setDistanceKm(km);
        route.setEstimatedDuration(120);
        return route;
    }

    private Route savedRoute(Long... stationIds) {
        Route route = routeRepository.save(routeForm(100.0));
        int order = 1;
        for (Long stationId : stationIds) {
            RouteStation stop = new RouteStation();
            stop.setId(new RouteStationId(route.getId(), stationId));
            stop.setRoute(route);
            stop.setStation(stationRepository.findById(stationId).orElseThrow());
            stop.setStopOrder(order++);
            routeStationRepository.save(stop);
        }
        return route;
    }

    private List<Long> stops(Route route) {
        return routeStationRepository.findByRouteIdOrderByStopOrderAsc(route.getId()).stream()
                .map(stop -> stop.getId().getStationId()).toList();
    }
}
