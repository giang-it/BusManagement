package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Bus;
import giang.com.BusManagement.domain.BusStatus;
import giang.com.BusManagement.domain.BusType;
import giang.com.BusManagement.domain.Driver;
import giang.com.BusManagement.domain.HolidayFlow;
import giang.com.BusManagement.domain.Role;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.domain.User;
import giang.com.BusManagement.dto.RecommendationCardDto;
import giang.com.BusManagement.dto.RecommendationViewDto;
import giang.com.BusManagement.dto.WhatIfBottleneck;
import giang.com.BusManagement.dto.WhatIfOutcomeDto;
import giang.com.BusManagement.dto.WhatIfScenarioDto;
import giang.com.BusManagement.repository.BusRepository;
import giang.com.BusManagement.repository.BusTypeRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.TripRepository;
import giang.com.BusManagement.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What-if theo đơn vị nhu cầu (GĐ6, QĐ-17, G6-5), đi qua DB test: hệ số nhân thẳng vào số khách
 * (không kẹp trước), đếm theo chuyến thêm bằng chính tripsNeeded() của dự báo, tiền theo khách tràn —
 * và ở 100% nhu cầu, cùng số chuyến thêm và cùng tiền với các thẻ của màn Đề xuất.
 *
 * Một tuyến 120 km / 2 giờ, xe chuẩn 22 chỗ; lịch sử 45 vé / 50 ghế mỗi ngày lúc 06:00, nên dự báo
 * 45 khách: cần ⌈45 ÷ 22⌉ = 3 chuyến (QĐ-18), tức 2 chuyến thêm mỗi ngày. 5 xe 22 chỗ và 3 tài xế đủ phủ
 * hết: 5 × 2/3 = 3,33 chuyến/ngày theo xe (12 theo tài xế), trừ 1 chuyến của khung chưa xếp lịch (LD-14), còn 2,33. @Transactional nên rollback sau mỗi test.
 */
@SpringBootTest
@Transactional
class WhatIfSimulationServiceTest {

    /** Số ngày của kế hoạch (LD-2): test tính theo nó, nên đổi tầm lên lịch không làm test đỏ. */
    private static final int DAYS = ForecastService.FORECAST_HORIZON_DAYS;

    @Autowired private WhatIfSimulationService whatIfSimulationService;
    @Autowired private RecommendationService recommendationService;
    @Autowired private TripRepository tripRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private BusTypeRepository busTypeRepository;
    @Autowired private BusRepository busRepository;
    @Autowired private UserRepository userRepository;

    private Route route;

    @BeforeEach
    void setUp() {
        BusType seats22 = new BusType();
        seats22.setTypeName("Xe 22 chỗ test GĐ6 " + System.nanoTime());
        seats22.setCapacity(22);
        seats22 = busTypeRepository.save(seats22);

        route = new Route();
        route.setDistanceKm(120.0);
        route.setEstimatedDuration(120);
        route.setSuitableBusType(seats22);
        route.setHolidayFlow(HolidayFlow.LEAVING_HUB);
        route = routeRepository.save(route);

        LocalDate today = LocalDate.now();
        for (int d = 60; d >= 1; d--) {
            Trip t = new Trip();
            t.setRoute(route);
            t.setDepartureTime(today.minusDays(d).atTime(6, 0));
            t.setArrivalTimeExpected(t.getDepartureTime().plusHours(2));
            t.setTotalSeats(50);
            t.setTicketsSold(45);
            t.setPrice(new BigDecimal("120000"));
            t.setStatus(TripStatus.COMPLETED);
            tripRepository.save(t);
        }
        for (int i = 1; i <= 5; i++) {
            Bus bus = new Bus();
            bus.setLicensePlate("GD6-WI-" + i);
            bus.setBrand("TestBrand");
            bus.setBusType(seats22);
            bus.setOdometer(1000.0);
            bus.setLastMaintenanceOdometer(1000.0);
            bus.setMaintenanceThreshold(10000.0);
            bus.setStatus(BusStatus.READY);
            busRepository.save(bus);
        }
        for (int i = 1; i <= 3; i++) {
            User user = new User();
            user.setUsername("gd6-wi-" + i);
            user.setFullName("Driver gd6-wi-" + i);
            user.setPassword("x");
            user.setRole(Role.ROLE_DRIVER);
            Driver driver = new Driver();
            driver.setUser(user);
            driver.setLicenseNumber("LIC-GD6-WI-" + i);
            driver.setExperienceYears(5);
            driver.setTotalDrivingHours24h(0.0);
            driver.setIsActive(true);
            driver.setLicenseExpiryDate(today.plusYears(1));
            user.setDriver(driver);
            userRepository.save(user);
        }
    }

    /** Ở 100%: cùng số chuyến thêm, cùng doanh thu, chi phí và phần "chỉ chạy chuyến có lãi" với màn Đề xuất. */
    @Test
    void atFullDemand_whatIfPlansTheSameExtraTrips_andTheSameMoney_asTheRecommendationCards() {
        WhatIfOutcomeDto baseline = whatIfSimulationService.simulate(new WhatIfScenarioDto()).getBaseline();
        RecommendationViewDto cards = recommendationService.buildRecommendations();

        assertEquals(DAYS, baseline.getHotSlots());
        assertEquals(2 * DAYS, baseline.getExtraTripsNeeded(), "mỗi ngày 2 chuyến thêm");
        assertEquals(cards.getTotalCandidates(), baseline.getExtraTripsNeeded());
        assertEquals(2 * DAYS, baseline.getCoverable());
        assertEquals(0, baseline.getGap());

        BigDecimal revenue = BigDecimal.ZERO;
        BigDecimal cost = BigDecimal.ZERO;
        BigDecimal profitable = BigDecimal.ZERO;
        for (RecommendationCardDto card : cards.getCards()) {
            assertEquals(Integer.valueOf(22), card.getBusCapacity(), "thẻ chạy xe chuẩn, như What-if giả định");
            revenue = revenue.add(card.getEstimatedRevenue());
            cost = cost.add(card.getEstimatedCost());
            if (card.getEstimatedProfit().signum() > 0) {
                profitable = profitable.add(card.getEstimatedProfit());
            }
        }
        assertEquals(0, revenue.compareTo(baseline.getEstimatedRevenue()), revenue + " / " + baseline.getEstimatedRevenue());
        assertEquals(0, cost.compareTo(baseline.getEstimatedCost()));
        assertEquals(cards.getProfitableCount(), baseline.getProfitableTrips());
        assertEquals(DAYS, baseline.getProfitableTrips(), "chuyến thêm 1/2 có lãi, 2/2 lỗ");
        assertEquals(0, profitable.compareTo(baseline.getProfitableProfit()));
    }

    /**
     * 70% của 45 khách là 31,5 khách: vẫn cần 2 chuyến, tức 1 chuyến thêm mỗi ngày. Trước GĐ6 hệ số
     * nhân vào tỉ lệ đã kẹp ở 100% (45 / 22 → 1,0 × 0,7 = 70%) nên màn báo 0. 150% là 67,5 khách:
     * cần 4 chuyến, 3 chuyến thêm mỗi ngày.
     */
    @Test
    void demandFactor_scalesPassengers_notAClampedRate() {
        assertEquals(DAYS, scenario(70).getExtraTripsNeeded());
        assertEquals(DAYS, scenario(70).getHotSlots());
        assertEquals(DAYS, scenario(50).getExtraTripsNeeded(), "22,5 khách / 22 chỗ vẫn vượt 90%");
        assertEquals(3 * DAYS, scenario(150).getExtraTripsNeeded());
    }

    /**
     * Bớt 2 xe, còn 3: 2 chuyến/ngày, trừ 1 chuyến của khung chưa xếp lịch, nên mỗi ngày phủ 1 chuyến thêm. Trong mỗi ngày
     * kế hoạch lấy chuyến có lãi cao nhất trước (cùng thứ tự màn Đề xuất giữ xe), nên tất cả là chuyến
     * thêm 1/2 có lãi, không phải chuyến 2/2 lỗ.
     */
    @Test
    void whenCapacityIsShort_theCoveredPlanTakesTheMostProfitableTripsFirst() {
        WhatIfScenarioDto lever = new WhatIfScenarioDto();
        lever.setDeltaBuses(-2);
        WhatIfOutcomeDto outcome = whatIfSimulationService.simulate(lever).getScenarioOutcome();

        int covered = DAYS;
        assertEquals(2 * DAYS, outcome.getExtraTripsNeeded());
        assertEquals(covered, outcome.getCoverable());
        assertEquals(2 * DAYS - covered, outcome.getGap());
        assertEquals(covered, outcome.getProfitableTrips());
        assertEquals(0, outcome.getEstimatedProfit().compareTo(outcome.getProfitableProfit()), "chỉ toàn chuyến có lãi");
        // Tuyến test không có bến nên không có chiều ngược: mỗi chuyến thêm cộng một lượt về rỗng cùng quãng
        // đường (lãi cả vòng, CT7).
        assertEquals(0, new BigDecimal("1640000").multiply(BigDecimal.valueOf(covered)).compareTo(outcome.getEstimatedCost()),
                "mỗi chuyến 820.000 + 820.000 đ");
    }

    /**
     * LD-14: các chuyến đã có trong lịch dùng xe trước. Mười ngày đầu có thêm 3 chuyến đã xếp trên tuyến khác: 1 + 3 = 4
     * chuyến, quá sức 3,33 chuyến/ngày, nên mười ngày đó không phủ được chuyến thêm nào; các ngày sau vẫn phủ đủ 2 — ngày
     * hết chỗ không làm dừng kế hoạch. Chuyến đã hủy không tính.
     */
    @Test
    void tripsAlreadyInTheSchedule_useTheFleetFirst_dayByDay() {
        Route other = new Route();
        other.setDistanceKm(120.0);
        other.setEstimatedDuration(120);
        other = routeRepository.save(other);
        LocalDate first = firstDay();
        for (int d = 0; d < DAYS; d++) {
            for (int hour : new int[] {9, 10, 11}) {
                Trip t = new Trip();
                t.setRoute(other);
                t.setDepartureTime(first.plusDays(d).atTime(hour, 0));
                t.setArrivalTimeExpected(t.getDepartureTime().plusHours(2));
                t.setTotalSeats(22);
                t.setPrice(new BigDecimal("120000"));
                t.setStatus(d >= 10 ? TripStatus.CANCELLED : hour == 9 ? TripStatus.PENDING_APPROVAL : TripStatus.ACTIVE);
                tripRepository.save(t);
            }
        }

        WhatIfOutcomeDto baseline = whatIfSimulationService.simulate(new WhatIfScenarioDto()).getBaseline();

        assertEquals(2 * DAYS, baseline.getExtraTripsNeeded());
        assertEquals(2 * (DAYS - 10), baseline.getCoverable());
        assertEquals((DAYS + 30.0) / DAYS, baseline.getScheduledPerDay(), 1e-9);
        assertEquals((10.0 / 3 - 1) * (DAYS - 10) / DAYS, baseline.getSparePerDay(), 1e-9);
        assertTrue(baseline.isScheduleShort());
        assertEquals(WhatIfBottleneck.BUS, baseline.getBottleneck());
        assertEquals(0, new BigDecimal("1640000").multiply(BigDecimal.valueOf(2L * (DAYS - 10)))
                .compareTo(baseline.getEstimatedCost()), "tiền là của đúng những chuyến phủ được");
    }

    /** Không cần chuyến thêm nào, nhưng 1 xe không chạy nổi lịch đã có: không được báo "đủ năng lực". */
    @Test
    void whenTheFleetCannotEvenRunTheSchedule_theBottleneckIsNamed_evenWithoutExtraTrips() {
        LocalDate first = firstDay();
        for (int d = 0; d < DAYS; d++) {
            Trip t = new Trip();
            t.setRoute(route);
            t.setDepartureTime(first.plusDays(d).atTime(6, 0));
            t.setArrivalTimeExpected(t.getDepartureTime().plusHours(2));
            t.setTotalSeats(66);
            t.setPrice(new BigDecimal("120000"));
            t.setStatus(TripStatus.ACTIVE);
            tripRepository.save(t);
            Trip second = new Trip();
            second.setRoute(route);
            second.setDepartureTime(first.plusDays(d).atTime(6, 30));
            second.setArrivalTimeExpected(second.getDepartureTime().plusHours(2));
            second.setTotalSeats(22);
            second.setPrice(new BigDecimal("120000"));
            second.setStatus(TripStatus.ACTIVE);
            tripRepository.save(second);
        }
        WhatIfScenarioDto lever = new WhatIfScenarioDto();
        lever.setDeltaBuses(-4);
        lever.setDemandFactorPercent(50); // 22,5 khách: cần 2 chuyến, khung đã có 2

        WhatIfOutcomeDto outcome = whatIfSimulationService.simulate(lever).getScenarioOutcome();

        assertEquals(0, outcome.getExtraTripsNeeded());
        assertEquals(0, outcome.getGap());
        assertTrue(outcome.isScheduleShort());
        assertEquals(WhatIfBottleneck.BUS, outcome.getBottleneck());
    }

    /** Ngày đầu của kế hoạch: ngày mai, vì lịch sử tới hôm qua. */
    private LocalDate firstDay() {
        return whatIfSimulationService.simulate(new WhatIfScenarioDto()).getForecastFrom();
    }

    private WhatIfOutcomeDto scenario(int demandFactorPercent) {
        WhatIfScenarioDto lever = new WhatIfScenarioDto();
        lever.setDemandFactorPercent(demandFactorPercent);
        return whatIfSimulationService.simulate(lever).getScenarioOutcome();
    }
}
