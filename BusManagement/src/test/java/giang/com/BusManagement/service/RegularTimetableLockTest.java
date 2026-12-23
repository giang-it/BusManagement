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
import giang.com.BusManagement.dto.RegularTimetableRunDto;
import giang.com.BusManagement.repository.BusRepository;
import giang.com.BusManagement.repository.BusTypeRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.RouteStationRepository;
import giang.com.BusManagement.repository.StationRepository;
import giang.com.BusManagement.repository.TripRepository;
import giang.com.BusManagement.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lỗi #42 — hai lần xếp lịch thường lệ chạy chồng nhau. Trước bản sửa, cả hai đọc "khung còn trống" trước khi lần
 * kia commit, rồi cùng tạo: mỗi khung hai chuyến chính, cùng xe, cùng tài xế (bản sao DB thật 18/12: 36/36 khung).
 * Sau bản sửa: nút "Tạo lịch" gặp một lần đang chạy thì bị từ chối ngay; job đêm thì chờ lần đó commit xong rồi mới
 * đọc, và thấy mọi khung đã có chuyến.
 *
 * <p>Để hai lần chồng nhau THẬT mà không thêm móc thử nào vào code chạy: test giữ một khoá ghi của InnoDB trên khoảng
 * id phía sau mọi chuyến đang có ({@code SELECT … FOR UPDATE}), nên lần xếp thứ nhất dừng ở câu INSERT chuyến đầu
 * tiên, tức SAU khi đã đọc các khung đã có. Test chờ tới khi MySQL báo có giao dịch đang chờ khoá
 * ({@code information_schema.innodb_trx}) rồi mới gửi lần thứ hai: đúng thời điểm của lỗi.
 *
 * <p>Cần giao dịch thật trên nhiều luồng, nên lớp này KHÔNG mang @Transactional: dữ liệu được commit vào
 * busmanagement_test và tự xoá ở @AfterEach — cùng khuôn BookingServiceLockTest. Cặp tuyến giống
 * RegularTimetableServiceTest (100 km, 2 giờ, xe 22 chỗ, giá lịch sử ở cả ba giờ); lịch tạo cho NGÀY MAI.
 */
@SpringBootTest
class RegularTimetableLockTest {

    private static final LocalDate TOMORROW = LocalDate.now().plusDays(1);

    @Autowired private RegularTimetableService service;
    @Autowired private TripRepository tripRepository;
    @Autowired private BusRepository busRepository;
    @Autowired private BusTypeRepository busTypeRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStationRepository routeStationRepository;
    @Autowired private StationRepository stationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcTemplate jdbc;

    private final List<Long> stationIds = new ArrayList<>();
    private final List<Long> routeIds = new ArrayList<>();
    private final List<Long> busIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();
    private Integer typeId;
    private Route out;
    private Route back;
    private List<Long> configuredBefore;

    @BeforeEach
    void setUp() {
        Station home = station("Bến nhà KL");
        Station far = station("Bến xa KL");
        BusType type = new BusType();
        type.setTypeName("KL 22 " + System.nanoTime());
        type.setCapacity(22);
        type = busTypeRepository.save(type);
        typeId = type.getId();
        out = route(home, far, type);
        back = route(far, home, type);
        for (Route route : List.of(out, back)) {
            for (int hour : List.of(6, 12, 18)) {
                price(route, hour);
            }
        }
        bus("KL-A", 100, type, home);
        bus("KL-B", 200, type, home);
        for (int i = 1; i <= 3; i++) {
            person(i, home);
        }
        configuredBefore = target().routeIds;
        target().routeIds = List.of(out.getId(), back.getId());
    }

    @AfterEach
    void cleanUp() {
        target().routeIds = configuredBefore;
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (Long routeId : routeIds) {
                jdbc.update("DELETE FROM trip_co_drivers WHERE trip_id IN (SELECT id FROM trips WHERE route_id = ?)",
                        routeId);
                jdbc.update("DELETE FROM trips WHERE route_id = ?", routeId);
                jdbc.update("DELETE FROM route_stations WHERE route_id = ?", routeId);
                jdbc.update("DELETE FROM routes WHERE id = ?", routeId);
            }
            busIds.forEach(id -> jdbc.update("DELETE FROM buses WHERE id = ?", id));
            userIds.forEach(id -> jdbc.update("DELETE FROM drivers WHERE user_id = ?", id));
            userIds.forEach(id -> jdbc.update("DELETE FROM users WHERE id = ?", id));
            stationIds.forEach(id -> jdbc.update("DELETE FROM stations WHERE id = ?", id));
            jdbc.update("DELETE FROM bus_types WHERE id = ?", typeId);
        });
    }

    @Test
    void whileOneRunIsCreatingTrips_theButtonIsRefused_theJobWaits_andEverySlotGetsOneMainTrip() throws Exception {
        long nextTripId = jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) + 1 FROM trips", Long.class);
        CountDownLatch dbLocked = new CountDownLatch(1);
        CountDownLatch releaseDb = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(3);
        try {
            // Khoá ghi trên khoảng id ≥ nextTripId: mọi INSERT chuyến mới phải chờ giao dịch này.
            pool.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                jdbc.queryForList("SELECT id FROM trips WHERE id >= ? FOR UPDATE", nextTripId);
                dbLocked.countDown();
                awaitQuietly(releaseDb);
            }));
            assertTrue(dbLocked.await(20, TimeUnit.SECONDS), "chưa giữ được khoá ghi");

            Future<RegularTimetableRunDto> first = pool.submit(() -> service.generate(TOMORROW, 1));
            awaitALockWait();

            assertThrows(IllegalStateException.class, () -> service.generate(TOMORROW, 1),
                    "nút bấm lần hai trong lúc lần thứ nhất đang tạo chuyến phải bị từ chối");

            Future<RegularTimetableRunDto> job = pool.submit(() -> service.generateWaiting(TOMORROW, 1));
            Thread.sleep(1500);
            assertFalse(job.isDone(), "job đêm phải chờ lần xếp đang chạy, không đọc khung trước lúc nó commit");

            releaseDb.countDown();
            RegularTimetableRunDto firstRun = first.get(60, TimeUnit.SECONDS);
            RegularTimetableRunDto jobRun = job.get(60, TimeUnit.SECONDS);
            assertEquals(6, firstRun.getCreated() + firstRun.getPending(), "hai chiều × 06/12/18");
            assertEquals(0, jobRun.getCreated() + jobRun.getPending(), "job đọc sau khi lần thứ nhất đã commit");
            assertEquals(6, jobRun.getSkippedExisting());
        } finally {
            releaseDb.countDown();
            pool.shutdown();
            assertTrue(pool.awaitTermination(60, TimeUnit.SECONDS));
        }

        List<Map<String, Object>> slots = jdbc.queryForList(
                "SELECT route_id, departure_time, COUNT(*) AS n FROM trips WHERE route_id IN (?, ?) "
                        + "AND is_extra_trip = false AND departure_time >= ? AND departure_time < ? "
                        + "GROUP BY route_id, departure_time",
                out.getId(), back.getId(), TOMORROW.atStartOfDay(), TOMORROW.plusDays(1).atStartOfDay());
        assertEquals(6, slots.size(), "mỗi khung của ngày mai có chuyến chính");
        for (Map<String, Object> slot : slots) {
            assertEquals(1L, ((Number) slot.get("n")).longValue(), "đúng một chuyến chính: " + slot);
        }
    }

    // =====================================================================

    /** Chờ tới khi MySQL báo một giao dịch đang chờ khoá — lần xếp thứ nhất đã đọc khung và dừng ở INSERT. */
    private void awaitALockWait() throws InterruptedException {
        for (int i = 0; i < 200; i++) {
            Integer waiting = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.innodb_trx WHERE trx_state = 'LOCK WAIT'", Integer.class);
            if (waiting != null && waiting > 0) {
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("lần xếp thứ nhất không dừng ở câu INSERT chuyến trong 20 giây");
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(90, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** service là proxy của Spring; cấu hình tuyến phải gán vào đối tượng thật bên trong. */
    private RegularTimetableService target() {
        return AopTestUtils.getTargetObject(service);
    }

    private Station station(String name) {
        Station s = new Station();
        s.setStationName(name);
        s = stationRepository.save(s);
        stationIds.add(s.getId());
        return s;
    }

    private Route route(Station from, Station to, BusType type) {
        Route r = new Route();
        r.setDistanceKm(100.0);
        r.setEstimatedDuration(120);
        r.setSuitableBusType(type);
        Route saved = routeRepository.save(r);
        routeIds.add(saved.getId());
        stop(saved, from, 1);
        stop(saved, to, 2);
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

    /** Giá vé lịch sử: một chuyến COMPLETED 10 ngày trước, không xe, không người (không đổi vị trí ai). */
    private void price(Route route, int hour) {
        LocalDateTime departure = LocalDate.now().minusDays(10).atTime(hour, 0);
        Trip t = new Trip();
        t.setRoute(route);
        t.setDepartureTime(departure);
        t.setArrivalTimeExpected(departure.plusMinutes(120));
        t.setStatus(TripStatus.COMPLETED);
        t.setTotalSeats(22);
        t.setPrice(new BigDecimal("100000"));
        tripRepository.save(t);
    }

    private void bus(String plate, double kmSinceMaintenance, BusType type, Station home) {
        Bus b = new Bus();
        b.setLicensePlate(plate + "-" + System.nanoTime() % 100000);
        b.setBusType(type);
        b.setLastMaintenanceOdometer(1000.0);
        b.setOdometer(1000.0 + kmSinceMaintenance);
        b.setMaintenanceThreshold(10000.0);
        b.setStatus(BusStatus.READY);
        b.setHomeStation(home);
        busIds.add(busRepository.save(b).getId());
    }

    private void person(int i, Station home) {
        User user = new User();
        user.setUsername("kl-driver-" + i + "-" + System.nanoTime());
        user.setFullName("Tài xế KL " + i);
        user.setPassword("x");
        user.setRole(Role.ROLE_DRIVER);
        Driver d = new Driver();
        d.setUser(user);
        d.setLicenseNumber("KL-" + i + "-" + System.nanoTime() % 100000);
        d.setExperienceYears(5);
        d.setTotalDrivingHours24h(0.0);
        d.setIsActive(true);
        d.setLicenseExpiryDate(LocalDate.now().plusYears(1));
        d.setHomeStation(home);
        user.setDriver(d);
        userIds.add(userRepository.save(user).getId());
    }
}
