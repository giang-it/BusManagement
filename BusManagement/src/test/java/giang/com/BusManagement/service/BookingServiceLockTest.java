package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Booking;
import giang.com.BusManagement.domain.BookingOutcome;
import giang.com.BusManagement.domain.BusType;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.repository.BookingRepository;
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
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 9 P9-1 — khoá của BookingService giữa hai lượt đặt cùng lúc (ĐV-3, đề cương IV.2): chuyến 18:00 còn
 * đúng 1 chỗ, hai quầy cùng bán 1 vé. Quầy thứ nhất đặt xong nhưng CHƯA commit (giữ giao dịch mở); quầy thứ hai
 * phải CHỜ, rồi đọc lại thấy 40/40 và bị từ chối. Không có khoá thì quầy thứ hai không chờ, đọc 39/40 và cũng bán
 * được: 41 người có vé trên xe 40 chỗ.
 *
 * <p>Cần hai giao dịch thật trên hai luồng, nên lớp này KHÔNG mang @Transactional: dữ liệu được commit vào
 * busmanagement_test và tự xoá ở @AfterEach. Khung đặt dưới mốc 72 giờ để job 10 giây (chạy nền cả trong test)
 * không tạo chuyến thêm cho nó.
 */
@SpringBootTest
class BookingServiceLockTest {

    @Autowired private BookingService bookingService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private TripRepository tripRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private BusTypeRepository busTypeRepository;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private EntityManager em;

    private Integer typeId;
    private Long routeId;
    private Long tripId;
    private LocalDateTime slot;

    @BeforeEach
    void setUp() {
        BusType type = new BusType();
        type.setTypeName("Booking-lock " + System.nanoTime());
        type.setCapacity(40);
        typeId = busTypeRepository.save(type).getId();

        Route route = new Route();
        route.setDistanceKm(300.0);
        route.setEstimatedDuration(360);
        route.setSuitableBusType(type);
        routeId = routeRepository.save(route).getId();

        slot = LocalDate.now().plusDays(2).atTime(18, 0);
        Trip main = new Trip();
        main.setRoute(route);
        main.setDepartureTime(slot);
        main.setArrivalTimeExpected(slot.plusHours(6));
        main.setTotalSeats(40);
        main.setTicketsSold(39);
        main.setPrice(new BigDecimal("250000"));
        main.setStatus(TripStatus.ACTIVE);
        tripId = tripRepository.save(main).getId();
    }

    @AfterEach
    void cleanUp() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            em.createNativeQuery("DELETE FROM bookings WHERE route_id = :id").setParameter("id", routeId).executeUpdate();
            em.createNativeQuery("DELETE FROM trips WHERE route_id = :id").setParameter("id", routeId).executeUpdate();
            em.createNativeQuery("DELETE FROM routes WHERE id = :id").setParameter("id", routeId).executeUpdate();
            em.createNativeQuery("DELETE FROM bus_types WHERE id = :id").setParameter("id", typeId).executeUpdate();
        });
    }

    @Test
    void theSecondCounter_waitsForTheFirst_thenSeesTheTripFull_andIsRefused() throws Exception {
        CountDownLatch firstBooked = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Booking> first = pool.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                Booking booking = bookingService.bookAtCounter(routeId, slot, 1, null, null, LocalDateTime.now());
                firstBooked.countDown();
                awaitQuietly(releaseFirst); // giữ giao dịch (và khoá) mở
                return booking;
            }));
            assertTrue(firstBooked.await(20, TimeUnit.SECONDS), "quầy thứ nhất phải đặt được");

            Future<Booking> second = pool.submit(
                    () -> bookingService.bookAtCounter(routeId, slot, 1, null, null, LocalDateTime.now()));
            Thread.sleep(1500);
            assertFalse(second.isDone(), "quầy thứ hai phải chờ khoá của quầy thứ nhất, không được đọc 39/40 cũ");

            releaseFirst.countDown();
            assertEquals(BookingOutcome.BOOKED, first.get(20, TimeUnit.SECONDS).getOutcome());
            assertEquals(BookingOutcome.REFUSED, second.get(20, TimeUnit.SECONDS).getOutcome(),
                    "sau khi chờ, quầy thứ hai thấy 40/40");
        } finally {
            releaseFirst.countDown();
            pool.shutdown();
            assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));
        }

        assertEquals(40, tripRepository.findById(tripId).orElseThrow().getTicketsSold());
        List<Booking> rows = bookingRepository.findAll().stream()
                .filter(b -> b.getRoute().getId().equals(routeId)).toList();
        assertEquals(2, rows.size());
        assertEquals(1, rows.stream().filter(b -> b.getOutcome() == BookingOutcome.BOOKED).count());
        assertEquals(1, rows.stream().filter(b -> b.getOutcome() == BookingOutcome.REFUSED).count());
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
