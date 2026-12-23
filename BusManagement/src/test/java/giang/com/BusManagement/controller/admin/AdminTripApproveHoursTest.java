package giang.com.BusManagement.controller.admin;

import giang.com.BusManagement.domain.Bus;
import giang.com.BusManagement.domain.BusStatus;
import giang.com.BusManagement.domain.Driver;
import giang.com.BusManagement.domain.Role;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.domain.User;
import giang.com.BusManagement.repository.BusRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.TripRepository;
import giang.com.BusManagement.repository.UserRepository;
import giang.com.BusManagement.service.TripService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Lỗi #44 — màn Duyệt hiện giờ lái của NGÀY chuyến chạy, đúng con số mà luật 8h/ngày so, thay vì giờ nền mock
 * (Driver.totalDrivingHours24h, chỉ tính cho hôm nay). Hình dạng của chuyến #51945 trên DB thật: tài xế mang giờ nền
 * 9.0, chuyến 3,5 giờ hai ngày sau — trang từng ghi "9.0h đã lái hôm nay" cạnh "✔ < 8h/ngày".
 *
 * <p>Gọi thẳng controller như AdminTripManagementEditFormPeopleTest. Chạy trên busmanagement_test, rollback sau test.
 */
@SpringBootTest
@Transactional
class AdminTripApproveHoursTest {

    @Autowired private AdminTripController controller;
    @Autowired private TripService tripService;
    @Autowired private TripRepository tripRepository;
    @Autowired private BusRepository busRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private UserRepository userRepository;

    private final LocalDate day = LocalDate.now().plusDays(2);
    private Bus bus;
    private Route route;
    /** Giờ nền mock 9.0 — chỉ có nghĩa cho hôm nay. */
    private Driver driver;
    private Driver other;

    @BeforeEach
    void setUp() {
        bus = new Bus();
        bus.setLicensePlate("APPROVE-HOURS");
        bus.setStatus(BusStatus.READY);
        bus.setOdometer(0.0);
        bus.setLastMaintenanceOdometer(0.0);
        bus.setMaintenanceThreshold(10000.0);
        bus = busRepository.save(bus);

        route = new Route();
        route.setDistanceKm(170.0);
        route.setEstimatedDuration(210);
        route = routeRepository.save(route);

        driver = saveDriver("approve-mock-9h", 9.0);
        other = saveDriver("approve-other", 0.0);
    }

    @Test
    void anAssignedTrip_showsTheHoursOfItsOwnDay_thisTripIncluded() {
        Trip trip = save(TripStatus.PENDING_APPROVAL, bus, driver, 18, 210);
        assertEquals(3.5, hours(open(trip)).get(driver.getUserId()), 1e-9);

        save(TripStatus.ACTIVE, null, driver, 6, 180); // thêm 3 giờ buổi sáng cùng ngày
        Map<String, Object> model = open(trip);
        assertEquals(6.5, hours(model).get(driver.getUserId()), 1e-9);
        assertEquals(day, model.get("tripDay"));
    }

    @Test
    void aSharedTrip_countsEachDriversOwnShare() {
        Trip trip = save(TripStatus.PENDING_APPROVAL, bus, driver, 6, 600); // 10 giờ, hai người lái
        trip.getCoDrivers().add(other);
        tripRepository.saveAndFlush(trip);

        Map<Long, Double> hours = hours(open(trip));

        assertEquals(5.0, hours.get(driver.getUserId()), 1e-9);
        assertEquals(5.0, hours.get(other.getUserId()), 1e-9);
    }

    @Test
    @SuppressWarnings("unchecked")
    void manualAssignment_listsTheSameHoursInEveryDropdown_andForTheRuleItself() {
        save(TripStatus.ACTIVE, null, driver, 6, 180);
        Trip trip = save(TripStatus.PENDING_APPROVAL, null, null, 18, 210);

        Map<String, Object> model = open(trip);

        Map<Long, Double> hours = hours(model);
        assertEquals(3.0, hours.get(driver.getUserId()), 1e-9);
        assertEquals(0.0, hours.get(other.getUserId()), 1e-9);
        for (Driver person : (List<Driver>) model.get("availableAssistants")) {
            assertEquals(tripService.getDrivingHoursForDate(person, day.atStartOfDay()),
                    hours.get(person.getUserId()), 1e-9, "một luật tính giờ duy nhất");
        }
        for (Map<String, Object> option : (List<Map<String, Object>>) model.get("approveDriversForJs")) {
            assertEquals(hours.get((Long) option.get("userId")), option.get("drivingHours"));
            assertNull(option.get("totalDrivingHours24h"), "giờ nền mock không còn ra màn hình");
        }
    }

    /** Hôm nay thì luật 8h/ngày có cộng giờ nền, nên màn Duyệt cũng phải cộng — hai bên không được lệch nhau. */
    @Test
    void today_stillIncludesTheBaselineHours_becauseTheRuleDoes() {
        Trip trip = save(TripStatus.PENDING_APPROVAL, bus, driver, 18, 210);
        trip.setDepartureTime(LocalDate.now().atTime(20, 0));
        trip.setArrivalTimeExpected(LocalDate.now().atTime(22, 0));
        tripRepository.saveAndFlush(trip);

        assertEquals(11.0, hours(open(trip)).get(driver.getUserId()), 1e-9);
    }

    private Map<String, Object> open(Trip trip) {
        ExtendedModelMap model = new ExtendedModelMap();
        assertEquals("admin/approve-form",
                controller.showApproveForm(trip.getId(), model, new RedirectAttributesModelMap()));
        return model;
    }

    @SuppressWarnings("unchecked")
    private static Map<Long, Double> hours(Map<String, Object> model) {
        return (Map<Long, Double>) model.get("drivingHours");
    }

    private Trip save(TripStatus status, Bus onBus, Driver who, int hour, int minutes) {
        LocalDateTime departure = day.atTime(hour, 0);
        Trip t = new Trip();
        t.setRoute(route);
        t.setBus(onBus);
        t.setDriver(who);
        t.setDepartureTime(departure);
        t.setArrivalTimeExpected(departure.plusMinutes(minutes));
        t.setTotalSeats(40);
        t.setPrice(new BigDecimal("100000"));
        t.setStatus(status);
        return tripRepository.saveAndFlush(t);
    }

    private Driver saveDriver(String username, double baselineHours) {
        User user = new User();
        user.setUsername(username);
        user.setFullName("Driver " + username);
        user.setPassword("x");
        user.setRole(Role.ROLE_DRIVER);

        Driver d = new Driver();
        d.setUser(user);
        d.setLicenseNumber("AH-" + username);
        d.setExperienceYears(5);
        d.setTotalDrivingHours24h(baselineHours);
        d.setIsActive(true);
        d.setLicenseExpiryDate(LocalDate.now().plusYears(1));
        user.setDriver(d);
        return userRepository.save(user).getDriver();
    }
}
