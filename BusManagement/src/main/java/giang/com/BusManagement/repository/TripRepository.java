package giang.com.BusManagement.repository;

import giang.com.BusManagement.domain.Bus;
import giang.com.BusManagement.domain.Driver;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Repository
public interface TripRepository extends JpaRepository<Trip, Long> {

       // =========================================================================
       // TRUY VẤN CƠ BẢN
       // =========================================================================

       /** Tìm chuyến theo trạng thái */
       List<Trip> findByStatus(TripStatus status);

       /**
        * Tìm chuyến theo trạng thái với Route được load EAGER bằng JOIN FETCH.
        * Dùng cho scanAndSuggestExtraTrips() để tránh LazyInitializationException
        * khi truy cập trip.getRoute() bên ngoài session.
        */
       @Query("SELECT t FROM Trip t JOIN FETCH t.route WHERE t.status = :status")
       List<Trip> findByStatusWithRoute(@Param("status") TripStatus status);

       /** Đếm số chuyến theo trạng thái (dùng cho Dashboard) */
       long countByStatus(TripStatus status);

       // =========================================================================
       // TRUY VẤN VỚI JOIN FETCH (tránh N+1 problem)
       // =========================================================================

       /**
        * Chuyến cho trang danh sách chuyến xe, với đầy đủ relationships (route, bus,
        * driver, assistant, coDrivers) — xem TripService.getTripsForList.
        *
        * Thay cho findAllWithDetails() (nạp TẤT CẢ chuyến): với lịch sử mô phỏng từ
        * 2023 (~21 nghìn chuyến) trang đó sẽ nặng ~80 MB (QĐ-12). Hai điều kiện:
        * - status IN :statuses — bộ lọc trạng thái của trang (mọi trạng thái nếu
        *   không lọc);
        * - chuyến CHƯA kết thúc vào hết, bất kể ngày; chuyến ĐÃ kết thúc
        *   (:finishedStatuses) chỉ khi khởi hành từ :since trở đi.
        * Mới nhất lên đầu, cùng tiền lệ findRunningAndRecentTrips.
        */
       @Query("""
                     SELECT DISTINCT t FROM Trip t
                     LEFT JOIN FETCH t.route r
                     LEFT JOIN FETCH t.bus b
                     LEFT JOIN FETCH b.busType
                     LEFT JOIN FETCH t.driver d
                     LEFT JOIN FETCH d.user
                     LEFT JOIN FETCH t.assistant a
                     LEFT JOIN FETCH a.user
                     LEFT JOIN FETCH t.coDrivers cd
                     WHERE t.status IN :statuses
                       AND (t.status NOT IN :finishedStatuses OR t.departureTime >= :since)
                     ORDER BY t.departureTime DESC
                     """)
       List<Trip> findForTripList(@Param("statuses") Collection<TripStatus> statuses,
                     @Param("finishedStatuses") Collection<TripStatus> finishedStatuses,
                     @Param("since") LocalDateTime since);

       /**
        * Lấy chuyến theo trạng thái với đầy đủ relationships.
        * Dùng cho lọc và trang pending-trips.
        */
       @Query("""
                     SELECT DISTINCT t FROM Trip t
                     LEFT JOIN FETCH t.route r
                     LEFT JOIN FETCH t.bus b
                     LEFT JOIN FETCH b.busType
                     LEFT JOIN FETCH t.driver d
                     LEFT JOIN FETCH d.user
                     LEFT JOIN FETCH t.assistant a
                     LEFT JOIN FETCH a.user
                     LEFT JOIN FETCH t.coDrivers cd
                     WHERE t.status = :status
                     """)
       List<Trip> findByStatusWithDetails(@Param("status") TripStatus status);

       @Query("""
                     SELECT DISTINCT t FROM Trip t
                     LEFT JOIN FETCH t.route r
                     LEFT JOIN FETCH t.bus b
                     LEFT JOIN FETCH b.busType
                     LEFT JOIN FETCH t.driver d
                     LEFT JOIN FETCH d.user
                     LEFT JOIN FETCH t.assistant a
                     LEFT JOIN FETCH a.user
                     LEFT JOIN FETCH t.coDrivers cd
                     WHERE t.id = :id
                     """)
       java.util.Optional<Trip> findByIdWithDetails(@Param("id") Long id);

       // @Query("SELECT COUNT(t) FROM Trip t WHERE " +
       // "(t.driver.user.id = :userId OR :userId MEMBER OF t.coDrivers) " +
       // "AND t.id != :currentTripId " +
       // "AND t.status != 'CANCELLED' " +
       // "AND ((t.departureTime < :end AND t.arrivalTimeExpected > :start))")
       // long countBusyTripsByUserId(@Param("userId") Long userId,
       // @Param("currentTripId") Long currentTripId,
       // @Param("start") LocalDateTime start,
       // @Param("end") LocalDateTime end);

       // =========================================================================
       // KIỂM TRA TRÙNG LỊCH (dùng khi máy tự phân công)
       // =========================================================================

       // Chống trùng chuyến tăng cường của job 10 giây: từ route pairs CT8c xét theo KHUNG —
       // existsPendingExtraInSlot (cuối file) thay cho existsByOriginalTripAndStatusIn theo chuyến gốc.

       /**
        * Kiểm tra tài xế có đang bận với tư cách TÀI XẾ CHÍNH (cột driver) trong khoảng
        * thời gian không. Vai tài xế phụ là câu riêng existsOverlappingTripForCoDriver
        * (cuối file): gộp "OR cd = :driver" qua coDrivers làm MySQL quét cả bảng trips (lỗi #35).
        * Bao gồm cả khoảng nghỉ 30 phút ở hai đầu (được thêm ở tầng service).
        */
       @Query("SELECT COUNT(t) > 0 FROM Trip t " +
                     "WHERE t.driver = :driver " +
                     "AND t.status IN :statuses " +
                     "AND (:excludeTripId IS NULL OR t.id <> :excludeTripId) " +
                     "AND (t.departureTime < :windowEnd AND t.arrivalTimeExpected > :windowStart)")
       boolean existsOverlappingTripForDriver(
                     @Param("driver") Driver driver,
                     @Param("statuses") List<TripStatus> statuses,
                     @Param("windowStart") LocalDateTime windowStart,
                     @Param("windowEnd") LocalDateTime windowEnd,
                     @Param("excludeTripId") Long excludeTripId);

       /**
        * [MỚI] Kiểm tra tài xế có đang bận (với tư cách PHỤ XE) trong khoảng thời gian
        * không.
        * Cần thiết để tránh gán một người vừa là phụ xe ở chuyến này
        * vừa là tài xế/phụ xe ở chuyến khác cùng khung giờ.
        */
       @Query("SELECT COUNT(t) > 0 FROM Trip t " +
                     "WHERE t.assistant = :driver " +
                     "AND t.status IN :statuses " +
                     "AND (:excludeTripId IS NULL OR t.id <> :excludeTripId) " +
                     "AND (t.departureTime < :windowEnd AND t.arrivalTimeExpected > :windowStart)")
       boolean existsOverlappingTripForAssistant(
                     @Param("driver") Driver driver,
                     @Param("statuses") List<TripStatus> statuses,
                     @Param("windowStart") LocalDateTime windowStart,
                     @Param("windowEnd") LocalDateTime windowEnd,
                     @Param("excludeTripId") Long excludeTripId);

       /**
        * [MỚI] Kiểm tra xe có đang được gán cho chuyến nào trong khoảng thời gian
        * không.
        * Bao gồm buffer chuẩn bị xe (được thêm ở tầng service).
        * Dùng toán tử so sánh chặt (</>), khớp với existsOverlappingTripForDriver()/
        * existsOverlappingTripForAssistant() — hai khoảng thời gian chỉ được coi là
        * "trùng" khi thực sự giao nhau; chạm đúng biên (VD: chuyến khác khởi hành
        * đúng lúc buffer của chuyến này kết thúc) là đủ khoảng đệm, không bị chặn.
        */
       @Query("SELECT COUNT(t) > 0 FROM Trip t WHERE t.bus = :bus AND t.status IN :statuses " +
                     "AND t.departureTime < :end AND t.arrivalTimeExpected > :start " +
                     "AND (:excludeTripId IS NULL OR t.id <> :excludeTripId)")
       boolean existsOverlappingTripForBus(
                     @Param("bus") Bus bus,
                     @Param("statuses") Collection<TripStatus> statuses,
                     @Param("start") LocalDateTime start,
                     @Param("end") LocalDateTime end,
                     @Param("excludeTripId") Long excludeTripId);

       /**
        * Các chuyến khởi hành trong một ngày mà người này là TÀI XẾ CHÍNH (để tính giờ lái/ngày).
        * Vai tài xế phụ và phụ xe là hai câu riêng ở cuối file; TripService.tripsOfPersonOnDate hợp
        * ba câu (lỗi #35). FETCH coDrivers không lọc, nên collection đủ mọi tài xế phụ.
        */
       @Query("SELECT DISTINCT t FROM Trip t " +
                     "LEFT JOIN FETCH t.coDrivers " +
                     "WHERE t.driver = :driver " +
                     "AND t.status IN :statuses " +
                     "AND (:excludeTripId IS NULL OR t.id <> :excludeTripId) " +
                     "AND (t.departureTime >= :startOfDay AND t.departureTime < :endOfDay)")
       List<Trip> findTripsForDriverOnDate(
                     @Param("driver") Driver driver,
                     @Param("statuses") List<TripStatus> statuses,
                     @Param("startOfDay") LocalDateTime startOfDay,
                     @Param("endOfDay") LocalDateTime endOfDay,
                     @Param("excludeTripId") Long excludeTripId);

       // =========================================================================
       // TRUY VẤN BỔ SUNG
       // =========================================================================

       /**
        * Tìm chuyến trong khoảng thời gian theo trạng thái (dùng cho máy quét nhu cầu
        * cao)
        */
       List<Trip> findByDepartureTimeBetweenAndStatus(
                     LocalDateTime start, LocalDateTime end, TripStatus status);

       // 1. Kiểm tra xem tài xế có bận bất kỳ vai trò nào (Lái chính, Lái phụ, Phụ xe)
       // trong khung giờ này không
       @Query("SELECT COUNT(t) FROM Trip t " +
                     "LEFT JOIN t.coDrivers cd " +
                     "WHERE (t.driver.userId = :driverId " +
                     "   OR t.assistant.userId = :driverId " +
                     "   OR cd.userId = :driverId) " +
                     "AND t.status <> 'CANCELLED' " +
                     "AND (:excludeTripId IS NULL OR t.id <> :excludeTripId) " +
                     "AND (t.departureTime < :end AND t.arrivalTimeExpected > :start)")
       Long countBusyTripsAnyRole(@Param("driverId") Long driverId,
                     @Param("start") LocalDateTime start,
                     @Param("end") LocalDateTime end,
                     @Param("excludeTripId") Long excludeTripId);

       // 2. Lấy TẤT CẢ các chuyến xe mà tài xế tham gia trong ngày (ở mọi vai trò) để
       // tính tổng giờ làm việc
       @Query("SELECT DISTINCT t FROM Trip t " +
                     "LEFT JOIN t.coDrivers cd " +
                     "WHERE (t.driver.userId = :driverId " +
                     "   OR t.assistant.userId = :driverId " +
                     "   OR cd.userId = :driverId) " +
                     "AND t.status <> 'CANCELLED' " +
                     "AND (:excludeTripId IS NULL OR t.id <> :excludeTripId) " +
                     "AND (t.departureTime >= :start AND t.departureTime <= :end)")
       List<Trip> findAllTripsByDriverOnDate(@Param("driverId") Long driverId,
                     @Param("start") LocalDateTime start,
                     @Param("end") LocalDateTime end,
                     @Param("excludeTripId") Long excludeTripId);

       /**
        * Kiểm tra xe đã từng được gán cho bất kỳ chuyến đi nào trong hệ
        * thống chưa (quá khứ + tương lai)
        * Spring Data JPA tự động phân tích: BusId -> truy cập vào trường bus và lấy
        * thuộc tính id của Bus entity.
        */
       boolean existsByBusId(Long busId);

       /**
        * Kiểm tra tuyến đã từng được dùng cho bất kỳ chuyến đi nào chưa.
        * Dùng bởi RouteService.deleteRoute() (chặn xóa) và stopsLockReason() (khoá
        * lộ trình, lỗi #43) — cùng nguyên tắc với existsByBusId() ở deleteBus().
        */
       boolean existsByRouteId(Long routeId);

       /**
        * Đếm số chuyến của một tuyến đang ở một trạng thái cho trước.
        * Dùng bởi RouteService.updateRoute() để cảnh báo khi quãng đường của tuyến
        * bị sửa trong lúc tuyến còn chuyến DEPARTED (mục Group C(c)): FSM đọc
        * route.distanceKm tại lúc COMPLETED, nên số km mới sẽ được cộng vào
        * odometer của các chuyến đó. Chỉ đếm, không nạp entity.
        */
       long countByRouteIdAndStatus(Long routeId, TripStatus status);

       /**
        * Kiểm tra tài xế đã từng tham gia BẤT KỲ chuyến nào chưa (mọi vai trò: tài
        * xế chính, tài xế phụ, phụ xe; mọi trạng thái).
        * Dùng bởi DriverService.deleteDriver() để chặn xóa hồ sơ đã có lịch sử vận
        * hành — cùng nguyên tắc với existsByBusId() ở BusService.deleteBus().
        */
       @Query("SELECT COUNT(t) > 0 FROM Trip t " +
                     "LEFT JOIN t.coDrivers cd " +
                     "WHERE t.driver.userId = :driverId " +
                     "   OR t.assistant.userId = :driverId " +
                     "   OR cd.userId = :driverId")
       boolean existsAnyTripForDriver(@Param("driverId") Long driverId);

       /**
        * Kiểm tra tài xế có chuyến nào đang ở một trong các trạng thái cho trước
        * hay không (mọi vai trò). Dùng bởi DriverService để chặn khóa
        * (isActive=false) một tài xế còn chuyến dở dang.
        */
       @Query("SELECT COUNT(t) > 0 FROM Trip t " +
                     "LEFT JOIN t.coDrivers cd " +
                     "WHERE (t.driver.userId = :driverId " +
                     "   OR t.assistant.userId = :driverId " +
                     "   OR cd.userId = :driverId) " +
                     "AND t.status IN :statuses")
       boolean existsTripForDriverWithStatusIn(@Param("driverId") Long driverId,
                     @Param("statuses") Collection<TripStatus> statuses);

       /**
        * Lấy các chuyến cho bảng điều hành (Dispatch Center): mọi chuyến đang chạy
        * (DEPARTED) và các chuyến sắp khởi hành trong cửa sổ thời gian cho trước.
        * JOIN FETCH đầy đủ quan hệ để view hiển thị được xe/tài xế/tuyến mà không
        * phụ thuộc open-in-view.
        *
        * Chỉ JOIN FETCH duy nhất 1 collection kiểu List (t.coDrivers) — thêm
        * r.routeStations sẽ gây MultipleBagFetchException; quan hệ đó đã dùng
        * @BatchSize(20) để tránh N+1 (xem Route.java).
        */
       @Query("""
                     SELECT DISTINCT t FROM Trip t
                     LEFT JOIN FETCH t.route r
                     LEFT JOIN FETCH t.bus b
                     LEFT JOIN FETCH b.busType
                     LEFT JOIN FETCH t.driver d
                     LEFT JOIN FETCH d.user
                     LEFT JOIN FETCH t.assistant a
                     LEFT JOIN FETCH a.user
                     LEFT JOIN FETCH t.coDrivers cd
                     WHERE t.status IN :statuses
                       AND t.departureTime <= :until
                     """)
       List<Trip> findDispatchBoardTrips(@Param("statuses") Collection<TripStatus> statuses,
                     @Param("until") LocalDateTime until);

       /**
        * Chuyến "đang vận hành hoặc vừa kết thúc" — phạm vi MỜI của dropdown chọn
        * chuyến ở tầng UI (hiện tại: form ghi nhận sự cố), thay cho việc đổ toàn bộ
        * lịch sử vào một select (findAllWithDetails: > 2.000 dòng, tăng theo mỗi
        * lần backfill).
        *
        * Hai vế OR, cố ý:
        * - liveStatuses (ACTIVE, DEPARTED): đang mở bán / đang chạy — lấy hết, không
        *   xét ngày, vì số lượng luôn nhỏ và một sự cố có thể xảy ra trước giờ chạy.
        * - endedStatuses (COMPLETED, CANCELLED) chỉ khi khởi hành từ mốc :since trở
        *   đi: sự cố được ghi sau khi chuyến về bến, hoặc chuyến bị hủy VÌ sự cố
        *   (admin hủy trước, ghi sự cố sau) — cần một cửa sổ ngắn để chuyến còn
        *   trong danh sách; lịch sử cũ hơn không bao giờ là đích của một sự cố mới.
        *
        * Chỉ JOIN FETCH t.route: option của dropdown cần tuyến + giờ + trạng thái,
        * không cần xe/tài xế/phụ xe. routeStations đã @BatchSize(20) (Route.java).
        * Mới nhất lên đầu.
        */
       @Query("""
                     SELECT t FROM Trip t
                     LEFT JOIN FETCH t.route r
                     WHERE t.status IN :liveStatuses
                        OR (t.status IN :endedStatuses AND t.departureTime >= :since)
                     ORDER BY t.departureTime DESC
                     """)
       List<Trip> findRunningAndRecentTrips(@Param("liveStatuses") Collection<TripStatus> liveStatuses,
                     @Param("endedStatuses") Collection<TripStatus> endedStatuses,
                     @Param("since") LocalDateTime since);

       /**
        * Giờ khởi hành của mọi chuyến thuộc các tuyến cho trước, trong [from, to).
        *
        * Dùng bởi HistoricalDataBackfill để chạy lại được nhiều lần mà không nhân
        * bản dữ liệu: bộ sinh xếp xe và tài xế cho cả NGÀY một lúc, nên nó cần biết
        * NGÀY nào đã có chuyến dạng bộ sinh để bỏ qua cả ngày — không cần thêm cột
        * đánh dấu vào Trip. Một truy vấn cho cả khoảng thay cho hàng chục nghìn câu
        * hỏi từng khung (bản Phase 5 hỏi existsByRouteIdAndDepartureTime cho mỗi ô).
        * Chỉ một cột scalar, không nạp entity. Chuyến xóa mềm tự bị loại nhờ
        * @SQLRestriction.
        */
       @Query("SELECT t.departureTime FROM Trip t " +
                     "WHERE t.route.id IN :routeIds AND t.departureTime >= :from AND t.departureTime < :to")
       List<LocalDateTime> findDepartureTimesByRouteIdsBetween(@Param("routeIds") Collection<Long> routeIds,
                     @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

       /**
        * Xe và người của mọi chuyến có trạng thái trong :statuses mà khoảng thời gian
        * giao với [from, to).
        *
        * Dùng bởi HistoricalDataBackfill (GĐ3, lỗi #33): chuyến có sẵn — Admin tự tạo,
        * hay chuyến thật về sau — giữ xe và người của nó trong ngày, bộ sinh không xếp
        * thêm chuyến lịch sử cho họ. Mỗi dòng gồm: id chuyến, giờ khởi hành, giờ đến dự
        * kiến, id tuyến, thời lượng tuyến (phút), id xe, tài xế, phụ xe, MỘT tài xế phụ.
        * Chuyến có n tài xế phụ cho n dòng (LEFT JOIN coDrivers); không có thì một dòng,
        * cột cuối null.
        *
        * Điều kiện giao khoảng cùng dạng findScheduleForAvailability (kèm nhánh NULL cho
        * chuyến thiếu giờ đến — bộ sinh tự tính giờ kết thúc theo thời lượng tuyến). Chỉ
        * scalar, không nạp entity, nên không vướng LAZY khi bộ sinh chạy ngoài session —
        * cùng khuôn findDemandHistoryByStatus. Chuyến xóa mềm tự bị loại nhờ @SQLRestriction.
        */
       @Query("SELECT t.id, t.departureTime, t.arrivalTimeExpected, r.id, r.estimatedDuration, " +
                     "b.id, d.userId, a.userId, cd.userId FROM Trip t " +
                     "LEFT JOIN t.route r LEFT JOIN t.bus b LEFT JOIN t.driver d LEFT JOIN t.assistant a " +
                     "LEFT JOIN t.coDrivers cd " +
                     "WHERE t.status IN :statuses AND t.departureTime < :to " +
                     "AND (t.arrivalTimeExpected IS NULL OR t.arrivalTimeExpected > :from)")
       List<Object[]> findResourceUseBetween(@Param("statuses") Collection<TripStatus> statuses,
                     @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

       /**
        * Kiểm tra xe có đang bận ở các chuyến đi có trạng thái nằm trong
        * danh sách chỉ định hay không
        * Thường dùng để chặn không cho xe đi bảo trì (REPAIRING) khi đang có lịch
        * ACTIVE hoặc PENDING_APPROVAL
        */
       boolean existsByBusIdAndStatusIn(Long busId, List<TripStatus> statuses);

       /**
        * Các chuyến của những xe cho trước đang ở một trạng thái — lỗi #29 dùng với DEPARTED: "xe nào đang trên đường,
        * ở chuyến nào". Mỗi xe thường chỉ có 0–1 chuyến DEPARTED, nên Bảng điều hành hỏi cả trang bằng một câu. Chuyến xoá
        * mềm tự bị loại nhờ @SQLRestriction.
        */
       List<Trip> findByBusIdInAndStatus(Collection<Long> busIds, TripStatus status);

       /**
        * Số ghế LỚN NHẤT mà các chuyến của xe này đang mở bán, xét trên các trạng
        * thái cho trước. Trả về {@code null} khi xe không có chuyến nào khớp —
        * {@code MAX()} trên tập rỗng là NULL, nên tầng service phải xử lý null
        * (không dùng 0, vì 0 sẽ bị đọc thành "có chuyến bán 0 ghế").
        *
        * Dùng bởi {@code BusService.updateBus()} để chặn việc hạ LOẠI XE xuống sức
        * chứa nhỏ hơn số ghế đang mở bán — cửa sau của luật #22, vốn chỉ được kiểm
        * lúc gán xe vào chuyến chứ không lúc đổi loại xe. Là cặp đôi với
        * existsByBusIdAndStatusIn() ngay trên: cùng một câu hỏi "xe này còn chuyến
        * chưa kết thúc không", chỉ khác là ở đây cần CON SỐ chứ không chỉ có/không.
        *
        * Chỉ trả về một giá trị vô hướng, không nạp entity Trip — cùng lý do đã ghi
        * ở findSeatsAndSoldByStatus (THESIS_ROADMAP.md, Hidden Cost #4).
        */
       @Query("SELECT MAX(t.totalSeats) FROM Trip t WHERE t.bus.id = :busId AND t.status IN :statuses")
       Integer findMaxTotalSeatsForBus(@Param("busId") Long busId,
                     @Param("statuses") Collection<TripStatus> statuses);

       // =========================================================================
       // TRUY VẤN CHO DASHBOARD (Strategic Analytics / Operational KPIs)
       // =========================================================================

       /**
        * Đếm chuyến tăng cường do MÁY ĐỀ XUẤT theo từng TripStatus, cho cả OperationalKpisDto
        * .aiSuggestionsPendingCount lẫn AiStatsDto. Hai job (quét 10 giây, dự báo đêm) chỉ đề xuất chuyến CHƯA
        * chạy, nên createdAt luôn trước giờ đi; chuyến của HistoricalDataBackfill thì sinh SAU giờ đi. Vế
        * createdAt loại lịch sử mô phỏng đó (lỗi #45: 1.973 chuyến mô phỏng từng được đếm là đề xuất).
        */
       @Query("SELECT t.status, COUNT(t) FROM Trip t WHERE t.isExtraTrip = true AND t.createdAt < t.departureTime GROUP BY t.status")
       List<Object[]> countAiSuggestionsByStatus();

       /**
        * Lấy (totalSeats, ticketsSold) của từng chuyến theo trạng thái — dùng để
        * tính occupancy rate trung bình và phân bố theo bucket ở tab Occupancy.
        * Chỉ lấy 2 cột cần thiết, không JOIN FETCH quan hệ nào, tránh N+1/over-fetch
        * cho một phép tính thuần số.
        */
       @Query("SELECT t.totalSeats, t.ticketsSold FROM Trip t WHERE t.status = :status")
       List<Object[]> findSeatsAndSoldByStatus(@Param("status") TripStatus status);

       /**
        * Tổng số vé đã bán và tổng doanh thu (price * ticketsSold) trên các chuyến
        * có trạng thái nằm trong danh sách cho trước. SUM không kèm GROUP BY luôn
        * trả về đúng 1 dòng (kể cả khi không có chuyến nào khớp — khi đó các cột
        * SUM sẽ là null). Khai báo trả về Object[] trực tiếp (thay vì
        * List<Object[]>) bị Spring Data hiểu nhầm thành "ép toàn bộ result list
        * thành mảng" chứ không phải "1 dòng kết quả" — nên phải dùng
        * List<Object[]> rồi lấy phần tử đầu tiên ở tầng service.
        */
       @Query("SELECT SUM(t.ticketsSold), SUM(t.price * t.ticketsSold) FROM Trip t WHERE t.status IN :statuses")
       List<Object[]> sumTicketsSoldAndRevenueByStatuses(@Param("statuses") Collection<TripStatus> statuses);

       /**
        * Số chuyến và doanh thu theo từng tuyến, giới hạn trong các trạng thái
        * cho trước — dùng cho bảng xếp hạng tuyến đường (RouteStatsDto.topRoutes).
        */
       @Query("SELECT t.route.id, COUNT(t), SUM(t.price * t.ticketsSold) FROM Trip t " +
                     "WHERE t.status IN :statuses GROUP BY t.route.id")
       List<Object[]> aggregateByRoute(@Param("statuses") Collection<TripStatus> statuses);

       /**
        * Danh sách routeId đã từng xuất hiện trong ít nhất 1 chuyến (bất kỳ trạng
        * thái nào) — dùng để tính routesWithNoTrips = totalRoutes - kích thước danh
        * sách này.
        */
       @Query("SELECT DISTINCT t.route.id FROM Trip t")
       List<Long> findDistinctRouteIdsWithTrips();

       /**
        * PHASE 6 — chuỗi nhu cầu lịch sử cho Demand Forecast:
        * (routeId, departureTime, ticketsSold, totalSeats) của các chuyến ở MỘT
        * trạng thái, sắp theo thời gian khởi hành.
        *
        * Chỉ lấy 4 cột và không JOIN FETCH gì — cùng lý do đã ghi ở
        * findSeatsAndSoldByStatus: đây là phép tính thuần số trên hàng chục nghìn dòng.
        * Nạp hẳn entity Trip sẽ over-fetch đúng vào điểm yếu đã biết của hệ thống
        * (THESIS_ROADMAP.md, Hidden Cost #4: aggregation in-memory trên entity
        * trong DashboardService).
        *
        * totalSeats > 0 được lọc ngay ở DB: chuyến không có ghế không làm nên một khung
        * quan sát được (ForecastService.aggregateSlots). Chuyến đã soft-delete tự động bị
        * loại nhờ @SQLRestriction trên Trip.
        *
        * Trục thời gian là departureTime, KHÔNG phải createdAt — xem
        * THESIS_ROADMAP.md, Developer Notes ("Why Demand Forecast keys on
        * Trip.departureTime").
        */
       @Query("SELECT t.route.id, t.departureTime, t.ticketsSold, t.totalSeats FROM Trip t " +
                     "WHERE t.status = :status AND t.totalSeats > 0 ORDER BY t.departureTime")
       List<Object[]> findDemandHistoryByStatus(@Param("status") TripStatus status);

       /**
        * Phase 9 P9-5 (ĐV-5) — như findDemandHistoryByStatus, nhưng chỉ các chuyến khởi hành trong [from, to):
        * (routeId, departureTime, ticketsSold, totalSeats). Màn "Khung đã chạy" gom chúng theo khung đúng như
        * dự báo. Chỉ scalar, không nạp entity (Hidden Cost #4); chuyến xóa mềm tự bị loại nhờ @SQLRestriction.
        */
       @Query("SELECT t.route.id, t.departureTime, t.ticketsSold, t.totalSeats FROM Trip t " +
                     "WHERE t.status = :status AND t.totalSeats > 0 " +
                     "AND t.departureTime >= :from AND t.departureTime < :to ORDER BY t.departureTime")
       List<Object[]> findDemandHistoryByStatusBetween(@Param("status") TripStatus status,
                     @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

       /**
        * PHASE 7 (bước 2) — giá vé lịch sử theo (tuyến, khung giờ) cho ước tính
        * doanh thu của Recommendation Engine.
        *
        * Trả về 3 cột (routeId, departureTime, price) của các chuyến ở MỘT trạng
        * thái, sắp theo thời gian khởi hành GIẢM DẦN — nên khi tầng service gom
        * theo (routeId, HOUR(departureTime)), dòng ĐẦU TIÊN gặp mỗi khung chính là
        * giá của chuyến gần nhất. Chỉ 3 scalar, không nạp entity Trip: một chuyến
        * ứng viên chỉ cần con số giá, không cần cả đối tượng — cùng lý do (Hidden
        * Cost #4) và cùng khuôn với findDemandHistoryByStatus ngay trên.
        *
        * Lọc price IS NOT NULL tại DB để tầng service không phải phòng thủ null khi
        * nhân ra doanh thu. Chuyến soft-delete tự bị loại nhờ @SQLRestriction.
        */
       @Query("SELECT t.route.id, t.departureTime, t.price FROM Trip t " +
                     "WHERE t.status = :status AND t.price IS NOT NULL ORDER BY t.departureTime DESC")
       List<Object[]> findPriceHistoryByStatus(@Param("status") TripStatus status);

       /**
        * PHASE 7 (bước 2) — nạp MỘT LẦN lịch có thể ảnh hưởng tới các chuyến ứng
        * viên trong một khoảng, để Recommendation Engine chọn tài nguyên trên bộ
        * nhớ thay vì truy vấn từng xe/tài xế. Xem
        * TripService.buildAvailabilityContext.
        *
        * Điều kiện là phép giao khoảng với [spanStart, spanEnd]:
        * departureTime < spanEnd (chuyến khởi hành sau khoảng thì vô can) VÀ
        * (arrivalTimeExpected > spanStart HOẶC arrivalTimeExpected IS NULL). Nhánh
        * arrival > spanStart loại các chuyến LỊCH SỬ đã kết thúc trước khoảng (nên
        * hàng nghìn chuyến COMPLETED quá khứ không lọt vào), nhưng vẫn giữ chuyến
        * đang chạy dài. Nhánh NULL giữ chuyến chưa có giờ đến để nhánh tính giờ
        * lái không bỏ sót (khớp findTripsForDriverOnDate vốn không lọc theo arrival).
        *
        * CHỈ JOIN FETCH các quan hệ ManyToOne (driver/assistant/bus) — chúng không
        * nhân bản dòng nên KHÔNG cần DISTINCT. Cố ý KHÔNG fetch collection coDrivers
        * ở đây: fetch một bag kèm DISTINCT buộc Hibernate dedup kết quả bằng
        * hashCode, mà @Data trên Trip/Driver/User sinh hashCode đệ quy hai chiều
        * (Driver↔User) → StackOverflow. coDrivers được để LAZY và nạp trong cùng
        * transaction khi tầng service duyệt vai trò (cửa sổ tương lai nhỏ nên chi
        * phí không đáng kể). Chuyến soft-delete tự bị loại nhờ @SQLRestriction.
        */
       @Query("SELECT t FROM Trip t " +
                     "LEFT JOIN FETCH t.driver " +
                     "LEFT JOIN FETCH t.assistant " +
                     "LEFT JOIN FETCH t.bus " +
                     "WHERE t.status IN :statuses " +
                     "AND t.departureTime < :spanEnd " +
                     "AND (t.arrivalTimeExpected IS NULL OR t.arrivalTimeExpected > :spanStart)")
       List<Trip> findScheduleForAvailability(@Param("statuses") Collection<TripStatus> statuses,
                     @Param("spanStart") LocalDateTime spanStart,
                     @Param("spanEnd") LocalDateTime spanEnd);

       /**
        * Route pairs CT5b (QĐ-23): chuyến gần nhất của một xe, ở các trạng thái cho trước,
        * tới nơi KHÔNG MUỘN HƠN :t. Bến cuối của nó là nơi xe đang đứng lúc t
        * (domain/LocationRule); không có chuyến nào thì xe ở bến nhà. Hai chuyến cùng
        * giờ đến thì lấy id lớn hơn, cho tất định. Dùng bởi TripService (đường đọc DB) và
        * TripService.buildAvailabilityContext (lượt gần nhất trước khoảng đã nạp).
        */
       java.util.Optional<Trip> findFirstByBusAndStatusInAndArrivalTimeExpectedLessThanEqualOrderByArrivalTimeExpectedDescIdDesc(
                     Bus bus, Collection<TripStatus> statuses, LocalDateTime t);

       /**
        * Cùng ý cho một người, hỏi RIÊNG từng vai trò trên xe — tài xế, phụ xe, tài xế phụ — vì ai
        * đi trên xe cũng tới bến cuối cùng xe; TripService lấy chuyến muộn nhất của ba câu. KHÔNG
        * gộp ba vai bằng OR (driver = ? OR assistant = ? OR ? MEMBER OF coDrivers) trong một câu:
        * MySQL bỏ mọi index và quét cả bảng trips — đo trên DB thật 2026-11-17: 0,46 s một lần,
        * so với ≈ 0,01 s cho cả ba câu tách, mỗi câu đi theo index khóa ngoại của vai đó.
        */
       java.util.Optional<Trip> findFirstByDriverAndStatusInAndArrivalTimeExpectedLessThanEqualOrderByArrivalTimeExpectedDescIdDesc(
                     Driver driver, Collection<TripStatus> statuses, LocalDateTime t);

       /** Vai phụ xe của câu trên. */
       java.util.Optional<Trip> findFirstByAssistantAndStatusInAndArrivalTimeExpectedLessThanEqualOrderByArrivalTimeExpectedDescIdDesc(
                     Driver assistant, Collection<TripStatus> statuses, LocalDateTime t);

       /**
        * Vai tài xế phụ của câu trên. JOIN (không fetch) để MySQL đi từ index user_id của
        * trip_co_drivers; MEMBER OF thành subquery phụ thuộc, chạy lại cho từng dòng trips.
        * Truyền PageRequest.of(0, 1) để lấy đúng một chuyến — nên dòng trùng không hề gì.
        */
       @Query("SELECT t FROM Trip t JOIN t.coDrivers cd WHERE cd = :driver AND t.status IN :statuses " +
                     "AND t.arrivalTimeExpected <= :t ORDER BY t.arrivalTimeExpected DESC, t.id DESC")
       List<Trip> findTripsAsCoDriverArrivingBy(@Param("driver") Driver driver,
                     @Param("statuses") Collection<TripStatus> statuses, @Param("t") LocalDateTime t,
                     org.springframework.data.domain.Pageable pageable);

       /**
        * Phía sau của cùng luật: chuyến SỚM NHẤT của một xe khởi hành từ :t trở đi — lượt kế tiếp
        * đã cam kết. Chèn thêm một chuyến kết thúc trước nó thì chuyến đó phải tới đúng bến nó
        * xuất phát (LocationRule.fits).
        */
       java.util.Optional<Trip> findFirstByBusAndStatusInAndDepartureTimeGreaterThanEqualOrderByDepartureTimeAscIdAsc(
                     Bus bus, Collection<TripStatus> statuses, LocalDateTime t);

       /**
        * Cùng ý cho một người, tách theo vai như ở phía trước (cùng lý do); TripService lấy
        * chuyến sớm nhất của ba câu.
        */
       java.util.Optional<Trip> findFirstByDriverAndStatusInAndDepartureTimeGreaterThanEqualOrderByDepartureTimeAscIdAsc(
                     Driver driver, Collection<TripStatus> statuses, LocalDateTime t);

       /** Vai phụ xe của câu trên. */
       java.util.Optional<Trip> findFirstByAssistantAndStatusInAndDepartureTimeGreaterThanEqualOrderByDepartureTimeAscIdAsc(
                     Driver assistant, Collection<TripStatus> statuses, LocalDateTime t);

       /** Vai tài xế phụ của câu trên. Truyền PageRequest.of(0, 1). */
       @Query("SELECT t FROM Trip t JOIN t.coDrivers cd WHERE cd = :driver AND t.status IN :statuses " +
                     "AND t.departureTime >= :t ORDER BY t.departureTime ASC, t.id ASC")
       List<Trip> findTripsAsCoDriverDepartingFrom(@Param("driver") Driver driver,
                     @Param("statuses") Collection<TripStatus> statuses, @Param("t") LocalDateTime t,
                     org.springframework.data.domain.Pageable pageable);

       // ── Lịch của một người theo TỪNG VAI (lỗi #35) ─────────────────────────────
       // Như các câu vị trí ở trên: mỗi vai một câu, đi theo index khóa ngoại của vai đó.
       // Gộp ba vai bằng OR qua trip_co_drivers thì MySQL quét cả bảng trips (đo trên DB thật
       // 2026-11-17: 122 ms và 63 ms một lần; form Tạo và màn Duyệt thủ công 23–28 giây).
       // TripService ghép các câu lại: bận = OR, danh sách = hợp, mỗi chuyến một lần.

       /**
        * Vai TÀI XẾ PHỤ của existsOverlappingTripForDriver (cùng điều kiện thời gian, trạng thái,
        * loại trừ). JOIN thường, không fetch: chỉ để lọc theo index user_id của trip_co_drivers.
        */
       @Query("SELECT COUNT(t) > 0 FROM Trip t JOIN t.coDrivers cd " +
                     "WHERE cd = :driver " +
                     "AND t.status IN :statuses " +
                     "AND (:excludeTripId IS NULL OR t.id <> :excludeTripId) " +
                     "AND (t.departureTime < :windowEnd AND t.arrivalTimeExpected > :windowStart)")
       boolean existsOverlappingTripForCoDriver(
                     @Param("driver") Driver driver,
                     @Param("statuses") List<TripStatus> statuses,
                     @Param("windowStart") LocalDateTime windowStart,
                     @Param("windowEnd") LocalDateTime windowEnd,
                     @Param("excludeTripId") Long excludeTripId);

       /**
        * Vai TÀI XẾ PHỤ của findTripsForDriverOnDate. Nối coDrivers HAI lần: "cd" chỉ để lọc, còn lần
        * FETCH không lọc để collection nạp đủ mọi tài xế phụ — sumDrivingHours chia giờ cho
        * 1 + coDrivers.size(). Câu gộp cũ fetch và lọc trên cùng một lần nối, nên với một tài xế phụ
        * nó nạp collection chỉ gồm chính người đó: chuyến 12 giờ ba người lái bị tính 6 giờ thay vì 4
        * (TripServiceAvailabilityContextTest.drivingHours_ofEveryDriverOnATripWithTwoCoDrivers…).
        */
       @Query("SELECT DISTINCT t FROM Trip t " +
                     "LEFT JOIN FETCH t.coDrivers " +
                     "JOIN t.coDrivers cd " +
                     "WHERE cd = :driver " +
                     "AND t.status IN :statuses " +
                     "AND (:excludeTripId IS NULL OR t.id <> :excludeTripId) " +
                     "AND (t.departureTime >= :startOfDay AND t.departureTime < :endOfDay)")
       List<Trip> findTripsForCoDriverOnDate(
                     @Param("driver") Driver driver,
                     @Param("statuses") List<TripStatus> statuses,
                     @Param("startOfDay") LocalDateTime startOfDay,
                     @Param("endOfDay") LocalDateTime endOfDay,
                     @Param("excludeTripId") Long excludeTripId);

       /**
        * Vai PHỤ XE của findTripsForDriverOnDate. sumDrivingHours tính 0 giờ cho vai này, nhưng câu
        * vẫn trả đủ "mọi chuyến của người đó trong ngày", đúng phạm vi của câu gộp cũ và của nhánh
        * AvailabilityContext (tripInvolvesDriver).
        */
       @Query("SELECT DISTINCT t FROM Trip t " +
                     "LEFT JOIN FETCH t.coDrivers " +
                     "WHERE t.assistant = :driver " +
                     "AND t.status IN :statuses " +
                     "AND (:excludeTripId IS NULL OR t.id <> :excludeTripId) " +
                     "AND (t.departureTime >= :startOfDay AND t.departureTime < :endOfDay)")
       List<Trip> findTripsForAssistantOnDate(
                     @Param("driver") Driver driver,
                     @Param("statuses") List<TripStatus> statuses,
                     @Param("startOfDay") LocalDateTime startOfDay,
                     @Param("endOfDay") LocalDateTime endOfDay,
                     @Param("excludeTripId") Long excludeTripId);

       /**
        * Route pairs CT6 (CM-18): tuyến và giờ khởi hành của mọi chuyến KHÔNG phải tăng cường trên
        * các tuyến cho trước, khởi hành trong [from, to) — ở MỌI trạng thái, kể cả CANCELLED. Bộ lập
        * lịch thường lệ coi khung (tuyến, ngày, giờ) đã có chuyến chính — thường lệ, hay Admin tự tạo
        * lúc 06:15 — là đã xếp, nên bấm lại không tạo trùng; và chuyến Admin đã hủy thì không bị dựng
        * lại. Chỉ scalar. Chuyến xóa mềm tự bị loại nhờ @SQLRestriction.
        */
       @Query("SELECT t.route.id, t.departureTime FROM Trip t WHERE t.isExtraTrip = false " +
                     "AND t.route.id IN :routeIds AND t.departureTime >= :from AND t.departureTime < :to")
       List<Object[]> findMainTripDeparturesBetween(@Param("routeIds") Collection<Long> routeIds,
                     @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

       /**
        * Route pairs CT7 (cách 2a): tuyến, giờ khởi hành và số ghế của mọi chuyến ở các trạng thái cho
        * trước — màn Đề xuất và What-if truyền mọi trạng thái trừ CANCELLED — khởi hành trong [from, to),
        * kể cả chuyến tăng cường và chuyến Admin tạo tay. LoopEconomics.slotTrips gom theo khung (tuyến,
        * ngày, giờ), để hai màn chỉ đề xuất phần chuyến khung còn thiếu. Chỉ scalar, như
        * findPriceHistoryByStatus. Chuyến xóa mềm tự bị loại nhờ @SQLRestriction.
        */
       @Query("SELECT t.route.id, t.departureTime, t.totalSeats FROM Trip t " +
                     "WHERE t.status IN :statuses AND t.departureTime >= :from AND t.departureTime < :to")
       List<Object[]> findSlotSeatsBetween(@Param("statuses") Collection<TripStatus> statuses,
                     @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

       /**
        * Route pairs CT7 — trang "Kế hoạch cặp tuyến": mọi chuyến trên các tuyến cho trước, ở các trạng
        * thái cho trước, khởi hành trong [from, to), kèm xe (JOIN FETCH, vì mỗi hàng của trang là một xe).
        * Sắp theo giờ đi rồi id. Chuyến xóa mềm tự bị loại nhờ @SQLRestriction.
        */
       @Query("SELECT t FROM Trip t LEFT JOIN FETCH t.bus WHERE t.route.id IN :routeIds AND t.status IN :statuses " +
                     "AND t.departureTime >= :from AND t.departureTime < :to ORDER BY t.departureTime, t.id")
       List<Trip> findPlanTrips(@Param("routeIds") Collection<Long> routeIds,
                     @Param("statuses") Collection<TripStatus> statuses,
                     @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

       /**
        * Route pairs CT7d (CM-25) — KM ĐÃ CAM KẾT của cả đội xe: (id xe, giờ khởi hành, km tuyến) của mọi
        * chuyến có xe ở các trạng thái cho trước (TripService truyền các trạng thái chưa chạy xong). Km thật
        * chỉ vào odometer khi chuyến hoàn thành, nên đây là phần km mà luật bảo trì của máy phải cộng thêm.
        * AvailabilityContext nạp một lần; chuyến xóa mềm tự bị loại nhờ @SQLRestriction.
        */
       @Query("SELECT t.bus.id, t.departureTime, r.distanceKm FROM Trip t JOIN t.route r " +
                     "WHERE t.bus IS NOT NULL AND t.status IN :statuses")
       List<Object[]> findCommittedKm(@Param("statuses") Collection<TripStatus> statuses);

       /**
        * Cùng phép đếm cho MỘT xe, khi không có AvailabilityContext (job 10 giây): tổng km tuyến của các chuyến
        * của xe ở các trạng thái cho trước, khởi hành trong [from, to). from / to null = không chặn phía đó.
        * Cùng vị từ với AvailabilityContext.committedKm (test TripServiceMaintenancePlanTest so hai đường).
        */
       @Query("SELECT COALESCE(SUM(r.distanceKm), 0.0) FROM Trip t JOIN t.route r " +
                     "WHERE t.bus = :bus AND t.status IN :statuses " +
                     "AND (:from IS NULL OR t.departureTime >= :from) AND (:to IS NULL OR t.departureTime < :to)")
       Double sumCommittedKmOfBus(@Param("bus") Bus bus, @Param("statuses") Collection<TripStatus> statuses,
                     @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

       /**
        * Route pairs CT8 — chuyến chính (không phải tăng cường, chưa hủy) của một khung [from, to) trên một tuyến,
        * sớm nhất trước: chuyến gốc của mọi chuyến tăng cường trong khung (job 10 giây CT8c, vòng dự báo CT8b) —
        * không bao giờ là một chuyến tăng cường, để hết chuyện nối chuỗi +30 phút (P5).
        */
       @Query("SELECT t FROM Trip t WHERE t.isExtraTrip = false AND t.route.id = :routeId AND t.status <> :cancelled " +
                     "AND t.departureTime >= :from AND t.departureTime < :to ORDER BY t.departureTime, t.id")
       List<Trip> findMainTripsOfSlot(@Param("routeId") Long routeId, @Param("cancelled") TripStatus cancelled,
                     @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

       /** CT8c: khung [from, to) của tuyến đã có một chuyến tăng cường đang chờ duyệt (ai tạo cũng vậy) chưa. */
       @Query("SELECT COUNT(t) > 0 FROM Trip t WHERE t.isExtraTrip = true AND t.route.id = :routeId " +
                     "AND t.status = :pending AND t.departureTime >= :from AND t.departureTime < :to")
       boolean existsPendingExtraInSlot(@Param("routeId") Long routeId, @Param("pending") TripStatus pending,
                     @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

       /**
        * CT8b (CM-26): các lượt của vòng DỰ BÁO ở một trạng thái, kèm tuyến, theo vòng rồi theo giờ khởi hành. Không gồm
        * vòng của job 10 giây (LD-12): job đêm rút vòng theo dự báo, mà vòng đó sinh ra từ vé bán thật.
        */
       @Query("SELECT t FROM Trip t JOIN FETCH t.route WHERE t.forecastLoopId IS NOT NULL AND t.status = :status " +
                     "AND (t.loopByScan IS NULL OR t.loopByScan = false) ORDER BY t.forecastLoopId, t.departureTime, t.id")
       List<Trip> findForecastLoopLegsByStatus(@Param("status") TripStatus status);

       /** CT8b (CM-27): mọi lượt chưa xoá của một vòng (dự báo, hay theo vé bán — LD-12), theo giờ khởi hành. */
       List<Trip> findByForecastLoopIdOrderByDepartureTimeAsc(Long forecastLoopId);

       /**
        * Phase 9 P9-2 (ĐV-3, F-1, F-4) — khoá dòng chuyến theo khoá chính và trả số vé mới nhất đã commit; null nếu
        * không có dòng. Là một lần đọc có khoá ({@code FOR UPDATE}): một lượt đặt vé đang giữ khoá thì câu này
        * chờ, rồi đọc số vé sau khi lượt đó xong; giữ khoá tới hết giao dịch của người gọi. Trả số chứ không trả
        * entity, nên bản Trip đang nằm trong phiên (có thể đã mang các ô của form Sửa) được giữ nguyên. Dùng cho
        * ba cổng của TripService: huỷ, xoá, sửa chuyến.
        *
        * <p>Lưu ý (đo được bằng test ở P9-2): Hibernate flush phiên ngay TRƯỚC câu SQL thuần này. Nhờ Trip mang
        * {@code @DynamicUpdate}, lần flush đó chỉ ghi các cột vừa đổi (các ô của form Sửa), không ghi lại số vé cũ
        * mà bản trong phiên đang mang — nếu ghi, câu này sẽ đọc lại đúng số cũ vừa ghi.
        */
       @Query(value = "SELECT tickets_sold FROM trips WHERE id = :id FOR UPDATE", nativeQuery = true)
       Integer lockTicketsSold(@Param("id") Long id);

       /**
        * Ngày nghỉ (LD-13) — ca làm của mọi tài xế chính và phụ xe: (userId tài xế, userId phụ xe, id chuyến, id vòng,
        * giờ đi, giờ đến) của các chuyến khởi hành trong [from, to). Chỉ scalar, một câu cho cả đội: luật ngày nghỉ cần
        * trọn tháng, mà hỏi riêng từng người thì mỗi ô chọn người là hàng chục câu (bài học lỗi #35). Tài xế phụ ở
        * {@link #findCoDriverShifts}. Chuyến xóa mềm tự bị loại nhờ @SQLRestriction.
        */
       @Query("SELECT d.userId, a.userId, t.id, t.forecastLoopId, t.departureTime, t.arrivalTimeExpected FROM Trip t " +
                     "LEFT JOIN t.driver d LEFT JOIN t.assistant a " +
                     "WHERE t.status IN :statuses AND t.departureTime >= :from AND t.departureTime < :to")
       List<Object[]> findCrewShifts(@Param("statuses") Collection<TripStatus> statuses,
                     @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

       /** Vai tài xế phụ của câu trên: (userId, id chuyến, id vòng, giờ đi, giờ đến). */
       @Query("SELECT cd.userId, t.id, t.forecastLoopId, t.departureTime, t.arrivalTimeExpected FROM Trip t " +
                     "JOIN t.coDrivers cd " +
                     "WHERE t.status IN :statuses AND t.departureTime >= :from AND t.departureTime < :to")
       List<Object[]> findCoDriverShifts(@Param("statuses") Collection<TripStatus> statuses,
                     @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

       /**
        * Dashboard (lỗi #54): số xe khác nhau có chuyến chạm vào [from, to), không tính chuyến ở trạng thái
        * {@code cancelled}. "Chạm" như luật ngày nghỉ (RestDayRule): chuyến đi từ hôm qua mà hôm nay còn chạy thì có
        * tính; tới nơi đúng {@code from} thì không.
        */
       @Query("SELECT COUNT(DISTINCT t.bus.id) FROM Trip t WHERE t.status <> :cancelled AND t.departureTime < :to " +
                     "AND (t.departureTime >= :from OR t.arrivalTimeExpected > :from)")
       long countBusesWithTripBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                     @Param("cancelled") TripStatus cancelled);
}
