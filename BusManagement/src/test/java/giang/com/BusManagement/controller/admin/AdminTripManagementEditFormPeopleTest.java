package giang.com.BusManagement.controller.admin;

import giang.com.BusManagement.domain.Bus;
import giang.com.BusManagement.domain.BusStatus;
import giang.com.BusManagement.domain.BusType;
import giang.com.BusManagement.domain.Driver;
import giang.com.BusManagement.domain.Role;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.domain.User;
import giang.com.BusManagement.repository.BusRepository;
import giang.com.BusManagement.repository.BusTypeRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.TripRepository;
import giang.com.BusManagement.repository.UserRepository;
import giang.com.BusManagement.service.TripService;
import giang.com.BusManagement.service.ValidationResult;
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
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 🟣#3 (docs/reports/project_report.md, ruling 2026-12-18) — form Sửa chuyến mời người theo hai danh sách đã lọc của
 * màn Duyệt tay, không phải MỌI hồ sơ tài xế.
 *
 * <p>Trước bản sửa, showEditTripForm() đổ driverRepository.findAllWithUser() vào cả ô Tài xế chính lẫn ô Phụ xe: trên
 * DB thật (đo 2026-12-16) form Sửa chuyến #51779 mời đủ 3 tài xế bị khoá và 2 người hết bằng, lưu với một người bị
 * khoá thì bị từ chối "… đã bị khóa (ngừng hoạt động)!". Test gọi thẳng controller trong Spring context (không có lớp
 * test MVC nào trong dự án) và đọc model mà template nhận.
 *
 * <p>Chạy trên busmanagement_test, @Transactional nên mọi bản ghi được rollback sau từng test.
 */
@SpringBootTest
@Transactional
class AdminTripManagementEditFormPeopleTest {

    @Autowired private AdminTripManagementController controller;
    @Autowired private TripService tripService;
    @Autowired private TripRepository tripRepository;
    @Autowired private BusRepository busRepository;
    @Autowired private BusTypeRepository busTypeRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private UserRepository userRepository;

    private Bus bus;
    private Route route;
    /** Khung đang xét: 16:00–20:00 ngày mai (4 giờ, một tài xế đủ) — ngày mai để giờ nền mock không nhiễu. */
    private LocalDateTime departure;
    private LocalDateTime arrival;

    /** Tài xế đang được gán cho chuyến. */
    private Driver current;
    /** Rảnh hoàn toàn — mốc dương. */
    private Driver spare;
    /** Bị khoá. */
    private Driver locked;
    /** Bằng lái hết hạn trước ngày khởi hành. */
    private Driver expired;
    /** Đã lái 6 giờ sáng cùng ngày: 6 + 4 > 8 — không được lái, vẫn làm phụ xe được (bài học #13). */
    private Driver loaded;
    /** Bận ở một chuyến giao khung đang xét. */
    private Driver clashing;

    private Trip trip;

    @BeforeEach
    void setUp() {
        BusType type = new BusType();
        type.setTypeName("EditPeople-40");
        type.setCapacity(40);
        type = busTypeRepository.save(type);

        bus = new Bus();
        bus.setLicensePlate("EDIT-PEOPLE");
        bus.setBusType(type);
        bus.setOdometer(1000.0);
        bus.setLastMaintenanceOdometer(1000.0);
        bus.setMaintenanceThreshold(10000.0);
        bus.setStatus(BusStatus.READY);
        bus = busRepository.save(bus);

        route = new Route();
        route.setDistanceKm(100.0);
        route.setEstimatedDuration(240);
        route.setSuitableBusType(type);
        route = routeRepository.save(route);

        LocalDateTime ref = LocalDate.now().plusDays(1).atStartOfDay();
        departure = ref.plusHours(16);
        arrival = ref.plusHours(20);

        current = saveDriver("edit-current", true, LocalDate.now().plusYears(1));
        spare = saveDriver("edit-spare", true, LocalDate.now().plusYears(1));
        locked = saveDriver("edit-locked", false, LocalDate.now().plusYears(1));
        expired = saveDriver("edit-expired", true, LocalDate.now().minusDays(1));
        loaded = saveDriver("edit-loaded", true, LocalDate.now().plusYears(1));
        clashing = saveDriver("edit-clashing", true, LocalDate.now().plusYears(1));

        busyTrip(loaded, ref.plusHours(6), ref.plusHours(12)); // không giao 15:30–20:30, chỉ đụng trần 8h
        busyTrip(clashing, ref.plusHours(17), ref.plusHours(19));

        trip = saveTrip(TripStatus.ACTIVE, current, null, List.of());
    }

    @Test
    void theEditForm_offersNoLockedNoExpiredNoBusyPerson_andKeepsTheEightHourCapToTheDrivingRoles() {
        Map<String, Object> model = openEditForm(trip);

        Set<Long> drivers = ids(people(model, "drivers"));
        Set<Long> assistants = ids(people(model, "assistants"));

        assertTrue(drivers.containsAll(Set.of(current.getUserId(), spare.getUserId())), "" + drivers);
        for (Driver refused : List.of(locked, expired, clashing, loaded)) {
            assertFalse(drivers.contains(refused.getUserId()), refused.getUser().getUsername() + " ở ô Tài xế chính");
        }
        assertTrue(assistants.containsAll(Set.of(current.getUserId(), spare.getUserId(), loaded.getUserId())),
                "phụ xe không cầm lái nên không chịu trần 8h (bài học #13): " + assistants);
        for (Driver refused : List.of(locked, expired, clashing)) {
            assertFalse(assistants.contains(refused.getUserId()), refused.getUser().getUsername() + " ở ô Phụ xe");
        }
        assertEquals(drivers, jsIds(model), "ô Tài xế phụ dùng cùng danh sách tài xế khi chuyến chưa có tài xế phụ");
    }

    /** Luật một chiều (roadmap §8): ô chọn được phép hẹp hơn validator, không được rộng hơn. */
    @Test
    void everyoneTheEditFormOffers_isAcceptedByTheValidatorInThatRole() {
        Map<String, Object> model = openEditForm(trip);

        for (Driver person : people(model, "drivers")) {
            ValidationResult asDriver = tripService.validateStaffForTripDryRun(staffed(person, null), trip.getId());
            assertTrue(asDriver.isValid(), person.getUser().getUsername() + ": " + asDriver.getFailureReason());
        }
        for (Driver person : people(model, "assistants")) {
            if (person.getUserId().equals(current.getUserId())) {
                continue; // cùng người làm hai vai thì validator từ chối — form JS cũng chặn
            }
            ValidationResult asAssistant = tripService.validateStaffForTripDryRun(staffed(current, person),
                    trip.getId());
            assertTrue(asAssistant.isValid(), person.getUser().getUsername() + ": " + asAssistant.getFailureReason());
        }
    }

    /**
     * Như ô Xe: người ĐANG giữ vai được thêm lại vào ô của chính vai đó dù nay không hợp lệ, để ô chọn hiện đúng lựa
     * chọn hiện tại — và chỉ ở vai đó, không mời họ sang vai khác. Chuyến đã hủy vẫn mở form Sửa (lỗi #18), và người
     * của nó có thể bị khoá sau khi chuyến hủy.
     */
    @Test
    void theCurrentCrew_staysSelectableInTheirOwnRole_evenWhenNoLongerValid() {
        Trip cancelled = saveTrip(TripStatus.CANCELLED, locked, expired, List.of(clashing));

        Map<String, Object> model = openEditForm(cancelled);

        Set<Long> drivers = ids(people(model, "drivers"));
        Set<Long> assistants = ids(people(model, "assistants"));
        Set<Long> coDrivers = jsIds(model);

        assertTrue(drivers.contains(locked.getUserId()), "tài xế chính hiện tại phải còn trong ô của mình");
        assertTrue(assistants.contains(expired.getUserId()), "phụ xe hiện tại phải còn trong ô của mình");
        assertTrue(coDrivers.contains(clashing.getUserId()), "tài xế phụ hiện tại phải còn trong ô của mình");

        assertFalse(coDrivers.contains(locked.getUserId()) || assistants.contains(locked.getUserId()),
                "người bị khoá chỉ hiện ở vai đang giữ");
        assertFalse(drivers.contains(expired.getUserId()) || coDrivers.contains(expired.getUserId()),
                "người hết bằng chỉ hiện ở vai đang giữ");
        assertFalse(drivers.contains(clashing.getUserId()) || assistants.contains(clashing.getUserId()),
                "người bận chỉ hiện ở vai đang giữ");
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private Map<String, Object> openEditForm(Trip target) {
        ExtendedModelMap model = new ExtendedModelMap();
        String view = controller.showEditTripForm(target.getId(), model, new RedirectAttributesModelMap());
        assertEquals("admin/trip-edit-form", view, "form Sửa phải mở được cho chuyến #" + target.getId());
        return model;
    }

    @SuppressWarnings("unchecked")
    private static List<Driver> people(Map<String, Object> model, String key) {
        return (List<Driver>) model.get(key);
    }

    private static Set<Long> ids(List<Driver> people) {
        return people.stream().map(Driver::getUserId).collect(Collectors.toSet());
    }

    @SuppressWarnings("unchecked")
    private static Set<Long> jsIds(Map<String, Object> model) {
        return ((List<Map<String, Object>>) model.get("driversForJs")).stream()
                .map(option -> (Long) option.get("userId")).collect(Collectors.toSet());
    }

    /** Bản sao khung của chuyến đang xét với một kíp khác — để hỏi validator như khi bấm Lưu. */
    private Trip staffed(Driver driver, Driver assistant) {
        Trip probe = new Trip();
        probe.setRoute(route);
        probe.setBus(bus);
        probe.setDriver(driver);
        probe.setAssistant(assistant);
        probe.setDepartureTime(departure);
        probe.setArrivalTimeExpected(arrival);
        probe.setTotalSeats(40);
        return probe;
    }

    private Trip saveTrip(TripStatus status, Driver driver, Driver assistant, List<Driver> coDrivers) {
        Trip t = new Trip();
        t.setRoute(route);
        t.setBus(bus);
        t.setDriver(driver);
        t.setAssistant(assistant);
        t.getCoDrivers().addAll(coDrivers);
        t.setDepartureTime(departure);
        t.setArrivalTimeExpected(arrival);
        t.setTotalSeats(40);
        t.setPrice(new BigDecimal("100000"));
        t.setStatus(status);
        return tripRepository.save(t);
    }

    private void busyTrip(Driver driver, LocalDateTime dep, LocalDateTime arr) {
        Trip t = new Trip();
        t.setDriver(driver);
        t.setDepartureTime(dep);
        t.setArrivalTimeExpected(arr);
        t.setStatus(TripStatus.ACTIVE);
        t.setTotalSeats(40);
        tripRepository.save(t);
    }

    private Driver saveDriver(String username, boolean active, LocalDate licenceExpiry) {
        User user = new User();
        user.setUsername(username);
        user.setFullName("Driver " + username);
        user.setPassword("x");
        user.setRole(Role.ROLE_DRIVER);

        Driver d = new Driver();
        d.setUser(user);
        d.setLicenseNumber("EP-" + username);
        d.setExperienceYears(5);
        d.setTotalDrivingHours24h(0.0);
        d.setIsActive(active);
        d.setLicenseExpiryDate(licenceExpiry);
        user.setDriver(d);
        return userRepository.save(user).getDriver();
    }
}
