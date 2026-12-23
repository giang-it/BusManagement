package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.RouteStation;
import giang.com.BusManagement.domain.RouteStationId;
import giang.com.BusManagement.domain.Station;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.RouteStationRepository;
import giang.com.BusManagement.repository.StationRepository;
import giang.com.BusManagement.repository.TripRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Lỗi #43 (ruling 2026-12-22, cách (a)) — tuyến đã có chuyến thì không đổi được lộ trình; muốn đi đường khác thì
 * tạo tuyến mới. Điều kiện khoá là điều kiện của guard xoá (RouteService.deleteRoute).
 *
 * Đối trọng giữ cho khoá không lan ra: các ô khác vẫn lưu, tuyến chưa có chuyến (hay chỉ có chuyến xoá mềm) vẫn
 * đổi được lộ trình.
 *
 * Chạy trên busmanagement_test (Phase 0), @Transactional nên rollback sau từng test.
 */
@SpringBootTest
@Transactional
class RouteServiceStopsLockTest {

    @Autowired private RouteService routeService;
    @Autowired private TripRepository tripRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStationRepository routeStationRepository;
    @Autowired private StationRepository stationRepository;
    @Autowired private EntityManager em;

    private Route route;
    private Long a;
    private Long b;
    private Long c;

    @BeforeEach
    void setUp() {
        a = saveStation("Bến Khoá A");
        b = saveStation("Bến Khoá B");
        c = saveStation("Bến Khoá C");
        route = new Route();
        route.setDistanceKm(120.0);
        route.setEstimatedDuration(120);
        route = routeRepository.save(route);
        addStop(a, 1);
        addStop(b, 2);
        flushAndClear();
    }

    /** Mọi trạng thái, kể cả đã hủy và đã xong: chuyến cũ cũng lấy nhãn từ lộ trình của tuyến. */
    @ParameterizedTest
    @EnumSource(TripStatus.class)
    void aRouteWithATripInAnyStatus_cannotChangeItsDestination_andNothingIsSaved(TripStatus status) {
        saveTrip(status);

        assertRefused(List.of(a, c));
    }

    @Test
    void reversingTheStops_orAddingOneInTheMiddle_isAlsoAChange() {
        saveTrip(TripStatus.ACTIVE);

        assertRefused(List.of(b, a));
        assertRefused(List.of(a, c, b));
    }

    @Test
    void aRouteWithTrips_stillSavesTheOtherFields_whenTheStopsAreTheSame() {
        saveTrip(TripStatus.ACTIVE);

        assertDoesNotThrow(() -> routeService.updateRoute(route.getId(), form(125.0, 130), List.of(a, b)));

        flushAndClear();
        Route after = routeRepository.findByIdWithStations(route.getId()).orElseThrow();
        assertEquals(125.0, after.getDistanceKm());
        assertEquals(130, after.getEstimatedDuration());
        assertEquals(List.of(a, b), savedStops());
    }

    @Test
    void aRouteWithoutTrips_canStillChangeItsStops() {
        assertNull(routeService.stopsLockReason(route.getId()));

        routeService.updateRoute(route.getId(), form(120.0, 120), List.of(a, c, b));

        flushAndClear();
        assertEquals(List.of(a, c, b), savedStops());
    }

    /** Cùng điều kiện với guard xoá: chuyến xoá mềm không tính ở cả hai lối. */
    @Test
    void theLockAndTheDeleteGuard_agree_andASoftDeletedTripCountsForNeither() {
        saveTrip(TripStatus.COMPLETED);
        assertNotNull(routeService.stopsLockReason(route.getId()));
        assertThrows(RuntimeException.class, () -> routeService.deleteRoute(route.getId()));

        em.createNativeQuery("UPDATE trips SET is_deleted = TRUE WHERE route_id = :id")
                .setParameter("id", route.getId()).executeUpdate();
        flushAndClear();

        assertNull(routeService.stopsLockReason(route.getId()));
        routeService.updateRoute(route.getId(), form(120.0, 120), List.of(a, c));
        flushAndClear();
        assertEquals(List.of(a, c), savedStops());
        assertDoesNotThrow(() -> routeService.deleteRoute(route.getId()));
    }

    // =====================================================================

    /** Từ chối, và không ô nào của lần gửi đó được lưu — kể cả quãng đường. */
    private void assertRefused(List<Long> stationIds) {
        assertThrows(IllegalArgumentException.class,
                () -> routeService.updateRoute(route.getId(), form(999.0, 999), stationIds));
        flushAndClear();
        assertEquals(List.of(a, b), savedStops());
        Route after = routeRepository.findById(route.getId()).orElseThrow();
        assertEquals(120.0, after.getDistanceKm());
        assertEquals(120, after.getEstimatedDuration());
    }

    private Route form(double km, int minutes) {
        Route form = new Route();
        form.setDistanceKm(km);
        form.setEstimatedDuration(minutes);
        return form;
    }

    private List<Long> savedStops() {
        return routeStationRepository.findByRouteIdOrderByStopOrderAsc(route.getId()).stream()
                .map(rs -> rs.getStation().getId()).toList();
    }

    private void saveTrip(TripStatus status) {
        Trip t = new Trip();
        t.setRoute(routeRepository.findById(route.getId()).orElseThrow());
        LocalDateTime departure = LocalDateTime.now().plusDays(1).withSecond(0).withNano(0);
        t.setDepartureTime(departure);
        t.setArrivalTimeExpected(departure.plusHours(2));
        t.setTotalSeats(22);
        t.setPrice(new BigDecimal("100000"));
        t.setStatus(status);
        tripRepository.save(t);
        flushAndClear();
    }

    private Long saveStation(String name) {
        Station s = new Station();
        s.setStationName(name);
        return stationRepository.save(s).getId();
    }

    private void addStop(Long stationId, int order) {
        RouteStation rs = new RouteStation();
        rs.setId(new RouteStationId(route.getId(), stationId));
        rs.setRoute(route);
        rs.setStation(stationRepository.findById(stationId).orElseThrow());
        rs.setStopOrder(order);
        routeStationRepository.save(rs);
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }
}
