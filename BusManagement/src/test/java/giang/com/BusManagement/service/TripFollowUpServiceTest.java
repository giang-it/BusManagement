package giang.com.BusManagement.service;

import giang.com.BusManagement.controller.admin.AdminTripManagementController;
import giang.com.BusManagement.domain.*;
import giang.com.BusManagement.dto.TripFollowUpDto;
import giang.com.BusManagement.dto.TripFollowUpDto.Kind;
import giang.com.BusManagement.repository.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Đổi xe, đổi người ở một chuyến thì chuyến sau thiếu ai (TripFollowUpService, chủ dự án chốt 2026-12-23).
 *
 * <p>Nền: ngày kia, chuyến đi bến nhà → bến xa 08:00–10:00 bằng xe A, tài xế chính P, phụ xe Q; chuyến về 14:00–16:00
 * cùng xe A nhưng Q lái, P làm phụ xe — đúng kiểu lịch thường lệ Vũng Tàu, Cần Thơ. Mọi lần sửa đi qua
 * TripService.updateManualTrip(trip, before) như form Sửa. @Transactional nên rollback sau từng test.
 */
@SpringBootTest
@Transactional
class TripFollowUpServiceTest {

    @Autowired private TripFollowUpService followUps;
    @Autowired private AdminTripManagementController controller;
    @Autowired private TripService tripService;
    @Autowired private TripRepository tripRepository;
    @Autowired private BusRepository busRepository;
    @Autowired private BusTypeRepository busTypeRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStationRepository routeStationRepository;
    @Autowired private StationRepository stationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private EntityManager em;

    private static final LocalDate DAY = LocalDate.now().plusDays(2);

    private Station home;
    private Station far;
    private Route out;
    private Route back;
    private Bus busA;
    private Bus busB;
    private Bus busC;
    private Driver p;
    private Driver q;
    private Driver x;
    private Driver y;
    private Long goId;
    private Long returnId;

    @BeforeEach
    void setUp() {
        home = station("FU Bến nhà");
        far = station("FU Bến xa");
        out = route(home, far);
        back = route(far, home);
        busA = bus("FU-A", 22);
        busB = bus("FU-B", 40);
        busC = bus("FU-C", 22);
        p = driver("fu-p");
        q = driver("fu-q");
        x = driver("fu-x");
        y = driver("fu-y");
        goId = trip(out, busA, p, q, DAY.atTime(8, 0));
        returnId = trip(back, busA, q, p, DAY.atTime(14, 0));
        flushAndClear();
    }

    // ── Xe ───────────────────────────────────────────────────────────────

    @Test
    void anotherBusOnTheWayOut_theReturnIsOffered_andDoingItChangesOnlyTheBusAndItsSeats() {
        TripFollowUpDto line = only(edit(goId, t -> t.setBus(busB)));

        assertEquals(Kind.BUS, line.kind());
        assertEquals(returnId, line.tripId());
        assertNull(line.refusal());
        assertEquals(40, line.newSeats());
        assertEquals(busA, load(returnId).getBus(), "chỉ hỏi, chưa đổi gì");
        assertEquals(far.getStationName(), line.from());
        assertNotNull(labels().get(returnId).busAt());

        TripFollowUpService.Applied applied = apply(line);

        Trip after = load(returnId);
        assertEquals(busB, after.getBus());
        assertEquals(40, after.getTotalSeats());
        assertEquals(q, after.getDriver());
        assertEquals(p, after.getAssistant());
        assertEquals(0, new BigDecimal("300000").compareTo(after.getPrice()));
        assertEquals(DAY.atTime(14, 0), after.getDepartureTime());
        assertNull(applied.warning());
        assertTrue(applied.next().isEmpty(), "" + applied.next());
        assertFalse(labels().containsKey(returnId), "xe đã ở đúng bến");
    }

    /** "Để sau" không ghi gì: chuyến về giữ xe cũ và mang nhãn. Đổi xe tiếp thì chuyến về vẫn được tìm thấy. */
    @Test
    void theBusIsReplacedTwice_theReturnStillHoldingTheFirstBusIsFound() {
        edit(goId, t -> t.setBus(busB));

        TripFollowUpDto line = only(edit(goId, t -> t.setBus(busC)));

        assertEquals(returnId, line.tripId());
        assertTrue(line.current().contains("FU-A") && line.replacement().contains("FU-C"), "" + line);
        apply(line);
        assertEquals(busC, load(returnId).getBus());
    }

    @Test
    void aBusThatCannotRunTheReturn_isNotOffered_andAForgedClickChangesNothing() {
        // Bảo trì dự kiến đúng ngày sau: chuyến về 14:00 đẩy sang ngày bảo trì.
        Trip later = load(returnId);
        later.setDepartureTime(DAY.plusDays(1).atTime(6, 0));
        later.setArrivalTimeExpected(DAY.plusDays(1).atTime(8, 0));
        busB = busRepository.findById(busB.getId()).orElseThrow();
        busB.setPlannedMaintenanceDate(DAY.plusDays(1));
        flushAndClear();

        TripFollowUpDto line = only(edit(goId, t -> t.setBus(busB)));

        assertNotNull(line.refusal());
        assertThrows(IllegalStateException.class, () -> followUps.apply(line.token()));
        assertEquals(busA, load(returnId).getBus());
    }

    /** Ngày bảo trì rơi vào lúc xe chờ ở bến xa: từng chuyến đều qua cổng, cả khối thì không. */
    @Test
    void aMaintenanceDayBetweenTheTwoTrips_isRefused_thoughEachTripAlonePasses() {
        Trip later = load(returnId);
        later.setDepartureTime(DAY.plusDays(2).atTime(6, 0));
        later.setArrivalTimeExpected(DAY.plusDays(2).atTime(8, 0));
        busB = busRepository.findById(busB.getId()).orElseThrow();
        busB.setPlannedMaintenanceDate(DAY.plusDays(1));
        flushAndClear();

        TripFollowUpDto line = only(edit(goId, t -> t.setBus(busB)));

        assertTrue(gateAccepts(busB));
        assertNotNull(line.refusal());
    }

    /** Ngưỡng 1.000 km, mốc 90% = 900. Mỗi chuyến 100 km: một chuyến lên 850, cả hai chuyến lên 950. */
    @Test
    void theKilometresOfBothTripsCount_thoughTheGateSeesOnlyOne() {
        Bus worn = busRepository.findById(busC.getId()).orElseThrow();
        worn.setMaintenanceThreshold(1000.0);
        worn.setOdometer(worn.getLastMaintenanceOdometer() + 750);
        flushAndClear();

        TripFollowUpDto line = only(edit(goId, t -> t.setBus(worn)));

        assertTrue(gateAccepts(worn));
        assertTrue(line.refusal() != null && line.refusal().contains("950"), "" + line);

        Bus fits = busRepository.findById(busC.getId()).orElseThrow();
        fits.setOdometer(fits.getLastMaintenanceOdometer() + 650); // 650 + 200 = 850 < 900
        flushAndClear();
        assertNull(only(followUps.refresh(List.of(line.token()))).refusal());
    }

    @Test
    void aBusTooSmallForTheTicketsSold_orBusyAtThatTime_isRefused() {
        Trip sold = load(returnId);
        sold.setBus(busRepository.findById(busB.getId()).orElseThrow());
        sold.setTotalSeats(40);
        sold.setTicketsSold(30);
        Trip go = load(goId);
        go.setBus(sold.getBus());
        flushAndClear();
        TripFollowUpDto small = only(edit(goId, t -> t.setBus(busC)));
        assertTrue(small.refusal().contains("22") && small.refusal().contains("30"), small.refusal());

        trip(back, busA, x, y, DAY.atTime(13, 0));
        flushAndClear();
        assertNotNull(only(edit(goId, t -> t.setBus(busA))).refusal(), "xe A đã có chuyến 13:00");
    }

    /** Xe B, người X hôm sau đi từ bến XA: nhận thêm chuyến về thì chính họ kẹt ở bến nhà. Cổng cho lưu, máy không mời. */
    @Test
    void aBusOrPersonExpectedAtTheFarStationAfterwards_isNotOffered_thoughTheGateAccepts() {
        trip(back, busB, x, y, DAY.plusDays(1).atTime(8, 0));
        flushAndClear();

        List<TripFollowUpDto> lines = edit(goId, t -> {
            t.setBus(busB);
            t.setDriver(x);
        });

        assertTrue(gateAccepts(busB));
        assertEquals(2, lines.size(), "" + lines);
        lines.forEach(line -> assertNotNull(line.refusal(), "" + line));
    }

    /** Sửa chính chuyến VỀ: xe A tới bến xa rồi không về nữa, nên chuyến kế của A từ bến nhà thiếu xe. */
    @Test
    void anotherBusOnTheWayBack_theOldBusNextTripFromHomeIsFound() {
        Long nextDay = trip(out, busA, x, y, DAY.plusDays(1).atTime(8, 0));
        flushAndClear();

        TripFollowUpDto line = only(edit(returnId, t -> t.setBus(busB)));

        assertEquals(nextDay, line.tripId());
        assertNull(line.refusal(), line.refusal());
    }

    // ── Người ────────────────────────────────────────────────────────────

    @Test
    void anotherDriver_takesTheRoleTheOldOneHadOnTheReturn() {
        TripFollowUpDto line = only(edit(goId, t -> t.setDriver(x)));

        assertEquals(Kind.PERSON, line.kind());
        assertEquals(returnId, line.tripId());
        assertNull(line.refusal(), line.refusal());
        assertEquals(1, labels().get(returnId).people().size());
        assertNull(labels().get(returnId).busAt());

        apply(line);

        Trip after = load(returnId);
        assertEquals(x, after.getAssistant(), "P lái lượt đi, làm phụ xe lượt về — X nhận đúng vai phụ xe");
        assertEquals(q, after.getDriver());
        assertEquals(busA, after.getBus());
        assertEquals(22, after.getTotalSeats());
        assertTrue(labels().isEmpty(), "" + labels());
    }

    /** Kiểu Đà Lạt: xe về chiều cùng ngày với kíp khác, tài xế về hôm sau bằng xe khác. Hai dòng, hai chuyến. */
    @Test
    void theDriverReturnsOnAnotherBus_theBusAndThePersonPointAtDifferentTrips() {
        Trip sameDay = load(returnId);
        sameDay.setDriver(em.find(Driver.class, y.getUserId()));
        sameDay.setAssistant(em.find(Driver.class, q.getUserId()));
        Driver z = driver("fu-z");
        Long nextDay = trip(back, busA, p, z, DAY.plusDays(1).atTime(6, 0));
        Trip onOtherBus = load(nextDay);
        onOtherBus.setBus(bus("FU-D", 22));
        flushAndClear();

        List<TripFollowUpDto> lines = edit(goId, t -> {
            t.setBus(busB);
            t.setDriver(x);
        });

        assertEquals(2, lines.size(), "" + lines);
        assertEquals(List.of(Kind.BUS, Kind.PERSON), lines.stream().map(TripFollowUpDto::kind).toList());
        assertEquals(List.of(returnId, nextDay), lines.stream().map(TripFollowUpDto::tripId).toList());

        apply(lines.get(1));
        assertEquals(x, load(nextDay).getDriver());
        assertEquals("FU-D", load(nextDay).getBus().getLicensePlate(), "đổi người thì không đụng xe");
        assertEquals(busA, load(returnId).getBus(), "mỗi nút chỉ đổi dòng của nó");
    }

    @Test
    void aBusyPerson_isRefused_andARemovedPersonHasNobodyToOffer() {
        trip(out, busC, x, y, DAY.atTime(14, 30));
        flushAndClear();
        TripFollowUpDto busy = only(edit(goId, t -> t.setDriver(x)));
        assertNotNull(busy.refusal());
        assertThrows(IllegalStateException.class, () -> followUps.apply(busy.token()));
        assertEquals(p, load(returnId).getAssistant());

        TripFollowUpDto removed = only(edit(goId, t -> {
            t.setDriver(p);
            t.setAssistant(null);
        }));
        assertNull(removed.replacement());
        assertNotNull(removed.refusal());
        assertThrows(IllegalStateException.class, () -> followUps.apply(removed.token()));
    }

    @Test
    void thePersonIsReplacedTwice_theReturnStillHoldingTheFirstOneIsFound() {
        edit(goId, t -> t.setDriver(x));

        TripFollowUpDto line = only(edit(goId, t -> t.setDriver(y)));

        assertTrue(line.current().contains("fu-p") && line.replacement().contains("fu-y"), "" + line);
        apply(line);
        assertEquals(y, load(returnId).getAssistant());
    }

    /** Chuyến về thiếu Q; P vừa trở lại chuyến đi thì vốn đã là phụ xe của chuyến về, không thể ngồi thêm chỗ của Q. */
    @Test
    void aPersonAlreadyOnTheReturn_isNotOfferedForAnotherSeatThere() {
        edit(goId, t -> {
            t.setDriver(x);
            t.setAssistant(y);
        });

        assertEquals(List.of(), edit(goId, t -> t.setAssistant(em.find(Driver.class, p.getUserId()))));
        assertEquals(1, labels().get(returnId).people().size(), "Q vẫn thiếu, và nhãn vẫn nói ra");
    }

    @Test
    void bothPeopleReplaced_eachGetsAnOwnLine_pairedByRole() {
        List<TripFollowUpDto> lines = edit(goId, t -> {
            t.setDriver(x);
            t.setAssistant(y);
        });

        assertEquals(2, lines.size(), "" + lines);
        lines.forEach(this::apply);
        assertEquals(y, load(returnId).getDriver(), "phụ xe Q → Y, và Q lái lượt về");
        assertEquals(x, load(returnId).getAssistant());
    }

    // ── Khi nào không hỏi ────────────────────────────────────────────────

    @Test
    void nothingIsAsked_forARoleSwap_APriceChange_orWhenNobodyIsLeftBehind() {
        assertTrue(edit(goId, t -> {
            t.setDriver(q);
            t.setAssistant(p);
        }).isEmpty(), "hai người chỉ đổi vai: cả hai vẫn tới bến xa");
        assertTrue(edit(goId, t -> t.setPrice(new BigDecimal("350000"))).isEmpty());
        assertTrue(labels().isEmpty());

        Trip ret = load(returnId);
        ret.setStatus(TripStatus.CANCELLED);
        flushAndClear();
        assertTrue(edit(goId, t -> t.setBus(busB)).isEmpty(), "không còn chuyến về nào cần xe A");
    }

    // ── Vòng dự báo ──────────────────────────────────────────────────────

    @Test
    void anApprovedLoop_hasOneLine_andTheOtherLegBecomesTheSameBusAndCrew() {
        load(goId).setForecastLoopId(goId);
        load(returnId).setForecastLoopId(goId);
        flushAndClear();

        TripFollowUpDto line = only(edit(returnId, t -> {
            t.setBus(busB);
            t.setDriver(x);
        }));

        assertEquals(Kind.LOOP, line.kind());
        assertEquals(goId, line.tripId(), "sửa lượt về thì hỏi lượt đi");
        assertNull(line.refusal(), line.refusal());
        apply(line);
        Trip go = load(goId);
        assertEquals(busB, go.getBus());
        assertEquals(40, go.getTotalSeats());
        assertEquals(x, go.getDriver());
        assertEquals(p, go.getAssistant());
    }

    /** Vòng một lượt không có lượt kia: hỏi xe và người riêng, như chuyến thường. */
    @Test
    void aOneLegLoop_isTreatedLikeAnOrdinaryTrip() {
        load(goId).setForecastLoopId(goId);
        flushAndClear();

        TripFollowUpDto line = only(edit(goId, t -> t.setBus(busB)));

        assertEquals(Kind.BUS, line.kind());
        assertEquals(returnId, line.tripId());
    }

    // ── Bấm trên một trang cũ ────────────────────────────────────────────

    @Test
    void aStaleOrBrokenClick_changesNothing() {
        TripFollowUpDto line = only(edit(goId, t -> t.setBus(busB)));
        edit(goId, t -> t.setBus(busC)); // chuyến đi nay chạy xe C, dòng cũ nói xe B

        assertThrows(IllegalStateException.class, () -> followUps.apply(line.token()));
        assertTrue(followUps.refresh(List.of(line.token())).isEmpty());
        assertEquals(busA, load(returnId).getBus());
        for (String broken : List.of("", "BUS-1", "BUS-1-2-x-3", "NOPE-1-2-3-4", "PERSON-1-2-3")) {
            assertThrows(IllegalArgumentException.class, () -> followUps.apply(broken), broken);
        }
    }

    // ── Nhãn ở danh sách ─────────────────────────────────────────────────

    @Test
    void theLabels_agreeWithTheLocationRule_andStaySilentWhenTheLocationIsUnknown() {
        Bus nowhere = bus("FU-NOWHERE", 22);
        nowhere.setHomeStation(null);
        trip(back, nowhere, x, null, DAY.atTime(18, 0)); // không biết xe ở đâu; X ở bến nhà
        Trip go = load(goId);
        go.setStatus(TripStatus.CANCELLED); // không ai tới bến xa nữa
        flushAndClear();

        Map<Long, TripFollowUpService.Misplaced> labels = labels();

        for (Trip trip : tripRepository.findAll()) {
            boolean upcoming = trip.getStatus() == TripStatus.ACTIVE;
            Long at = tripService.busStationAt(trip.getBus(), trip.getDepartureTime(), null);
            boolean away = upcoming && at != null && !at.equals(TripService.departureStationOf(trip));
            TripFollowUpService.Misplaced label = labels.get(trip.getId());
            assertEquals(away, label != null && label.busAt() != null, "chuyến #" + trip.getId());
        }
        assertEquals(2, labels.get(returnId).people().size());
        assertEquals(2, labels.size(), "chuyến về (xe A, P, Q) và chuyến 18:00 (chỉ X): " + labels);
    }

    // ── Màn hình ─────────────────────────────────────────────────────────

    @Test
    @SuppressWarnings("unchecked")
    void theEditForm_flashesTheLines_andEachClickKeepsTheOthersOpen() {
        RedirectAttributesModelMap saved = new RedirectAttributesModelMap();
        Trip form = new Trip();
        form.setId(goId);
        form.setDepartureTime(DAY.atTime(8, 0));
        form.setArrivalTimeExpected(DAY.atTime(10, 0));
        form.setTotalSeats(40);
        form.setPrice(new BigDecimal("300000"));
        form.setStatus(TripStatus.ACTIVE);
        controller.updateTrip(form, out.getId(), busB.getId(), x.getUserId(), q.getUserId(), null, saved);
        flushAndClear();
        List<TripFollowUpDto> lines = (List<TripFollowUpDto>) saved.getFlashAttributes().get("followUps");
        assertEquals(2, lines.size(), "" + saved.getFlashAttributes());
        List<String> tokens = lines.stream().map(TripFollowUpDto::token).toList();

        RedirectAttributesModelMap first = new RedirectAttributesModelMap();
        controller.applyFollowUp(tokens.get(0), tokens, first);
        flushAndClear();
        assertEquals(busB, load(returnId).getBus());
        assertEquals(List.of(tokens.get(1)), ((List<TripFollowUpDto>) first.getFlashAttributes().get("followUps"))
                .stream().map(TripFollowUpDto::token).toList());

        RedirectAttributesModelMap again = new RedirectAttributesModelMap();
        controller.applyFollowUp(tokens.get(0), List.of("hỏng"), again);
        assertNotNull(again.getFlashAttributes().get("error"), "dòng đã áp rồi thì bấm lại không làm gì");
        assertEquals(List.of(), again.getFlashAttributes().get("followUps"));
    }

    // =====================================================================

    /** Một lần sửa y như form Sửa: nạp, chụp bản trước, đổi, lưu; rồi hỏi các chuyến cần đổi theo. */
    private List<TripFollowUpDto> edit(Long tripId, Consumer<Trip> change) {
        Trip trip = load(tripId);
        TripService.EditBaseline before = TripService.EditBaseline.of(trip);
        change.accept(trip);
        trip.setBus(busRepository.findById(trip.getBus().getId()).orElseThrow()); // như updateTrip: nạp xe theo id
        trip.setTotalSeats(trip.getBus().getBusType().getCapacity());
        tripService.updateManualTrip(trip, before);
        flushAndClear();
        List<TripFollowUpDto> lines = followUps.after(tripId, before);
        flushAndClear();
        return lines;
    }

    /** Cổng của form Sửa: chỉ xét riêng chuyến về. */
    private boolean gateAccepts(Bus bus) {
        return tripService.validateBusForTripDryRun(busRepository.findById(bus.getId()).orElseThrow(), load(returnId),
                returnId).isValid();
    }

    private TripFollowUpService.Applied apply(TripFollowUpDto line) {
        TripFollowUpService.Applied applied = followUps.apply(line.token());
        flushAndClear();
        return applied;
    }

    private static TripFollowUpDto only(List<TripFollowUpDto> lines) {
        assertEquals(1, lines.size(), "" + lines);
        return lines.get(0);
    }

    private Map<Long, TripFollowUpService.Misplaced> labels() {
        List<Trip> all = tripRepository.findAll();
        Map<Long, TripFollowUpService.Misplaced> labels = followUps.misplaced(all, true);
        assertEquals(labels, followUps.misplaced(all, false), "dùng lại danh sách của trang hay nạp lịch riêng đều như nhau");
        return labels;
    }

    private Trip load(Long id) {
        return tripRepository.findByIdWithDetails(id).orElseThrow();
    }

    private Long trip(Route route, Bus bus, Driver driver, Driver assistant, LocalDateTime departure) {
        Trip t = new Trip();
        t.setRoute(route);
        t.setBus(bus);
        t.setDriver(driver);
        t.setAssistant(assistant);
        t.setDepartureTime(departure);
        t.setArrivalTimeExpected(departure.plusHours(2));
        t.setTotalSeats(bus.getBusType().getCapacity());
        t.setTicketsSold(0);
        t.setPrice(new BigDecimal("300000"));
        t.setStatus(TripStatus.ACTIVE);
        return tripRepository.save(t).getId();
    }

    private Station station(String name) {
        Station s = new Station();
        s.setStationName(name);
        return stationRepository.save(s);
    }

    private Route route(Station from, Station to) {
        Route r = new Route();
        r.setDistanceKm(100.0);
        r.setEstimatedDuration(120);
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

    private Bus bus(String plate, int capacity) {
        BusType type = new BusType();
        type.setTypeName(plate + " type");
        type.setCapacity(capacity);
        Bus b = new Bus();
        b.setLicensePlate(plate);
        b.setBusType(busTypeRepository.save(type));
        b.setLastMaintenanceOdometer(1000.0);
        b.setOdometer(1100.0);
        b.setMaintenanceThreshold(10000.0);
        b.setStatus(BusStatus.READY);
        b.setHomeStation(home);
        return busRepository.save(b);
    }

    private Driver driver(String username) {
        User user = new User();
        user.setUsername(username);
        user.setFullName("Driver " + username);
        user.setPassword("x");
        user.setRole(Role.ROLE_DRIVER);
        Driver d = new Driver();
        d.setUser(user);
        d.setLicenseNumber("FU-" + username);
        d.setExperienceYears(5);
        d.setTotalDrivingHours24h(0.0);
        d.setIsActive(true);
        d.setLicenseExpiryDate(LocalDate.now().plusYears(1));
        d.setHomeStation(home);
        user.setDriver(d);
        return userRepository.save(user).getDriver();
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }
}
