package giang.com.BusManagement.repository;

import giang.com.BusManagement.domain.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Phase 9 — dòng đặt vé. Chỉ BookingService ghi. Các câu tổng theo khung (khách ảo đã đặt cho P9-3, số bị từ
 * chối cho D1 và bảng đo ở P9-4, P9-5) thêm vào đây ở đúng giai đoạn dùng chúng.
 */
@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {
}
