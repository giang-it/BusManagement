package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Bus;
import giang.com.BusManagement.domain.BusStatus;
import giang.com.BusManagement.domain.Driver;
import giang.com.BusManagement.domain.Role;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.RouteStation;
import giang.com.BusManagement.domain.RouteStationId;
import giang.com.BusManagement.domain.Station;
import giang.com.BusManagement.domain.User;
import giang.com.BusManagement.repository.BusRepository;
import giang.com.BusManagement.repository.DriverRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.RouteStationRepository;
import giang.com.BusManagement.repository.StationRepository;
import giang.com.BusManagement.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lỗi #39 — xóa bến (StationService.deleteById) phải từ chối khi bến đang là bến nhà của xe hay tài xế, như đã từ
 * chối khi bến thuộc lộ trình một tuyến. Bến nhà là ô bắt buộc (QĐ-23, CM-12); JDBC URL đặt foreign_key_checks=0
 * nên DB không chặn, và trên bản sao 2026-12-16 xóa được bến nhà làm trang Quản Lý Xe, Quản Lý Tài Xế gãy.
 *
 * <p>Mỗi test chặn có một test cho qua: đổi bến nhà đi rồi thì xóa được — một guard không có lối ra là lỗi. Chạy
 * trên busmanagement_test, @Transactional nên mọi bản ghi được rollback.
 */
@SpringBootTest
@Transactional
class StationServiceDeleteTest {

    @Autowired private StationService stationService;
    @Autowired private StationRepository stationRepository;
    @Autowired private BusRepository busRepository;
    @Autowired private DriverRepository driverRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStationRepository routeStationRepository;
    @Autowired private EntityManager em;

    @Test
    void aStationThatIsABusHomeStation_isNotDeleted_andTheMessageNamesTheBus() {
        Station home = station("Bến nhà #39");
        bus("39T-HOME.01", home);
        flushAndClear();

        RuntimeException ex = assertThrows(RuntimeException.class, () -> stationService.deleteById(home.getId()));

        assertTrue(ex.getMessage().contains("bến nhà của 1 xe (39T-HOME.01)"), ex.getMessage());
        assertTrue(stationRepository.existsById(home.getId()));
    }

    @Test
    void aStationThatIsTheHomeOfALockedDriver_isNotDeleted_andTheMessageNamesTheDriver() {
        Station home = station("Bến nhà #39");
        driver("ts39-locked", "Tài xế Khoá 39", home, false);
        flushAndClear();

        RuntimeException ex = assertThrows(RuntimeException.class, () -> stationService.deleteById(home.getId()));

        assertTrue(ex.getMessage().contains("bến nhà của 1 tài xế (Tài xế Khoá 39)"), ex.getMessage());
        assertTrue(stationRepository.existsById(home.getId()));
    }

    @Test
    void theMessageCountsEveryHolder_andNamesAtMostFive() {
        Station home = station("Bến nhà #39");
        for (int i = 1; i <= 6; i++) {
            bus("39T-MANY.0" + i, home);
        }
        driver("ts39-a", "Tài xế A 39", home, true);
        flushAndClear();

        RuntimeException ex = assertThrows(RuntimeException.class, () -> stationService.deleteById(home.getId()));

        assertTrue(ex.getMessage().contains("bến nhà của 6 xe ("), ex.getMessage());
        assertTrue(ex.getMessage().contains(", …) và 1 tài xế (Tài xế A 39)"), ex.getMessage());
        assertTrue(stationRepository.existsById(home.getId()));
    }

    @Test
    void onceTheBusAndTheDriverMoveTheirHome_theStationIsDeleted() {
        Station home = station("Bến nhà #39");
        Station other = station("Bến khác #39");
        Bus bus = bus("39T-MOVE.01", home);
        Driver driver = driver("ts39-move", "Tài xế Dời 39", home, true);
        flushAndClear();
        assertThrows(RuntimeException.class, () -> stationService.deleteById(home.getId()));

        Bus loadedBus = busRepository.findById(bus.getId()).orElseThrow();
        loadedBus.setHomeStation(other);
        Driver loadedDriver = driverRepository.findById(driver.getUserId()).orElseThrow();
        loadedDriver.setHomeStation(other);
        flushAndClear();

        stationService.deleteById(home.getId());
        flushAndClear();

        assertFalse(stationRepository.existsById(home.getId()));
        assertTrue(stationRepository.existsById(other.getId()));
    }

    /** Guard lộ trình vẫn đứng trước, câu báo của nó không đổi. */
    @Test
    void aStationOnARoute_isStillRefusedByTheRouteRule_first() {
        Station home = station("Bến nhà #39");
        Station end = station("Bến cuối #39");
        route(home, end);
        bus("39T-ROUTE.01", home);
        flushAndClear();

        RuntimeException ex = assertThrows(RuntimeException.class, () -> stationService.deleteById(home.getId()));

        assertTrue(ex.getMessage().contains("thuộc lộ trình"), ex.getMessage());
        assertTrue(stationRepository.existsById(home.getId()));
    }

    // =====================================================================

    private Station station(String name) {
        Station s = new Station();
        s.setStationName(name + " " + System.nanoTime());
        s.setAddress("UNIT-TEST");
        return stationRepository.save(s);
    }

    private Bus bus(String plate, Station home) {
        Bus b = new Bus();
        b.setLicensePlate(plate);
        b.setBrand("UNIT-TEST");
        b.setStatus(BusStatus.READY);
        b.setOdometer(1000.0);
        b.setLastMaintenanceOdometer(1000.0);
        b.setMaintenanceThreshold(10000.0);
        b.setHomeStation(home);
        return busRepository.save(b);
    }

    private Driver driver(String username, String fullName, Station home, boolean active) {
        User user = new User();
        user.setUsername(username);
        user.setFullName(fullName);
        user.setPassword("x");
        user.setRole(Role.ROLE_DRIVER);
        Driver d = new Driver();
        d.setUser(user);
        d.setLicenseNumber("DL-39-" + username);
        d.setExperienceYears(3);
        d.setTotalDrivingHours24h(0.0);
        d.setIsActive(active);
        d.setLicenseExpiryDate(LocalDate.now().plusYears(1));
        d.setHomeStation(home);
        user.setDriver(d);
        return userRepository.save(user).getDriver();
    }

    private void route(Station from, Station to) {
        Route r = routeRepository.save(newRoute());
        stop(r, from, 1);
        stop(r, to, 2);
    }

    private static Route newRoute() {
        Route r = new Route();
        r.setDistanceKm(100.0);
        r.setEstimatedDuration(120);
        return r;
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
