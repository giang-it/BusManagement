package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Bus;
import giang.com.BusManagement.domain.BusStatus;
import giang.com.BusManagement.domain.BusType;
import giang.com.BusManagement.domain.Driver;
import giang.com.BusManagement.domain.HolidayFlow;
import giang.com.BusManagement.domain.Role;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.RouteStation;
import giang.com.BusManagement.domain.RouteStationId;
import giang.com.BusManagement.domain.Station;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.domain.User;
import giang.com.BusManagement.dto.TripFollowUpDto;
import giang.com.BusManagement.repository.BusRepository;
import giang.com.BusManagement.repository.BusTypeRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.RouteStationRepository;
import giang.com.BusManagement.repository.StationRepository;
import giang.com.BusManagement.repository.TripRepository;
import giang.com.BusManagement.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Route pairs CT8b (QĐ-24; CM-15, CM-26, CM-27, CM-28) — job đêm lưu các thẻ Đề xuất đáng chạy thành vòng CHỜ
 * DUYỆT, rút vòng không còn cần, và Admin duyệt / từ chối cả vòng. Chủ dự án duyệt 2026-11-25.
 *
 * <p>Bối cảnh như RecommendationLoopTest: "Bến nhà FL" ↔ "Bến xa FL", 100 km, 2 giờ, xe chuẩn 22 chỗ, giá
 * 100.000đ, một lượt 700.000đ. Lịch sử 60 ngày: khung đi 06:00 có 38 khách (trên xe 40 chỗ, không bán hết),
 * mọi khung khác 10. Mỗi ngày khung 06:00 cần 2 chuyến, nên có 1 thẻ "về ngay": chuyến thêm 06:00 chở ~16
 * khách tràn (1,6 triệu), về bằng khung 12:00 (~0 khách), lãi cả vòng ≈ 1,6 − 1,4 = +0,2 triệu. Mỗi khung
 * 06:00 chiều đi và 12:00 chiều về có một chuyến chính (mở bán, chưa xe) — để kiểm chuyến gốc. Một xe, hai tài
 * xế ở bến nhà. Thẻ nào được tạo phụ thuộc giờ chạy test: chỉ chuyến thêm còn ≥ 72 giờ.
 */
@SpringBootTest
@Transactional
class ForecastLoopServiceTest {

    private static final BigDecimal PRICE = new BigDecimal("100000");

    @Autowired private ForecastLoopService forecastLoopService;
    @Autowired private RecommendationService recommendationService;
    @Autowired private TripService tripService;
    @Autowired private TripRepository tripRepository;
    @Autowired private BusRepository busRepository;
    @Autowired private BusTypeRepository busTypeRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStationRepository routeStationRepository;
    @Autowired private StationRepository stationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private TripFollowUpService tripFollowUpService;
    @Autowired private EntityManager em;

    private Station home;
    private Station far;
    private BusType type;
    private Route out;
    private Route back;

    @BeforeEach
    void setUp() {
        home = station("Bến nhà FL");
        far = station("Bến xa FL");
        type = new BusType();
        type.setTypeName("FL 22 " + System.nanoTime());
        type.setCapacity(22);
        type = busTypeRepository.save(type);
        out = route(home, far, HolidayFlow.LEAVING_HUB);
        back = route(far, home, HolidayFlow.TOWARD_HUB);
        history(out, Map.of(6, 38, 12, 10, 18, 10));
        history(back, Map.of(6, 10, 12, 10, 18, 10));
        for (int d = 1; d <= ForecastService.FORECAST_HORIZON_DAYS + 1; d++) {
            tripRepository.save(bare(out, LocalDate.now().plusDays(d).atTime(6, 0), TripStatus.ACTIVE, 22, false));
            tripRepository.save(bare(back, LocalDate.now().plusDays(d).atTime(12, 0), TripStatus.ACTIVE, 22, false));
        }
        bus("FL-A");
        driver("fl-1");
        driver("fl-2");
        flushAndClear();
    }

    /**
     * Mỗi thẻ đủ điều kiện, có lãi, chuyến thêm còn ≥ 72 giờ thành một vòng chờ duyệt: chuyến thêm ĐÚNG giờ
     * khung (CM-15) + lượt về ngay, cùng xe và tài xế của thẻ, nối bằng forecastLoopId (chuyến thêm trỏ vào
     * chính nó), chuyến gốc của mỗi lượt là chuyến chính của khung nó. Thẻ chưa tới 72 giờ không được tạo.
     */
    @Test
    void profitableFeasibleCards_atLeast72HoursAhead_becomePendingLoops_ofTwoLinkedLegs() {
        LocalDateTime now = LocalDateTime.now();

        ForecastLoopService.Result result = forecastLoopService.reconcile(now);

        int expected = expectedLoops(now);
        assertTrue(expected >= ForecastService.FORECAST_HORIZON_DAYS - 3, "tiền đề: từ D+4 trở đi luôn còn ≥ 72 giờ");
        assertNull(result.skipped());
        assertEquals(expected, result.created().size(), String.join("\n", result.created()));
        Map<Long, List<Trip>> loops = pendingLoops();
        assertEquals(expected, loops.size());
        for (Map.Entry<Long, List<Trip>> loop : loops.entrySet()) {
            List<Trip> legs = loop.getValue();
            assertEquals(2, legs.size(), "chuyến thêm + lượt về ngay");
            Trip extra = legs.get(0);
            Trip companion = legs.get(1);
            assertEquals(loop.getKey(), extra.getId(), "chuyến thêm trỏ vào chính nó");
            assertEquals(out.getId(), extra.getRoute().getId());
            assertEquals(6, extra.getDepartureTime().getHour());
            assertEquals(0, extra.getDepartureTime().getMinute(), "đúng giờ khung, không +30 phút (CM-15)");
            assertTrue(!extra.getDepartureTime().isBefore(now.plusHours(72)), "chỉ chuyến thêm còn ≥ 72 giờ");
            assertEquals(back.getId(), companion.getRoute().getId());
            assertEquals(extra.getDepartureTime().toLocalDate().atTime(12, 0), companion.getDepartureTime(),
                    "về ngay bằng khung chiều ngược sớm nhất còn kịp");
            for (Trip leg : legs) {
                assertTrue(leg.isExtraTrip());
                assertEquals(TripStatus.PENDING_APPROVAL, leg.getStatus());
                assertEquals("FL-A", leg.getBus().getLicensePlate(), "cả vòng một xe");
                assertEquals(extra.getDriver().getUserId(), leg.getDriver().getUserId(), "cả vòng một tài xế");
                assertEquals(22, leg.getTotalSeats(), "số ghế theo xe");
                assertEquals(0, PRICE.compareTo(leg.getPrice()));
                assertNull(leg.getSaleOpenedAt(), "chưa mở bán khi chờ duyệt");
                assertNotNull(leg.getOriginalTrip(), "chuyến gốc là chuyến chính của khung");
                assertTrue(!leg.getOriginalTrip().isExtraTrip());
                assertEquals(leg.getDepartureTime(), leg.getOriginalTrip().getDepartureTime());
            }
            assertEquals(loop.getKey(), companion.getForecastLoopId(), "lượt đi kèm trỏ vào chuyến thêm");
        }
    }

    /** Chạy lại (cùng dự báo) không tạo trùng: kế hoạch lần hai đã trừ các vòng đang chờ duyệt. */
    @Test
    void runningAgain_keepsEveryLoop_andCreatesNoDuplicate() {
        LocalDateTime now = LocalDateTime.now();
        int first = forecastLoopService.reconcile(now).created().size();
        flushAndClear();

        ForecastLoopService.Result again = forecastLoopService.reconcile(now);

        assertEquals(0, again.created().size(), String.join("\n", again.created()));
        assertEquals(first, again.kept());
        assertTrue(again.withdrawnByForecast().isEmpty());
        assertEquals(first, pendingLoops().size());
    }

    /**
     * LD-11 — job xếp bù từng ngày: addLoops chỉ tạo vòng cho các khung tới hết ngày được đưa, gọi lại không tạo trùng,
     * ngày còn dưới 72 giờ thì không tạo gì; reconcile chạy sau cùng tạo nốt phần còn lại và giữ nguyên các vòng đó.
     */
    @Test
    void addLoops_stopsAtTheGivenDay_andReconcileCompletesTheRest() {
        LocalDateTime now = LocalDateTime.now();
        LocalDate lastDay = LocalDate.now().plusDays(10);

        assertTrue(forecastLoopService.addLoops(now, LocalDate.now().plusDays(1)).isEmpty(), "chưa ngày nào còn 72 giờ");
        int first = forecastLoopService.addLoops(now, lastDay).size();
        flushAndClear();

        int expected = expectedLoops(now);
        assertEquals(expected - (ForecastService.FORECAST_HORIZON_DAYS - 10), first);
        assertTrue(pendingLoops().values().stream().flatMap(List::stream)
                .noneMatch(leg -> leg.getDepartureTime().toLocalDate().isAfter(lastDay)));
        assertTrue(forecastLoopService.addLoops(now, lastDay).isEmpty(), "gọi lại không tạo trùng");
        flushAndClear();

        ForecastLoopService.Result rest = forecastLoopService.reconcile(now);

        assertEquals(first, rest.kept());
        assertTrue(rest.withdrawnByForecast().isEmpty(), String.join("\n", rest.withdrawnByForecast()));
        assertEquals(expected - first, rest.created().size(), String.join("\n", rest.created()));
    }

    /**
     * Dự báo giảm (khung 06:00 còn 10 khách): vòng còn chờ duyệt bị rút (QĐ-24 mục 5) — cả hai lượt xoá mềm (bản
     * nháp của job, không thành CANCELLED vì CANCELLED là Admin từ chối); vòng ĐÃ DUYỆT là chuyến thật đang bán,
     * được giữ nguyên.
     */
    @Test
    void whenTheForecastDrops_pendingLoopsAreWithdrawn_butAnApprovedLoopIsKept() {
        LocalDateTime now = LocalDateTime.now();
        forecastLoopService.reconcile(now);
        flushAndClear();
        Long approved = pendingLoops().keySet().iterator().next();
        tripService.confirmAutoAssignedTrip(approved);
        int stillPending = pendingLoops().size();
        flushAndClear();
        em.createQuery("UPDATE Trip t SET t.ticketsSold = 10 WHERE t.route.id = :route AND t.status = :done")
                .setParameter("route", out.getId()).setParameter("done", TripStatus.COMPLETED).executeUpdate();
        flushAndClear();

        ForecastLoopService.Result result = forecastLoopService.reconcile(now);

        assertEquals(stillPending, result.withdrawnByForecast().size());
        assertTrue(result.created().isEmpty());
        assertTrue(pendingLoops().isEmpty());
        for (Trip leg : tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(approved)) {
            assertEquals(TripStatus.ACTIVE, leg.getStatus(), "vòng đã duyệt không bị rút");
        }
        List<Trip> visible = tripRepository.findAll().stream().filter(t -> t.getForecastLoopId() != null).toList();
        assertEquals(2, visible.size(), "chỉ còn hai lượt của vòng đã duyệt; vòng bị rút được xoá mềm");
        Number deleted = (Number) em.createNativeQuery(
                "SELECT COUNT(*) FROM trips WHERE forecast_loop_id IS NOT NULL AND is_deleted = true "
                        + "AND status = 'PENDING_APPROVAL'").getSingleResult();
        assertEquals(2L * stillPending, deleted.longValue(), "rút cả hai lượt của mỗi vòng, dòng vẫn nằm trong DB");
    }

    /**
     * Admin từ chối một vòng (CM-27: cả hai lượt CANCELLED): người đã quyết "không" cho khung đó, nên chạy lại
     * job không đề xuất lại khung ấy — các vòng khác vẫn được giữ.
     */
    @Test
    void aSlotWhoseLoopTheAdminRejected_isNotProposedAgain() {
        LocalDateTime now = LocalDateTime.now();
        int first = forecastLoopService.reconcile(now).created().size();
        flushAndClear();
        Long rejected = pendingLoops().keySet().iterator().next();
        tripService.rejectTrip(rejected);
        flushAndClear();

        ForecastLoopService.Result again = forecastLoopService.reconcile(now);

        assertTrue(again.created().isEmpty(), String.join("\n", again.created()));
        assertEquals(1, again.refusedSkipped(), "khung bị từ chối không được tạo lại");
        assertEquals(first - 1, again.kept());
        for (Trip leg : tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(rejected)) {
            assertEquals(TripStatus.CANCELLED, leg.getStatus());
        }
    }

    /** Vòng chờ duyệt mà chuyến thêm còn dưới 72 giờ thì bị rút (CM-28 (b)) — không kịp bán vé. */
    @Test
    void aPendingLoopWithLessThan72HoursLeft_isWithdrawnByTheDeadline() {
        Bus bus = busRepository.findAll().stream().filter(b -> "FL-A".equals(b.getLicensePlate())).findFirst().orElseThrow();
        LocalDateTime soon = LocalDate.now().plusDays(2).atTime(18, 0);
        Trip extra = bare(out, soon, TripStatus.PENDING_APPROVAL, 22, true);
        extra.setBus(bus);
        extra = tripRepository.save(extra);
        extra.setForecastLoopId(extra.getId());
        tripRepository.save(extra);
        Trip companion = bare(back, soon.plusDays(1).withHour(6), TripStatus.PENDING_APPROVAL, 22, true);
        companion.setBus(bus);
        companion.setForecastLoopId(extra.getId());
        tripRepository.save(companion);
        flushAndClear();

        ForecastLoopService.Result result = forecastLoopService.reconcile(LocalDateTime.now());

        assertEquals(1, result.withdrawnByDeadline().size(), String.join("\n", result.withdrawnByDeadline()));
        assertTrue(tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(extra.getId()).isEmpty(),
                "cả hai lượt được rút (xoá mềm)");
    }

    /**
     * Thẻ đủ điều kiện nhưng LỖ (khung 06:00 còn 30 khách: chuyến thêm chở ~8 khách = 0,8 triệu < 1,4 triệu chi
     * phí hai lượt) vẫn hiện trên màn Đề xuất, nhưng không được tự tạo (QĐ-24 mục 2).
     */
    @Test
    void lossMakingCards_stayOnThePage_butAreNeverCreated() {
        em.createQuery("UPDATE Trip t SET t.ticketsSold = 30 WHERE t.route.id = :route AND t.status = :done")
                .setParameter("route", out.getId()).setParameter("done", TripStatus.COMPLETED).executeUpdate();
        flushAndClear();
        List<giang.com.BusManagement.dto.RecommendationCardDto> cards = recommendationService.buildRecommendations()
                .getCards();
        assertTrue(cards.stream().anyMatch(c -> c.getStatus() == giang.com.BusManagement.dto.RecommendationStatus.RECOMMENDED
                && c.getEstimatedProfit().signum() < 0), "tiền đề: có thẻ đủ điều kiện mà lỗ");

        ForecastLoopService.Result result = forecastLoopService.reconcile(LocalDateTime.now());

        assertNull(result.skipped());
        assertTrue(result.created().isEmpty(), String.join("\n", result.created()));
        assertTrue(pendingLoops().isEmpty());
    }

    /** Lịch sử cũ hơn 7 ngày: không tự tạo vòng nào (CM-10), và nói rõ lý do. */
    @Test
    void staleHistory_createsNothing_andSaysWhy() {
        em.createQuery("DELETE FROM Trip t WHERE t.status = :done AND t.departureTime > :cut")
                .setParameter("done", TripStatus.COMPLETED)
                .setParameter("cut", LocalDate.now().minusDays(ForecastLoopService.MAX_STALE_DAYS + 2).atStartOfDay())
                .executeUpdate();
        flushAndClear();

        ForecastLoopService.Result result = forecastLoopService.reconcile(LocalDateTime.now());

        assertNotNull(result.skipped());
        assertTrue(result.skipped().contains("cũ"), result.skipped());
        assertTrue(result.created().isEmpty());
        assertTrue(pendingLoops().isEmpty());
    }

    /** CM-27: xác nhận một lượt là kích hoạt cả vòng; đường duyệt tay (đổi xe) không nhận lượt của vòng. */
    @Test
    void confirmingOneLeg_activatesTheWholeLoop_andTheManualApprovalPathRefusesALoopLeg() {
        forecastLoopService.reconcile(LocalDateTime.now());
        flushAndClear();
        List<Trip> legs = pendingLoops().values().iterator().next();
        Trip companion = legs.get(1);

        assertThrows(IllegalStateException.class, () -> tripService.approveTrip(companion.getId(),
                companion.getBus().getId(), companion.getDriver().getUserId(), null, null));

        tripService.confirmAutoAssignedTrip(companion.getId());
        flushAndClear();

        for (Trip leg : tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(companion.getForecastLoopId())) {
            assertEquals(TripStatus.ACTIVE, leg.getStatus(), "cả vòng được kích hoạt");
            assertNotNull(leg.getSaleOpenedAt(), "mở bán");
        }
        assertEquals(2, tripService.forecastLoopLegIds(companion.getId()).size());
    }

    /** CM-27: từ chối một lượt là hủy cả vòng — nửa vòng không chạy được. */
    @Test
    void rejectingOneLeg_cancelsTheWholeLoop() {
        forecastLoopService.reconcile(LocalDateTime.now());
        flushAndClear();
        Map.Entry<Long, List<Trip>> loop = pendingLoops().entrySet().iterator().next();

        tripService.rejectTrip(loop.getKey());
        flushAndClear();

        for (Trip leg : tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(loop.getKey())) {
            assertEquals(TripStatus.CANCELLED, leg.getStatus());
        }
    }

    /**
     * Lỗi #41: vòng ĐÃ duyệt không còn ở màn Duyệt, nên nút Từ chối (tab cũ, nút Back, POST tự chế) bị từ chối ở
     * lượt nào cũng vậy, và cả vòng vẫn chạy. Trước bản sửa lượt được bấm bị hủy còn lượt kia vẫn ACTIVE: xe đi mà
     * không có chuyến về (hay chuyến về không có xe).
     */
    @Test
    void rejectingALegOfAnApprovedLoop_isRefused_andTheWholeLoopKeepsRunning() {
        forecastLoopService.reconcile(LocalDateTime.now());
        flushAndClear();
        List<Trip> legs = pendingLoops().values().iterator().next();
        tripService.confirmAutoAssignedTrip(legs.get(1).getId());
        flushAndClear();

        for (Trip leg : legs) {
            assertThrows(IllegalStateException.class, () -> tripService.rejectTrip(leg.getId()));
        }
        flushAndClear();

        List<Trip> after = tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(legs.get(0).getForecastLoopId());
        assertEquals(legs.size(), after.size());
        for (Trip leg : after) {
            assertEquals(TripStatus.ACTIVE, leg.getStatus(), "cả vòng vẫn chạy: chuyến #" + leg.getId());
        }
    }

    // =====================================================================
    // Vòng giữ xe — route pairs CT9 (CM-29)
    // =====================================================================
    //
    // Khung VỀ 18:00 nóng thêm (38 khách, chưa có chuyến chính nên giả định 1 xe chuẩn): chuyến thêm đi 06:00 (xe tới
    // 08:00, về ngay sớm nhất 12:00) ghép với chuyến thêm về 18:00 cùng ngày — chờ thêm 6 giờ (165.750đ), cả vòng
    // ≈ 1,6 + 1,6 − 1,4 − 0,17 triệu, hơn hai vòng riêng (≈ 0,2 triệu mỗi vòng). Một xe, hai tài xế.

    /**
     * Thẻ giữ xe thành MỘT vòng chờ duyệt hai lượt — chuyến thêm đi và chuyến thêm về, cả hai là chuyến thêm,
     * đánh dấu forecastLoopHold, cùng xe và tài xế; chạy lại không tạo trùng (giữ theo cả hai khung); xác nhận một
     * lượt là kích hoạt cả vòng.
     */
    @Test
    void aHeldCard_becomesOneLoopOfTwoMarkedExtras_keptOnARerun_andConfirmedAsAWhole() {
        hotReturnAt18();
        LocalDateTime now = LocalDateTime.now();

        ForecastLoopService.Result result = forecastLoopService.reconcile(now);

        int expected = expectedLoops(now);
        assertEquals(expected, result.created().size(), String.join("\n", result.created()));
        assertTrue(result.created().stream().allMatch(label -> label.contains("giữ xe")), String.join("\n", result.created()));
        Map<Long, List<Trip>> loops = pendingLoops();
        assertEquals(expected, loops.size());
        for (Map.Entry<Long, List<Trip>> loop : loops.entrySet()) {
            List<Trip> legs = loop.getValue();
            assertEquals(2, legs.size());
            Trip go = legs.get(0);
            Trip home = legs.get(1);
            assertEquals(loop.getKey(), go.getId());
            assertEquals(out.getId(), go.getRoute().getId());
            assertEquals(6, go.getDepartureTime().getHour());
            assertEquals(back.getId(), home.getRoute().getId());
            assertEquals(go.getDepartureTime().toLocalDate().atTime(18, 0), home.getDepartureTime(),
                    "chuyến thêm về 18:00 cùng ngày, sau khi xe chờ ở bến xa");
            for (Trip leg : legs) {
                assertTrue(leg.isExtraTrip());
                assertTrue(leg.isHeldForecastLoop(), "cả hai lượt đánh dấu vòng giữ");
                assertEquals("FL-A", leg.getBus().getLicensePlate());
                assertEquals(go.getDriver().getUserId(), leg.getDriver().getUserId());
            }
            assertNotNull(go.getOriginalTrip(), "chuyến gốc là chuyến chính 06:00 của khung");
            assertNotNull(home.getOriginalTrip(), "chuyến gốc của chuyến thêm về là chuyến chính 18:00 của khung nó");
            assertEquals(home.getDepartureTime(), home.getOriginalTrip().getDepartureTime());
        }
        flushAndClear();

        ForecastLoopService.Result again = forecastLoopService.reconcile(now);
        assertTrue(again.created().isEmpty(), String.join("\n", again.created()));
        assertEquals(expected, again.kept());
        assertTrue(again.withdrawnByForecast().isEmpty(), String.join("\n", again.withdrawnByForecast()));
        flushAndClear();

        Long loopId = pendingLoops().keySet().iterator().next();
        Long homeLegId = pendingLoops().get(loopId).get(1).getId();
        tripService.confirmAutoAssignedTrip(homeLegId);
        flushAndClear();
        for (Trip leg : tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(loopId)) {
            assertEquals(TripStatus.ACTIVE, leg.getStatus(), "cả vòng giữ được kích hoạt");
        }
    }

    /**
     * Vòng thường (CT8b) đang chờ duyệt mà kế hoạch nay muốn một vòng giữ thay nó: job rút vòng cũ (xoá mềm) và
     * tạo vòng giữ — như hai vòng #51610 / #51614 trên DB thật khi CT9 vào.
     */
    @Test
    void pendingSingleLoops_areReplacedByHeldLoops_whenThePlanNowPairsThem() {
        LocalDateTime now = LocalDateTime.now();
        int first = forecastLoopService.reconcile(now).created().size();
        flushAndClear();
        assertTrue(pendingLoops().values().stream().flatMap(List::stream).noneMatch(Trip::isHeldForecastLoop));
        hotReturnAt18();

        ForecastLoopService.Result result = forecastLoopService.reconcile(now);

        assertEquals(first, result.withdrawnByForecast().size(), String.join("\n", result.withdrawnByForecast()));
        assertEquals(first, result.created().size(), String.join("\n", result.created()));
        assertTrue(pendingLoops().values().stream().flatMap(List::stream).allMatch(Trip::isHeldForecastLoop));
    }

    /**
     * Admin từ chối một vòng giữ: cả hai khung của nó không được đề xuất lại — kể cả khi kế hoạch (không được ghép
     * khung đã bị từ chối) đưa hai chuyến thêm đó ra như hai thẻ riêng.
     */
    @Test
    void aRejectedHeldLoop_keepsBothOfItsSlotsFromBeingProposedAgain() {
        hotReturnAt18();
        LocalDateTime now = LocalDateTime.now();
        int first = forecastLoopService.reconcile(now).created().size();
        flushAndClear();
        Long rejected = pendingLoops().keySet().iterator().next();
        tripService.rejectTrip(rejected);
        // Thêm một xe: hai chuyến thêm của đôi bị từ chối, nay là hai thẻ riêng, đều có xe và đều đáng chạy —
        // nên chính luật "không đề xuất lại" (chứ không phải thiếu xe) là thứ chặn cả hai.
        bus("FL-B");
        flushAndClear();

        ForecastLoopService.Result again = forecastLoopService.reconcile(now);

        assertTrue(again.created().isEmpty(), String.join("\n", again.created()));
        assertEquals(2, again.refusedSkipped(), "chuyến thêm đi và chuyến thêm về của khung đã bị từ chối");
        assertEquals(first - 1, again.kept());
        for (Trip leg : tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(rejected)) {
            assertEquals(TripStatus.CANCELLED, leg.getStatus());
        }
    }

    /**
     * Lịch sử khung về 18:00 bán 38/40 vé — khung đó nóng như khung đi 06:00 — và mỗi ngày tới khung đó có một
     * chuyến chính, như lịch thường lệ trên DB thật (khung không có chuyến nào thì kế hoạch giả định một xe chuẩn,
     * rồi coi chuyến thêm về vừa lưu là chuyến chính đó).
     */
    private void hotReturnAt18() {
        em.createNativeQuery("UPDATE trips SET tickets_sold = 38 WHERE route_id = :route AND status = 'COMPLETED'"
                + " AND HOUR(departure_time) = 18").setParameter("route", back.getId()).executeUpdate();
        for (int d = 1; d <= ForecastService.FORECAST_HORIZON_DAYS + 1; d++) {
            tripRepository.save(bare(back, LocalDate.now().plusDays(d).atTime(18, 0), TripStatus.ACTIVE, 22, false));
        }
        flushAndClear();
    }

    // =====================================================================
    // Sửa, Hủy, Xóa một lượt của vòng — lỗi #37 (ruling của chủ dự án 2026-12-18)
    // =====================================================================

    /**
     * Lượt của vòng chờ duyệt: form Sửa không mời trạng thái nào khác (duyệt / từ chối cả vòng ở màn chờ phê duyệt),
     * và lần lưu từ chối giờ khác — kể cả dời 20 phút trong cùng khung: lượt kia chờ đúng giờ, và job nhận vòng theo
     * khung của chuyến thêm.
     */
    @Test
    void aPendingLoopLeg_offersNoOtherStatus_andRefusesAnotherTime() {
        forecastLoopService.reconcile(LocalDateTime.now());
        flushAndClear();
        Trip extra = pendingLoops().values().iterator().next().get(0);

        assertNotNull(tripService.routeTimeLockReason(extra));
        assertNotNull(tripService.crewLockReason(extra));
        assertNotNull(tripService.loopStatusRefusalReason(extra, TripStatus.ACTIVE));
        assertNotNull(tripService.loopStatusRefusalReason(extra, TripStatus.CANCELLED));
        assertNull(tripService.loopStatusRefusalReason(extra, TripStatus.PENDING_APPROVAL), "giữ nguyên thì được");

        TripService.EditBaseline before = TripService.EditBaseline.of(extra);
        extra.setDepartureTime(extra.getDepartureTime().plusMinutes(20));
        extra.setArrivalTimeExpected(extra.getArrivalTimeExpected().plusMinutes(20));
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> tripService.updateManualTrip(extra, before));
        assertTrue(refused.getMessage().contains("vòng dự báo #" + extra.getForecastLoopId()), refused.getMessage());
    }

    /**
     * Lượt của vòng chờ duyệt: giá và số ghế vẫn sửa được; tài xế thì không — máy chọn và kiểm kíp cho cả vòng, muốn
     * kíp khác thì Xóa cả vòng để job lập lại.
     */
    @Test
    void aPendingLoopLeg_takesANewPriceAndSeatCount_butRefusesAnotherDriver() {
        forecastLoopService.reconcile(LocalDateTime.now());
        flushAndClear();
        Trip companion = pendingLoops().values().iterator().next().get(1);

        TripService.EditBaseline before = TripService.EditBaseline.of(companion);
        companion.setPrice(new BigDecimal("120000"));
        companion.setTotalSeats(20);
        tripService.updateManualTrip(companion, before);
        flushAndClear();
        Trip saved = tripRepository.findById(companion.getId()).orElseThrow();
        assertEquals(0, new BigDecimal("120000").compareTo(saved.getPrice()));
        assertEquals(20, saved.getTotalSeats());

        Driver other = em.createQuery("SELECT d FROM Driver d WHERE d.homeStation = :home AND d.userId <> :current",
                Driver.class).setParameter("home", home).setParameter("current", saved.getDriver().getUserId())
                .getSingleResult();
        TripService.EditBaseline again = TripService.EditBaseline.of(saved);
        saved.setDriver(other);
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> tripService.updateManualTrip(saved, again));
        assertTrue(refused.getMessage().contains("Xóa cả vòng"), refused.getMessage());
    }

    /**
     * Vòng đã duyệt là chuyến thật: đổi xe một lượt được (xe hỏng — ĐV-3), rồi hỏi có đổi lượt kia, đang dùng xe
     * cũ, theo không; tuyến, giờ vẫn khoá; Xuất phát từng lượt, còn Hủy thì theo cả vòng (không hủy riêng ở form Sửa).
     */
    @Test
    void anApprovedLoopLeg_takesAnotherBus_andTheOtherLegIsOfferedTheSameBus() {
        forecastLoopService.reconcile(LocalDateTime.now());
        flushAndClear();
        Long loopId = pendingLoops().keySet().iterator().next();
        tripService.confirmAutoAssignedTrip(loopId);
        bus("FL-B");
        flushAndClear();
        List<Trip> legs = tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(loopId);
        Trip companion = legs.get(1);

        assertNull(tripService.crewLockReason(companion));
        assertNotNull(tripService.routeTimeLockReason(companion));
        assertNull(tripService.loopStatusRefusalReason(companion, TripStatus.DEPARTED));
        assertNotNull(tripService.loopStatusRefusalReason(companion, TripStatus.CANCELLED));

        TripService.EditBaseline before = TripService.EditBaseline.of(companion);
        companion.setBus(busRepository.findAll().stream().filter(b -> "FL-B".equals(b.getLicensePlate()))
                .findFirst().orElseThrow());
        tripService.updateManualTrip(companion, before);
        flushAndClear();

        List<TripFollowUpDto> lines = tripFollowUpService.after(companion.getId(), before);
        assertEquals(1, lines.size(), "" + lines);
        assertEquals(TripFollowUpDto.Kind.LOOP, lines.get(0).kind());
        assertEquals(legs.get(0).getId(), lines.get(0).tripId());
        assertNull(lines.get(0).refusal(), lines.get(0).refusal());
        tripFollowUpService.apply(lines.get(0).token());
        flushAndClear();
        List<Trip> after = tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(loopId);
        assertEquals(after.get(1).getBus(), after.get(0).getBus(), "cả vòng lại chung một xe");
    }

    /** Hủy một lượt của vòng chờ duyệt là Từ chối cả vòng: mọi lượt CANCELLED, và job không đề xuất lại khung đó. */
    @Test
    void cancellingAPendingLoopLeg_rejectsTheWholeLoop_soTheSlotIsNotProposedAgain() {
        LocalDateTime now = LocalDateTime.now();
        forecastLoopService.reconcile(now);
        flushAndClear();
        Map.Entry<Long, List<Trip>> loop = pendingLoops().entrySet().iterator().next();
        Trip companion = loop.getValue().get(1);
        assertNull(tripService.cancelTripOrLoopRefusalReason(companion));

        List<Long> cancelled = tripService.cancelTripOrLoop(companion.getId());
        flushAndClear();

        assertEquals(Set.of(loop.getKey(), companion.getId()), Set.copyOf(cancelled));
        for (Trip leg : tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(loop.getKey())) {
            assertEquals(TripStatus.CANCELLED, leg.getStatus());
        }
        ForecastLoopService.Result again = forecastLoopService.reconcile(now);
        assertEquals(1, again.refusedSkipped(), "khung bị từ chối không được tạo lại");
        assertTrue(again.created().isEmpty(), String.join("\n", again.created()));
    }

    /** Xóa một lượt của vòng chờ duyệt là rút cả vòng (xoá mềm, như job rút): khung còn được đề xuất lại. */
    @Test
    void deletingAPendingLoopLeg_withdrawsTheWholeLoop_soTheJobMayProposeItAgain() {
        LocalDateTime now = LocalDateTime.now();
        int first = forecastLoopService.reconcile(now).created().size();
        flushAndClear();
        Map.Entry<Long, List<Trip>> loop = pendingLoops().entrySet().iterator().next();
        Trip companion = loop.getValue().get(1);
        assertNull(tripService.deleteTripOrLoopRefusalReason(companion));

        List<Long> deleted = tripService.deleteTripOrLoop(companion.getId());
        flushAndClear();

        assertEquals(Set.of(loop.getKey(), companion.getId()), Set.copyOf(deleted));
        assertTrue(tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(loop.getKey()).isEmpty(),
                "cả hai lượt được xoá mềm");
        ForecastLoopService.Result again = forecastLoopService.reconcile(now);
        assertEquals(0, again.refusedSkipped());
        assertEquals(1, again.created().size(), String.join("\n", again.created()));
        assertEquals(first, pendingLoops().size(), "khung được lập lại");
    }

    /**
     * Vòng đã duyệt hủy, xoá theo cả vòng: một lượt đã có vé thì không lượt nào hủy, xoá được (ĐV-3) — cả vòng được
     * kiểm trước khi ghi, nên lượt được bấm vẫn đang bán. Vòng chưa ai mua vé thì mọi lượt cùng sang CANCELLED.
     */
    @Test
    void cancellingAnApprovedLoopLeg_cancelsTheWholeLoop_unlessALegHasTickets() {
        forecastLoopService.reconcile(LocalDateTime.now());
        flushAndClear();
        Long loopId = pendingLoops().keySet().iterator().next();
        tripService.confirmAutoAssignedTrip(loopId);
        flushAndClear();
        em.createQuery("UPDATE Trip t SET t.ticketsSold = 3 WHERE t.id = :id").setParameter("id", loopId)
                .executeUpdate();
        flushAndClear();
        Trip companion = tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(loopId).get(1);

        assertNotNull(tripService.cancelTripOrLoopRefusalReason(companion), "không mời Hủy");
        assertNotNull(tripService.deleteTripOrLoopRefusalReason(companion), "không mời Xóa");
        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> tripService.cancelTripOrLoop(companion.getId()));
        assertTrue(refused.getMessage().contains("đã có 3 vé"), refused.getMessage());
        assertThrows(IllegalStateException.class, () -> tripService.deleteTripOrLoop(companion.getId()));
        flushAndClear();
        for (Trip leg : tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(loopId)) {
            assertEquals(TripStatus.ACTIVE, leg.getStatus(), "không lượt nào đổi");
        }

        em.createQuery("UPDATE Trip t SET t.ticketsSold = 0 WHERE t.id = :id").setParameter("id", loopId)
                .executeUpdate();
        flushAndClear();
        List<Long> cancelled = tripService.cancelTripOrLoop(companion.getId());
        flushAndClear();

        assertEquals(2, cancelled.size());
        for (Trip leg : tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(loopId)) {
            assertEquals(TripStatus.CANCELLED, leg.getStatus(), "hủy cả vòng");
        }
    }

    // =====================================================================
    // LD-12 — vòng của job 10 giây không thuộc bước này
    // =====================================================================

    /**
     * Vòng do job 10 giây tạo từ vé bán thật: job đêm không đếm, không rút nó, và thấy nó như một chuyến đã có trong khung
     * (không tạo thêm vòng dự báo cho khung đó). Admin từ chối nó thì khung không bị khoá với dự báo — khác một vòng dự
     * báo bị từ chối (CM-27).
     */
    @Test
    void aScanLoop_isNotManagedByTheForecast_andItsRejectionDoesNotLockTheSlot() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime slot = LocalDate.now().plusDays(10).atTime(6, 0);
        Trip main = tripRepository.findMainTripsOfSlot(out.getId(), TripStatus.CANCELLED, slot, slot.plusHours(1)).get(0);
        main.setTicketsSold(22);
        tripRepository.save(main);
        flushAndClear();
        tripService.scanAndSuggestExtraTrips();
        flushAndClear();
        List<Trip> scanLegs = tripRepository.findAll().stream().filter(Trip::isScanLoop).toList();
        assertEquals(2, scanLegs.size(), "tiền đề: job 10 giây tạo một vòng hai lượt");

        ForecastLoopService.Result result = forecastLoopService.reconcile(now);
        flushAndClear();

        assertEquals(0, result.kept());
        assertTrue(result.withdrawnByForecast().isEmpty(), "" + result.withdrawnByForecast());
        assertTrue(result.withdrawnByDeadline().isEmpty());
        for (Trip leg : scanLegs) {
            assertEquals(TripStatus.PENDING_APPROVAL, tripRepository.findById(leg.getId()).orElseThrow().getStatus());
        }
        assertEquals(expectedLoops(now) - 1, result.created().size(), "khung đã có vòng của job 10 giây thì đủ chuyến");

        tripService.rejectTrip(scanLegs.get(0).getId());
        flushAndClear();
        ForecastLoopService.Result again = forecastLoopService.reconcile(now);

        assertEquals(1, again.created().size(), "khung trống lại: dự báo vẫn được đề xuất");
        assertEquals(0, again.refusedSkipped());
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    /** Số ngày d trong tầm lên lịch (LD-2) mà chuyến thêm 06:00 còn ≥ 72 giờ lúc now. */
    private static int expectedLoops(LocalDateTime now) {
        int count = 0;
        for (int d = 1; d <= ForecastService.FORECAST_HORIZON_DAYS; d++) {
            if (!LocalDate.now().plusDays(d).atTime(6, 0).isBefore(now.plusHours(72))) {
                count++;
            }
        }
        return count;
    }

    private Map<Long, List<Trip>> pendingLoops() {
        return tripRepository.findForecastLoopLegsByStatus(TripStatus.PENDING_APPROVAL).stream()
                .collect(Collectors.groupingBy(Trip::getForecastLoopId, java.util.TreeMap::new, Collectors.toList()));
    }

    /** Mỗi giờ của bản đồ: một chuyến COMPLETED mỗi ngày, 60 ngày kết thúc hôm qua, 40 ghế (không bán hết). */
    private void history(Route route, Map<Integer, Integer> soldByHour) {
        for (Map.Entry<Integer, Integer> entry : soldByHour.entrySet()) {
            for (int d = 60; d >= 1; d--) {
                Trip t = bare(route, LocalDate.now().minusDays(d).atTime(entry.getKey(), 0), TripStatus.COMPLETED, 40,
                        false);
                t.setTicketsSold(entry.getValue());
                tripRepository.save(t);
            }
        }
    }

    private Trip bare(Route route, LocalDateTime departure, TripStatus status, int seats, boolean extra) {
        Trip t = new Trip();
        t.setRoute(route);
        t.setDepartureTime(departure);
        t.setArrivalTimeExpected(departure.plusMinutes(route.getEstimatedDuration()));
        t.setStatus(status);
        t.setTotalSeats(seats);
        t.setPrice(PRICE);
        t.setExtraTrip(extra);
        return t;
    }

    private Station station(String name) {
        Station s = new Station();
        s.setStationName(name + " " + System.nanoTime());
        return stationRepository.save(s);
    }

    private Route route(Station from, Station to, HolidayFlow flow) {
        Route r = new Route();
        r.setDistanceKm(100.0);
        r.setEstimatedDuration(120);
        r.setSuitableBusType(type);
        r.setHolidayFlow(flow);
        Route saved = routeRepository.save(r);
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

    private void bus(String plate) {
        Bus b = new Bus();
        b.setLicensePlate(plate);
        b.setBrand("TestBrand");
        b.setBusType(type);
        b.setOdometer(1000.0);
        b.setLastMaintenanceOdometer(1000.0);
        b.setMaintenanceThreshold(100000.0);
        b.setStatus(BusStatus.READY);
        b.setHomeStation(home);
        busRepository.save(b);
    }

    private void driver(String username) {
        User user = new User();
        user.setUsername(username);
        user.setFullName("Driver " + username);
        user.setPassword("x");
        user.setRole(Role.ROLE_DRIVER);
        Driver d = new Driver();
        d.setUser(user);
        d.setLicenseNumber("LIC-" + username);
        d.setExperienceYears(5);
        d.setTotalDrivingHours24h(0.0);
        d.setIsActive(true);
        d.setLicenseExpiryDate(LocalDate.now().plusYears(1));
        d.setHomeStation(home);
        user.setDriver(d);
        userRepository.save(user);
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }
}
