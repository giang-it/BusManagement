package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Booking;
import giang.com.BusManagement.domain.BookingOutcome;
import giang.com.BusManagement.domain.BusType;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.repository.BusTypeRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.TripRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 9 P9-2 — các cổng của TripService đếm vé MỚI NHẤT chứ không tin bản chuyến đã nạp (ĐV-3, F-1, F-4 trong
 * docs/development/booking_decisions.md). Kịch bản chung: một giao dịch nạp chuyến (như form Sửa, nút Hủy, nút Xoá,
 * bảng điều hành đều làm), rồi một quầy khác bán thêm 1 vé và commit, rồi giao dịch kia mới thực hiện lệnh:
 * <ul>
 * <li>Hủy: phải bị chặn (bản đã nạp còn tưởng 0 vé);</li>
 * <li>Xoá: phải bị chặn (F-4);</li>
 * <li>Sửa số ghế xuống 39 khi đã bán 40: phải bị chặn bằng số 40, không phải số 39 đã nạp (F-1);</li>
 * <li>Đổi trạng thái (Xuất phát): không được ghi lại số vé cũ, tức không xoá mất vé vừa bán (@DynamicUpdate);</li>
 * <li>Đổi giờ, đổi tuyến (lỗi #38): phải bị chặn — chuyến vừa có vé là chuyến bị ràng buộc — và không ô nào được
 * ghi.</li>
 * </ul>
 *
 * <p>Cần hai giao dịch thật, nên lớp này KHÔNG mang @Transactional: dữ liệu được commit vào busmanagement_test và
 * tự xoá ở @AfterEach. Khung đặt dưới mốc 72 giờ để job 10 giây (chạy nền cả trong test) không chen vào.
 */
@SpringBootTest
class TripServiceTicketGuardTest {

    @Autowired private TripService tripService;
    @Autowired private BookingService bookingService;
    @Autowired private TripRepository tripRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private BusTypeRepository busTypeRepository;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private EntityManager em;

    private Integer typeId;
    private Route route;
    private Route otherRoute;
    private LocalDateTime slot;

    @BeforeEach
    void setUp() {
        BusType type = new BusType();
        type.setTypeName("Ticket-guard " + System.nanoTime());
        type.setCapacity(40);
        type = busTypeRepository.save(type);
        typeId = type.getId();

        Route r = new Route();
        r.setDistanceKm(300.0);
        r.setEstimatedDuration(360);
        r.setSuitableBusType(type);
        route = routeRepository.save(r);
        slot = LocalDate.now().plusDays(2).atTime(18, 0);
    }

    @AfterEach
    void cleanUp() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Long id = route.getId();
            em.createNativeQuery("DELETE FROM bookings WHERE route_id = :id").setParameter("id", id).executeUpdate();
            em.createNativeQuery("DELETE FROM trips WHERE route_id = :id").setParameter("id", id).executeUpdate();
            em.createNativeQuery("DELETE FROM routes WHERE id = :id").setParameter("id", id).executeUpdate();
            if (otherRoute != null) {
                em.createNativeQuery("DELETE FROM routes WHERE id = :id").setParameter("id", otherRoute.getId())
                        .executeUpdate();
            }
            em.createNativeQuery("DELETE FROM bus_types WHERE id = :id").setParameter("id", typeId).executeUpdate();
        });
    }

    @Test
    void cancelling_isRefused_whenATicketWasSoldAfterTheTripWasLoaded() {
        Long id = activeTrip(40, 0);

        String message = inTransaction(status -> {
            Trip loaded = tripRepository.findById(id).orElseThrow();
            sellOneTicketFromAnotherCounter();
            assertEquals(0, loaded.getTicketsSold(), "bản đã nạp vẫn tưởng 0 vé");
            assertNull(tripService.cancelRefusalReason(loaded), "nên lớp mời vẫn mời Hủy — lớp chặn phải đếm lại");
            IllegalStateException refused = assertThrows(IllegalStateException.class,
                    () -> tripService.updateTripStatus(id, TripStatus.CANCELLED));
            status.setRollbackOnly();
            return refused.getMessage();
        });

        assertTrue(message.contains("đã có 1 vé"), message);
        Trip after = tripRepository.findById(id).orElseThrow();
        assertEquals(TripStatus.ACTIVE, after.getStatus());
        assertEquals(1, after.getTicketsSold());
    }

    @Test
    void deleting_isRefused_whenATicketWasSoldAfterTheTripWasLoaded() {
        Long id = activeTrip(40, 0);

        String message = inTransaction(status -> {
            tripRepository.findById(id).orElseThrow();
            sellOneTicketFromAnotherCounter();
            IllegalStateException refused = assertThrows(IllegalStateException.class,
                    () -> tripService.deleteTrip(id));
            status.setRollbackOnly();
            return refused.getMessage();
        });

        assertTrue(message.contains("đã có 1 vé"), message);
        assertTrue(tripRepository.findById(id).isPresent(), "chuyến có vé không được bị xoá mềm");
    }

    @Test
    void editingTheSeats_isCheckedAgainstTheLatestCount_notTheLoadedOne() {
        Long id = activeTrip(40, 39);

        String message = inTransaction(status -> {
            Trip loaded = tripRepository.findById(id).orElseThrow();
            TripService.EditBaseline before = TripService.EditBaseline.of(loaded);
            sellOneTicketFromAnotherCounter(); // 40/40
            loaded.setTotalSeats(39); // hợp lệ nếu tin số 39 đã nạp
            IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                    () -> tripService.updateManualTrip(loaded, before));
            status.setRollbackOnly();
            return refused.getMessage();
        });

        assertTrue(message.contains("số vé đã bán (40)"), message);
        Trip after = tripRepository.findById(id).orElseThrow();
        assertEquals(40, after.getTotalSeats());
        assertEquals(40, after.getTicketsSold());
    }

    @Test
    void changingTheStatus_doesNotWriteBackTheLoadedTicketCount() {
        Long id = activeTrip(40, 39);

        inTransaction(status -> {
            Trip loaded = tripRepository.findById(id).orElseThrow();
            sellOneTicketFromAnotherCounter(); // 40/40 đã commit
            tripService.updateTripStatus(id, TripStatus.DEPARTED, slot); // tới giờ đi; bản đã nạp vẫn mang 39
            assertEquals(39, loaded.getTicketsSold());
            return null;
        });

        Trip after = tripRepository.findById(id).orElseThrow();
        assertEquals(TripStatus.DEPARTED, after.getStatus());
        assertEquals(40, after.getTicketsSold(), "vé bán giữa lúc nạp và lúc lưu không được mất");
    }

    /**
     * Lỗi #38: chuyến đã có vé giữ nguyên giờ — mỗi vé ghi khung giờ lúc khách mua. Bản đã nạp còn 0 vé nên lớp mời
     * vẫn mở ô giờ; lần lưu đếm lại dưới khoá, thấy vé vừa bán, và từ chối trước khi ghi gì.
     */
    @Test
    void movingTheDeparture_isRefused_whenATicketWasSoldAfterTheTripWasLoaded() {
        Long id = activeTrip(40, 0);

        String message = inTransaction(status -> {
            Trip loaded = tripRepository.findById(id).orElseThrow();
            TripService.EditBaseline before = TripService.EditBaseline.of(loaded);
            assertNull(tripService.routeTimeLockReason(loaded), "chuyến 0 vé ngoài vòng: ô giờ còn mở");
            sellOneTicketFromAnotherCounter();
            loaded.setDepartureTime(slot.plusHours(2));
            loaded.setArrivalTimeExpected(slot.plusHours(8));
            IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                    () -> tripService.updateManualTrip(loaded, before));
            status.setRollbackOnly();
            return refused.getMessage();
        });

        assertTrue(message.contains("đã có 1 vé") && message.contains("Chưa có thay đổi nào được lưu"), message);
        Trip after = tripRepository.findById(id).orElseThrow();
        assertEquals(slot, after.getDepartureTime());
        assertEquals(slot.plusHours(6), after.getArrivalTimeExpected());
        assertEquals(1, after.getTicketsSold());
    }

    /**
     * Lỗi #38: chuyến đã có vé giữ nguyên tuyến. Xe và kíp không bị khoá (xe hỏng thì đổi — ĐV-3); lần lưu bị từ chối
     * không ghi cả ô giá đi kèm.
     */
    @Test
    void changingTheRoute_ofATripWithTickets_isRefused_andNothingIsSaved() {
        Long id = activeTrip(40, 3);
        Route r = new Route();
        r.setDistanceKm(120.0);
        r.setEstimatedDuration(150);
        otherRoute = routeRepository.save(r);

        String message = inTransaction(status -> {
            Trip loaded = tripRepository.findById(id).orElseThrow();
            TripService.EditBaseline before = TripService.EditBaseline.of(loaded);
            assertNotNull(tripService.routeTimeLockReason(loaded), "lớp mời: ô tuyến, giờ chỉ đọc");
            assertNull(tripService.crewLockReason(loaded), "chuyến có vé ngoài vòng: xe và kíp vẫn đổi được");
            loaded.setRoute(otherRoute);
            loaded.setPrice(new BigDecimal("300000"));
            IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                    () -> tripService.updateManualTrip(loaded, before));
            status.setRollbackOnly();
            return refused.getMessage();
        });

        assertTrue(message.contains("đã có 3 vé"), message);
        Trip after = tripRepository.findById(id).orElseThrow();
        assertEquals(route.getId(), after.getRoute().getId());
        assertEquals(0, new BigDecimal("250000").compareTo(after.getPrice()), "không ô nào được ghi");
    }

    // ── fixture ─────────────────────────────────────────────────────────────

    private Long activeTrip(int seats, int sold) {
        Trip t = new Trip();
        t.setRoute(route);
        t.setDepartureTime(slot);
        t.setArrivalTimeExpected(slot.plusHours(6));
        t.setTotalSeats(seats);
        t.setTicketsSold(sold);
        t.setPrice(new BigDecimal("250000"));
        t.setStatus(TripStatus.ACTIVE);
        return tripRepository.save(t).getId();
    }

    private <T> T inTransaction(Function<TransactionStatus, T> work) {
        return new TransactionTemplate(transactionManager).execute(work::apply);
    }

    /** Một quầy khác bán 1 vé vào khung, trong giao dịch riêng trên luồng riêng, và commit. */
    private void sellOneTicketFromAnotherCounter() {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Booking booking = pool.submit(() -> bookingService.bookAtCounter(route.getId(), slot, 1, null, null,
                    LocalDateTime.now())).get(30, TimeUnit.SECONDS);
            assertEquals(BookingOutcome.BOOKED, booking.getOutcome());
        } catch (Exception e) {
            throw new IllegalStateException("quầy kia không bán được", e);
        } finally {
            pool.shutdownNow();
        }
    }
}
