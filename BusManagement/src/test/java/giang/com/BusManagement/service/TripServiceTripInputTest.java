package giang.com.BusManagement.service;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lỗi #28 — đầu vào của form Tạo, form Sửa được kiểm ở service, không chỉ bằng required/min của HTML; và ruling
 * 2026-12-18: lối form Tạo chặn giờ khởi hành đã qua, form Sửa thì không.
 *
 * <p>Trước bản sửa, một POST tự chế tạo được chuyến ACTIVE giờ đến NULL, −5 ghế, giá −1, 999 vé (tái hiện trên bản sao
 * DB thật 2026-09-24 và 2026-12-16). Mỗi test từ chối dưới đây đi kèm một đối trọng được nhận, để biết luật cắn đúng
 * chỗ chứ không chặn tất cả.
 *
 * <p>Chạy trên busmanagement_test, @Transactional nên mọi bản ghi được rollback sau từng test.
 */
@SpringBootTest
@Transactional
class TripServiceTripInputTest {

    @Autowired private TripService tripService;
    @Autowired private TripRepository tripRepository;
    @Autowired private BusRepository busRepository;
    @Autowired private BusTypeRepository busTypeRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private UserRepository userRepository;

    private Bus bus;
    private Driver driver;
    private Route route;
    /** Ngày mai 08:00 — tương lai, và giờ nền mock (chỉ cộng cho hôm nay) không nhiễu. */
    private LocalDateTime departure;

    @BeforeEach
    void setUp() {
        BusType type = new BusType();
        type.setTypeName("Input-40");
        type.setCapacity(40);
        type = busTypeRepository.save(type);

        bus = new Bus();
        bus.setLicensePlate("INPUT-40");
        bus.setBusType(type);
        bus.setOdometer(1000.0);
        bus.setLastMaintenanceOdometer(1000.0);
        bus.setMaintenanceThreshold(10000.0);
        bus.setStatus(BusStatus.READY);
        bus = busRepository.save(bus);

        driver = saveDriver("input-driver");

        route = new Route();
        route.setDistanceKm(100.0);
        route.setEstimatedDuration(120);
        route.setSuitableBusType(type);
        route = routeRepository.save(route);

        departure = LocalDate.now().plusDays(1).atTime(8, 0);
    }

    // =====================================================================
    // Form Tạo (createManualTrip, createTripFromForm)
    // =====================================================================

    @Test
    void create_refusesAMissingArrival_theTripThatNoOverlapQueryCouldSee() {
        assertCreateRefused(t -> t.setArrivalTimeExpected(null), "bắt buộc có thời gian khởi hành và thời gian đến");
    }

    @Test
    void create_refusesAnArrivalEqualToTheDeparture_likeTheCreateFormApi() {
        assertCreateRefused(t -> t.setArrivalTimeExpected(t.getDepartureTime()), "phải sau thời gian khởi hành");
    }

    @Test
    void create_refusesZeroOrNegativeSeats() {
        assertCreateRefused(t -> t.setTotalSeats(0), "từ 1 trở lên");
        assertCreateRefused(t -> t.setTotalSeats(-5), "từ 1 trở lên");
    }

    @Test
    void create_refusesMoreTicketsThanSeats() {
        assertCreateRefused(t -> t.setTicketsSold(999), "không được nhỏ hơn số vé đã bán (999)");
    }

    @Test
    void create_refusesAMissingOrNegativePrice() {
        assertCreateRefused(t -> t.setPrice(null), "Giá vé bắt buộc");
        assertCreateRefused(t -> t.setPrice(new BigDecimal("-1")), "Giá vé bắt buộc");
    }

    @Test
    void create_acceptsAValidTrip_includingAFreeTrip() {
        Trip trip = validTrip();
        trip.setPrice(BigDecimal.ZERO); // giá 0 hợp lệ — form cũng chỉ đòi min="0"

        tripService.createTripFromForm(trip);

        Trip saved = tripRepository.findById(trip.getId()).orElseThrow();
        assertEquals(TripStatus.ACTIVE, saved.getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(saved.getPrice()));
    }

    @Test
    void theCreateForm_refusesADepartureThatHasPassed() {
        Trip trip = validTrip();
        LocalDateTime anHourAgo = LocalDateTime.now().minusHours(1).truncatedTo(ChronoUnit.MINUTES);
        trip.setDepartureTime(anHourAgo);
        trip.setArrivalTimeExpected(anHourAgo.plusHours(2));

        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> tripService.createTripFromForm(trip));

        assertTrue(refused.getMessage().contains("đã qua"), refused.getMessage());
        assertEquals(0, tripsOnRoute(), "không chuyến nào được lưu");
    }

    /**
     * Luật giờ đã qua chỉ ở lối form Tạo (createTripFromForm), không ở createManualTrip: lịch thường lệ cũng lưu qua
     * createManualTrip (CM-14), tự bỏ khung đã qua theo giờ lúc bắt đầu chạy, và một exception ở đó làm cả lần chạy
     * rollback. Ai dời luật vào createManualTrip thì test này đỏ — đọc javadoc của createTripFromForm trước.
     */
    @Test
    void theClockRuleLivesOnTheCreateFormPathOnly_notInTheSharedSavePath() {
        Trip trip = validTrip();
        LocalDateTime anHourAgo = LocalDateTime.now().minusHours(1).truncatedTo(ChronoUnit.MINUTES);
        trip.setDepartureTime(anHourAgo);
        trip.setArrivalTimeExpected(anHourAgo.plusHours(2));

        tripService.createManualTrip(trip);

        assertNotNull(trip.getId());
    }

    // =====================================================================
    // Form Sửa (updateManualTrip)
    // =====================================================================

    @Test
    void edit_refusesAClearedArrival_aNegativePrice_andZeroSeats() {
        assertEditRefused(t -> t.setArrivalTimeExpected(null), "bắt buộc có thời gian khởi hành và thời gian đến");
        assertEditRefused(t -> t.setPrice(new BigDecimal("-1")), "Giá vé bắt buộc");
        assertEditRefused(t -> t.setTotalSeats(0), "từ 1 trở lên");
        assertEditRefused(t -> t.setArrivalTimeExpected(t.getDepartureTime()), "phải sau thời gian khởi hành");
    }

    /** Ruling 2026-12-18: không chặn giờ đã qua ở form Sửa — chuyến đang bán bị trễ vẫn phải đổi được xe, giá. */
    @Test
    void edit_ofATripWhoseDepartureHasPassed_isStillSaved() {
        Trip late = validTrip();
        LocalDateTime anHourAgo = LocalDateTime.now().minusHours(1).truncatedTo(ChronoUnit.MINUTES);
        late.setDepartureTime(anHourAgo);
        late.setArrivalTimeExpected(anHourAgo.plusHours(2));
        tripService.createManualTrip(late); // lối lưu chung, không có luật giờ — xem test ở trên

        TripService.EditBaseline before = TripService.EditBaseline.of(late);
        late.setPrice(new BigDecimal("120000"));
        tripService.updateManualTrip(late, before);

        assertEquals(0, new BigDecimal("120000").compareTo(tripRepository.findById(late.getId()).orElseThrow().getPrice()));
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private Trip validTrip() {
        Trip trip = new Trip();
        trip.setRoute(route);
        trip.setBus(bus);
        trip.setDriver(driver);
        trip.setDepartureTime(departure);
        trip.setArrivalTimeExpected(departure.plusHours(2));
        trip.setTotalSeats(40);
        trip.setPrice(new BigDecimal("100000"));
        trip.setStatus(TripStatus.ACTIVE);
        return trip;
    }

    private void assertCreateRefused(Consumer<Trip> breakIt, String expected) {
        Trip trip = validTrip();
        breakIt.accept(trip);

        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> tripService.createTripFromForm(trip));

        assertTrue(refused.getMessage().contains(expected), refused.getMessage());
        assertEquals(0, tripsOnRoute(), "không chuyến nào được lưu");
    }

    /** Một chuyến hợp lệ đã lưu, sửa hỏng một ô rồi lưu qua form Sửa: phải bị từ chối với đúng câu báo. */
    private void assertEditRefused(Consumer<Trip> breakIt, String expected) {
        Trip trip = validTrip();
        tripService.createTripFromForm(trip);
        TripService.EditBaseline before = TripService.EditBaseline.of(trip);
        breakIt.accept(trip);

        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> tripService.updateManualTrip(trip, before));

        assertTrue(refused.getMessage().contains(expected), refused.getMessage());
        departure = departure.plusDays(1); // lần gọi sau dựng chuyến ở ngày khác, khỏi trùng lịch với chuyến này
    }

    private long tripsOnRoute() {
        return tripRepository.findAll().stream()
                .filter(t -> t.getRoute() != null && route.getId().equals(t.getRoute().getId()))
                .count();
    }

    private Driver saveDriver(String username) {
        User user = new User();
        user.setUsername(username);
        user.setFullName("Driver " + username);
        user.setPassword("x");
        user.setRole(Role.ROLE_DRIVER);

        Driver d = new Driver();
        d.setUser(user);
        d.setLicenseNumber("IN-" + username);
        d.setExperienceYears(5);
        d.setTotalDrivingHours24h(0.0);
        d.setIsActive(true);
        d.setLicenseExpiryDate(LocalDate.now().plusYears(1));
        user.setDriver(d);
        return userRepository.save(user).getDriver();
    }
}
