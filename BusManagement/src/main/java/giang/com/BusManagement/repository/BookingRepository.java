package giang.com.BusManagement.repository;

import giang.com.BusManagement.domain.Booking;
import giang.com.BusManagement.domain.BookingOutcome;
import giang.com.BusManagement.domain.BookingSource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * Phase 9 — dòng đặt vé. Chỉ BookingService ghi. Các câu tổng theo khung được thêm ở đúng giai đoạn đầu tiên dùng
 * chúng (P9-3: khách ảo đã ghi; P9-4/P9-5: số bị từ chối).
 */
@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    /**
     * Phase 9 P9-3 — tổng số vé đã ghi theo khung của một nguồn, cả đặt lẫn bị từ chối: (id tuyến, đầu khung, tổng).
     * Khách ảo dùng nó để biết mỗi khung đã có bao nhiêu khách ảo đặt, trong MỘT câu cho mọi khung. Câu chọn cột,
     * không nạp entity.
     */
    @Query("SELECT b.route.id, b.slotStart, SUM(b.quantity) FROM Booking b WHERE b.source = :source "
            + "AND b.route.id IN :routeIds AND b.slotStart >= :from AND b.slotStart < :to "
            + "GROUP BY b.route.id, b.slotStart")
    List<Object[]> sumQuantityBySlot(@Param("source") BookingSource source,
            @Param("routeIds") Collection<Long> routeIds,
            @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /**
     * Phase 9 P9-4 (D1, ĐV-4) — tổng số người theo khung của một kết quả, mọi nguồn (khách ảo lẫn quầy): (id tuyến,
     * đầu khung, tổng). Dự báo dùng nó với REFUSED: khung có người bị từ chối thì nhu cầu ≥ vé + số bị từ chối. Câu
     * chọn cột, không nạp entity; ForecastService.aggregateSlots chỉ giữ các khung đã có trong dữ liệu học.
     */
    @Query("SELECT b.route.id, b.slotStart, SUM(b.quantity) FROM Booking b WHERE b.outcome = :outcome "
            + "GROUP BY b.route.id, b.slotStart")
    List<Object[]> sumQuantityBySlotWithOutcome(@Param("outcome") BookingOutcome outcome);
}
