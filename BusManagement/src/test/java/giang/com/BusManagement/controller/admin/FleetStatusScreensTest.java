package giang.com.BusManagement.controller.admin;

import giang.com.BusManagement.domain.Bus;
import giang.com.BusManagement.domain.BusStatus;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.dto.BusAlertDto;
import giang.com.BusManagement.dto.DashboardOverviewDto;
import giang.com.BusManagement.dto.FleetStatsDto;
import giang.com.BusManagement.repository.BusRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.TripRepository;
import giang.com.BusManagement.service.DashboardService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Lỗi #53, #54 — hai con số về đội xe mà màn hình từng nói sai.
 *
 * <p>#53: xe chạy 4.995 / 5.000 km từ lần bảo trì, Dashboard báo "Sắp đến hạn" còn Quản lý xe ghi "An Toàn". Luật nằm ở
 * Bus từ đầu, chỉ template quên hỏi, nên test đọc HTML thật của trang Quản lý xe rồi so từng xe với Dashboard. So theo
 * biểu tượng của huy hiệu, không theo chữ.
 *
 * <p>#54: "tỉ lệ xe vận hành" đếm cờ TRAVELING nên đứng yên; nay đếm xe có chuyến hôm nay.
 *
 * <p>Chạy trên busmanagement_test, @Transactional nên mọi bản ghi được rollback.
 */
@SpringBootTest
@Transactional
class FleetStatusScreensTest {

    @Autowired private WebApplicationContext context;
    @Autowired private DashboardService dashboardService;
    @Autowired private BusRepository busRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private TripRepository tripRepository;
    @Autowired private EntityManager em;

    private final LocalDateTime today = LocalDate.now().atStartOfDay();

    // ── #53 ──

    @Test
    void theBusList_andTheDashboard_giveEveryBusTheSameMaintenanceStatus() throws Exception {
        bus("FLEET-OK", 100.0, 5000.0);
        bus("FLEET-89", 4499.0, 5000.0);
        bus("FLEET-90", 4500.0, 5000.0);
        bus("FLEET-NEAR", 4995.0, 5000.0);
        bus("FLEET-DUE", 5000.0, 5000.0);
        bus("FLEET-LATE", 6000.0, 5000.0);

        Map<String, String> list = statusesOnTheBusList();

        assertEquals("ok", list.get("FLEET-OK"));
        assertEquals("ok", list.get("FLEET-89"));
        assertEquals("near", list.get("FLEET-90"));
        assertEquals("near", list.get("FLEET-NEAR"));
        assertEquals("overdue", list.get("FLEET-DUE"));
        assertEquals("overdue", list.get("FLEET-LATE"));

        Map<String, String> dashboard = new TreeMap<>();
        for (Bus bus : busRepository.findAll()) {
            dashboard.put(bus.getLicensePlate(), "ok");
        }
        DashboardOverviewDto overview = overview();
        for (BusAlertDto alert : overview.getOperational().getMaintenanceAlertsPreview()) {
            dashboard.put(alert.getLicensePlate(), alert.isOverdue() ? "overdue" : "near");
        }
        assertEquals(dashboard, list, "hai màn phải ra cùng tình trạng cho từng xe");
        assertEquals(2, overview.getOperational().getMaintenanceOverdueCount());
        assertEquals(2, overview.getOperational().getMaintenanceNearCount());
    }

    /** Biển số → ok / near / overdue, đọc từ HTML của /admin/buses theo biểu tượng của huy hiệu. */
    private Map<String, String> statusesOnTheBusList() throws Exception {
        em.flush();
        em.clear();
        String html = MockMvcBuilders.webAppContextSetup(context).build().perform(get("/admin/buses"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Map<String, String> statuses = new TreeMap<>();
        for (String row : html.split("<tr")) {
            Matcher plate = Pattern.compile("text-uppercase\"[^>]*>([^<]+)<").matcher(row);
            if (plate.find()) {
                boolean overdue = row.contains("bi-exclamation-octagon");
                boolean near = row.contains("bi-exclamation-triangle");
                boolean ok = row.contains("border-success");
                assertEquals(1, (overdue ? 1 : 0) + (near ? 1 : 0) + (ok ? 1 : 0), "đúng một huy hiệu: " + row);
                statuses.put(plate.group(1).strip(), overdue ? "overdue" : near ? "near" : "ok");
            }
        }
        return statuses;
    }

    // ── #54 ──

    @Test
    void theOperatingRate_countsBusesWithATripToday_eachOnce_withoutCancelledTrips() {
        Bus twice = bus("RATE-A", 0.0, 5000.0);
        trip(twice, today.plusHours(6), 3, TripStatus.COMPLETED);
        trip(twice, today.plusHours(12), 3, TripStatus.ACTIVE);
        trip(bus("RATE-B", 0.0, 5000.0), today.plusHours(23), 5, TripStatus.ACTIVE); // tới nơi sáng mai
        trip(bus("RATE-C", 0.0, 5000.0), today.minusHours(3), 5, TripStatus.DEPARTED); // đi 21:00 hôm qua, còn chạy
        // Không tính: đã hủy, tới nơi đúng 00:00 hôm nay, đi lúc 00:00 ngày mai, không có chuyến, chỉ mang cờ TRAVELING.
        trip(bus("RATE-D", 0.0, 5000.0), today.plusHours(8), 3, TripStatus.CANCELLED);
        trip(bus("RATE-E", 0.0, 5000.0), today.minusHours(6), 6, TripStatus.COMPLETED);
        trip(bus("RATE-F", 0.0, 5000.0), today.plusDays(1), 3, TripStatus.ACTIVE);
        Bus flagged = bus("RATE-G", 0.0, 5000.0);
        flagged.setStatus(BusStatus.TRAVELING);
        busRepository.save(flagged);

        FleetStatsDto fleet = overview().getStrategic().getFleet();

        assertEquals(3, fleet.getBusesWithTripToday());
        assertEquals(busRepository.count(), fleet.getTotalBuses());
        assertEquals(3.0 / fleet.getTotalBuses(), fleet.getUtilizationRate(), 1e-9);
    }

    private DashboardOverviewDto overview() {
        em.flush();
        em.clear();
        return dashboardService.getOverview();
    }

    private Bus bus(String plate, double kmSinceMaintenance, double threshold) {
        Bus bus = new Bus();
        bus.setLicensePlate(plate);
        bus.setBrand("FLEET");
        bus.setOdometer(10000.0 + kmSinceMaintenance);
        bus.setLastMaintenanceOdometer(10000.0);
        bus.setMaintenanceThreshold(threshold);
        bus.setStatus(BusStatus.READY);
        return busRepository.save(bus);
    }

    private void trip(Bus bus, LocalDateTime departure, int hours, TripStatus status) {
        Route route = new Route();
        route.setDistanceKm(100.0);
        route.setEstimatedDuration(hours * 60);
        Trip trip = new Trip();
        trip.setRoute(routeRepository.save(route));
        trip.setBus(bus);
        trip.setDepartureTime(departure);
        trip.setArrivalTimeExpected(departure.plusHours(hours));
        trip.setTotalSeats(40);
        trip.setStatus(status);
        tripRepository.save(trip);
    }
}
