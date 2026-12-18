package giang.com.BusManagement.repository;

import giang.com.BusManagement.domain.Bus;
import giang.com.BusManagement.domain.BusStatus;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface BusRepository extends JpaRepository<Bus, Long> {
    List<Bus> findByStatus(BusStatus status);

    @Query("SELECT DISTINCT b FROM Bus b LEFT JOIN FETCH b.busType")
    List<Bus> findAllWithBusType();

    /** Dùng cho Dashboard: đếm xe theo từng BusStatus (READY/TRAVELING/REPAIRING). */
    long countByStatus(BusStatus status);

    /** Xe có bến nhà là bến này — StationService.deleteById() từ chối xoá bến đó (lỗi #39). */
    List<Bus> findByHomeStationId(Long stationId);
}
