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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lỗi #51 — hai màn hình có thao tác Xuất phát, Hoàn thành không mời điều mà TripService sẽ từ chối vì còn quá sớm: Bảng
 * điều hành thay nút bằng mốc bấm được, form Sửa bỏ DEPARTED khỏi ô trạng thái. Gửi tay thì bị từ chối trước khi lưu ô
 * nào. Gọi thẳng controller và đọc model, như AdminTripManagementEditFormPeopleTest.
 */
@SpringBootTest
@Transactional
class TripTimingScreensTest {

    @Autowired private DispatchController board;
    @Autowired private AdminTripManagementController trips;
    @Autowired private TripRepository tripRepository;
    @Autowired private BusRepository busRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private UserRepository userRepository;

    private Route route;
    private Driver driver;
    private LocalDateTime now;

    @BeforeEach
    void setUp() {
        now = LocalDateTime.now();
        route = new Route();
        route.setDistanceKm(100.0);
        route.setEstimatedDuration(120);
        route = routeRepository.save(route);

        User user = new User();
        user.setUsername("timing-" + System.nanoTime());
        user.setPassword("x");
        user.setFullName("Tài xế giờ giấc");
        user.setRole(Role.ROLE_DRIVER);
        Driver profile = new Driver();
        profile.setUser(user);
        profile.setLicenseNumber("TIMING-" + System.nanoTime());
        profile.setLicenseExpiryDate(now.toLocalDate().plusYears(1));
        user.setDriver(profile);
        driver = userRepository.save(user).getDriver();
    }

    @Test
    void theBoard_showsWhenTheButtonOpens_insteadOfAButtonThatWouldBeRefused() {
        Trip tomorrow = trip(now.plusDays(1), TripStatus.ACTIVE);
        Trip soon = trip(now.plusMinutes(20), TripStatus.ACTIVE);
        Trip late = trip(now.minusHours(5), TripStatus.ACTIVE);
        Trip onTheRoad = trip(now.minusMinutes(10), TripStatus.DEPARTED); // tới nơi sau 110 phút
        Trip almostThere = trip(now.minusMinutes(100), TripStatus.DEPARTED); // tới nơi sau 20 phút

        ExtendedModelMap model = new ExtendedModelMap();
        board.viewBoard(model);
        Map<Long, LocalDateTime> departFrom = times(model, "departFrom");
        Map<Long, LocalDateTime> completeFrom = times(model, "completeFrom");

        assertEquals(tomorrow.getDepartureTime().minusMinutes(30), departFrom.get(tomorrow.getId()));
        assertFalse(departFrom.containsKey(soon.getId()) || departFrom.containsKey(late.getId()));
        assertEquals(onTheRoad.getArrivalTimeExpected().minusMinutes(30), completeFrom.get(onTheRoad.getId()));
        assertFalse(completeFrom.containsKey(almostThere.getId()));
    }

    @Test
    void theEditForm_offersDeparted_onlyFromThirtyMinutesBefore() {
        ExtendedModelMap early = editForm(trip(now.plusHours(2), TripStatus.ACTIVE));
        assertFalse(statuses(early).contains(TripStatus.DEPARTED));
        assertTrue(statuses(early).contains(TripStatus.ACTIVE), "trạng thái hiện tại vẫn còn trong ô");
        assertNotNull(early.get("departNote"));

        ExtendedModelMap soon = editForm(trip(now.plusMinutes(20), TripStatus.ACTIVE));
        assertTrue(statuses(soon).contains(TripStatus.DEPARTED));
        assertNull(soon.get("departNote"));
    }

    /** POST gửi tay: từ chối trước bước lưu, nên giá vừa gõ cũng không được ghi (khuôn lỗi #24). */
    @Test
    void aCraftedEarlyDeparture_isRefusedBeforeAnythingIsSaved() {
        Trip trip = trip(now.plusHours(2), TripStatus.ACTIVE);
        Trip form = new Trip();
        form.setId(trip.getId());
        form.setStatus(TripStatus.DEPARTED);
        form.setDepartureTime(trip.getDepartureTime());
        form.setArrivalTimeExpected(trip.getArrivalTimeExpected());
        form.setTotalSeats(40);
        form.setPrice(new java.math.BigDecimal("999000"));
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        trips.updateTrip(form, route.getId(), trip.getBus().getId(), driver.getUserId(), null, null, flash);

        assertNotNull(flash.getFlashAttributes().get("error"));
        assertNull(flash.getFlashAttributes().get("success"));
        Trip after = tripRepository.findById(trip.getId()).orElseThrow();
        assertEquals(TripStatus.ACTIVE, after.getStatus());
        assertNull(after.getPrice());
    }

    private ExtendedModelMap editForm(Trip trip) {
        ExtendedModelMap model = new ExtendedModelMap();
        assertEquals("admin/trip-edit-form",
                trips.showEditTripForm(trip.getId(), model, new RedirectAttributesModelMap()));
        return model;
    }

    @SuppressWarnings("unchecked")
    private static List<TripStatus> statuses(ExtendedModelMap model) {
        return (List<TripStatus>) model.get("statuses");
    }

    @SuppressWarnings("unchecked")
    private static Map<Long, LocalDateTime> times(ExtendedModelMap model, String key) {
        return (Map<Long, LocalDateTime>) model.get(key);
    }

    /** Mỗi chuyến một xe riêng, chạy 2 giờ. */
    private Trip trip(LocalDateTime departure, TripStatus status) {
        Bus bus = new Bus();
        bus.setLicensePlate("TIMING-" + System.nanoTime());
        bus.setOdometer(1000.0);
        bus.setLastMaintenanceOdometer(1000.0);
        bus.setMaintenanceThreshold(10000.0);
        bus.setStatus(status == TripStatus.DEPARTED ? BusStatus.TRAVELING : BusStatus.READY);
        Trip trip = new Trip();
        trip.setRoute(route);
        trip.setBus(busRepository.save(bus));
        trip.setDriver(driver);
        trip.setDepartureTime(departure);
        trip.setArrivalTimeExpected(departure.plusHours(2));
        trip.setTotalSeats(40);
        trip.setStatus(status);
        return tripRepository.save(trip);
    }
}
