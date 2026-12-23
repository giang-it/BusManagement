package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.dto.AiStatsDto;
import giang.com.BusManagement.dto.DashboardOverviewDto;
import giang.com.BusManagement.repository.TripRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Lỗi #45 — tab AI của trang phân tích chỉ đếm chuyến do máy đề xuất, không đếm lịch sử mô phỏng.
 *
 * <p>HistoricalDataBackfill sinh cả chuyến tăng cường của quá khứ, cũng mang isExtraTrip = true. Khác biệt đo được:
 * đề xuất thật được tạo TRƯỚC giờ đi, chuyến mô phỏng được tạo SAU giờ đi. Trên DB thật (2026-12-23) dấu hiệu này tách
 * đúng 1.973 chuyến mô phỏng khỏi 15 đề xuất thật.
 *
 * <p>Chạy trên busmanagement_test, @Transactional nên mọi bản ghi được rollback.
 */
@SpringBootTest
@Transactional
class DashboardServiceAiStatsTest {

    @Autowired private DashboardService dashboardService;
    @Autowired private TripRepository tripRepository;
    @PersistenceContext private EntityManager entityManager;

    private final LocalDateTime now = LocalDateTime.now();

    @Test
    void simulatedHistory_isNotCounted_inAnyStatus() {
        save(TripStatus.COMPLETED, now.minusYears(1), null);
        save(TripStatus.CANCELLED, now.minusMonths(2), null);

        AiStatsDto ai = overview().getStrategic().getAiAnalytics();

        assertEquals(0, ai.getTotalSuggested());
        assertEquals(0, ai.getActivatedCount() + ai.getCancelledCount() + ai.getPendingCount());
    }

    /** Đếm đủ hai nguồn đề xuất: vòng dự báo (có forecastLoopId) và job quét 10 giây (không có). */
    @Test
    void everySuggestion_isCountedOnceInItsOwnGroup_fromBothJobs() {
        save(TripStatus.PENDING_APPROVAL, now.plusDays(2), 7L);
        save(TripStatus.PENDING_APPROVAL, now.plusDays(3), null);
        save(TripStatus.ACTIVE, now.plusDays(4), 8L);
        save(TripStatus.CANCELLED, now.plusDays(5), null);
        // Đề xuất từ tháng trước, nay đã chạy xong: vẫn là đề xuất thật vì được tạo trước giờ đi.
        createdAt(save(TripStatus.COMPLETED, now.minusDays(20), 9L), now.minusDays(25));
        save(TripStatus.COMPLETED, now.minusYears(1), null); // mô phỏng

        DashboardOverviewDto overview = overview();
        AiStatsDto ai = overview.getStrategic().getAiAnalytics();

        assertEquals(2, ai.getPendingCount());
        assertEquals(2, ai.getActivatedCount(), "đang bán + đã hoàn thành");
        assertEquals(1, ai.getCancelledCount());
        assertEquals(5, ai.getTotalSuggested());
        assertEquals(2, overview.getOperational().getAiSuggestionsPendingCount(), "thẻ KPI dùng cùng con số");
    }

    private DashboardOverviewDto overview() {
        entityManager.flush();
        entityManager.clear();
        return dashboardService.getOverview();
    }

    private Trip save(TripStatus status, LocalDateTime departure, Long loopId) {
        Trip t = new Trip();
        t.setDepartureTime(departure);
        t.setArrivalTimeExpected(departure.plusHours(4));
        t.setTotalSeats(40);
        t.setStatus(status);
        t.setExtraTrip(true);
        t.setForecastLoopId(loopId);
        return tripRepository.save(t);
    }

    /** createdAt là @CreationTimestamp, không đặt được qua entity. */
    private void createdAt(Trip trip, LocalDateTime at) {
        entityManager.flush();
        entityManager.createNativeQuery("UPDATE trips SET created_at = :at WHERE id = :id")
                .setParameter("at", at).setParameter("id", trip.getId()).executeUpdate();
    }
}
