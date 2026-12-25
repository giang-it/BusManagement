package giang.com.BusManagement.controller.admin;

import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.TripRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.ExtendedModelMap;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * LD-10 (docs/development/long_schedule_decisions.md): lịch thường lệ dài 45 ngày, nên hai nơi từng liệt kê mọi chuyến
 * đang mở bán nay chỉ mời những ngày gần — danh sách chuyến (đổi được) và ô chọn chuyến của form sự cố.
 *
 * <p>Test gọi thẳng controller trong Spring context, như AdminTripManagementEditFormPeopleTest. Chạy trên
 * busmanagement_test, @Transactional nên mọi bản ghi được rollback sau từng test.
 */
@SpringBootTest
@Transactional
class LongScheduleListsTest {

    @Autowired private AdminTripManagementController tripController;
    @Autowired private AdminIncidentController incidentController;
    @Autowired private TripRepository tripRepository;
    @Autowired private RouteRepository routeRepository;

    private Route route;
    private Trip lastDayShown;
    private Trip firstDayHidden;
    private Trip inThreeWeeks;
    private Trip farAway;
    private Trip pendingFarAway;

    @BeforeEach
    void setUp() {
        route = new Route();
        route.setDistanceKm(300.0);
        route.setEstimatedDuration(240);
        route = routeRepository.save(route);

        lastDayShown = trip(7, 23, TripStatus.ACTIVE);
        firstDayHidden = trip(8, 0, TripStatus.ACTIVE);
        inThreeWeeks = trip(21, 6, TripStatus.ACTIVE);
        farAway = trip(44, 6, TripStatus.ACTIVE);
        pendingFarAway = trip(44, 12, TripStatus.PENDING_APPROVAL);
    }

    @Test
    void theTripList_showsTripsOnSaleForSevenDays_andSaysHowManyAreHidden() {
        ExtendedModelMap model = new ExtendedModelMap();
        tripController.listAllTrips(model);

        List<Trip> shown = trips(model, "trips");
        assertTrue(shown.contains(lastDayShown), "chuyến muộn nhất của ngày thứ 7 vẫn hiện");
        assertFalse(shown.contains(firstDayHidden));
        assertFalse(shown.contains(farAway));
        assertTrue(shown.contains(pendingFarAway), "chuyến chờ duyệt cần Admin xử lý nên không bao giờ bị ẩn");
        assertEquals(tripRepository.count() - shown.size(), ((Number) model.get("hiddenCount")).longValue());
        assertEquals(LocalDate.now().plusDays(7), model.get("lastShown"));
    }

    @Test
    void theTripList_showsThirtyDaysOrEverything_whenAsked_andFallsBackOnAnUnknownValue() {
        assertTrue(filtered(30).contains(inThreeWeeks));
        assertFalse(filtered(30).contains(farAway));
        assertTrue(filtered(0).containsAll(List.of(lastDayShown, firstDayHidden, inThreeWeeks, farAway, pendingFarAway)));
        assertFalse(filtered(999).contains(firstDayHidden), "giá trị lạ dùng mặc định 7 ngày");
    }

    @Test
    void theIncidentForm_offersTripsOfTheComingSevenDaysOnly() {
        ExtendedModelMap model = new ExtendedModelMap();
        incidentController.showCreateForm(model);

        List<Trip> offered = trips(model, "trips");
        Trip tomorrow = trip(1, 6, TripStatus.ACTIVE);
        assertFalse(offered.contains(firstDayHidden));
        assertFalse(offered.contains(farAway));

        ExtendedModelMap again = new ExtendedModelMap();
        incidentController.showCreateForm(again);
        assertTrue(trips(again, "trips").contains(tomorrow));
    }

    private List<Trip> filtered(int ahead) {
        ExtendedModelMap model = new ExtendedModelMap();
        tripController.filterTrips("", null, ahead, model);
        return trips(model, "trips");
    }

    @SuppressWarnings("unchecked")
    private static List<Trip> trips(ExtendedModelMap model, String key) {
        return (List<Trip>) model.get(key);
    }

    private Trip trip(int daysFromNow, int hour, TripStatus status) {
        LocalDateTime departure = LocalDate.now().plusDays(daysFromNow).atTime(hour, 0);
        Trip trip = new Trip();
        trip.setRoute(route);
        trip.setDepartureTime(departure);
        trip.setArrivalTimeExpected(departure.plusHours(4));
        trip.setPrice(new BigDecimal("150000"));
        trip.setTotalSeats(40);
        trip.setTicketsSold(0);
        trip.setStatus(status);
        return tripRepository.save(trip);
    }
}
