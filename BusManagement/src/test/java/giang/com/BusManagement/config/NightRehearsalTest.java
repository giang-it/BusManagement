package giang.com.BusManagement.config;

import giang.com.BusManagement.config.HistorySimulation.RouteProfile;
import giang.com.BusManagement.domain.RegularTimetable;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.dto.RegularTimetableRunDto;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.service.RegularTimetableService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TỔNG DUYỆT NHIỀU ĐÊM (Phase 9 P9-6) — KHÔNG thuộc bộ test thường: chỉ chạy khi có {@code -Drehearsal=true}, và
 * chỉ trên một BẢN SAO của DB thật nạp vào {@code busmanagement_test} (skill verify, "Write paths"). ddl-auto=update
 * để bản sao không bị xoá; nó GHI vào bản sao, nên mỗi lần chạy cần một bản sao mới.
 *
 * <pre>
 *   ./mvnw -o test -Dtest=NightRehearsalTest -Drehearsal=true
 * </pre>
 *
 * Đồng hồ dời ngày: mỗi "đêm" gọi đúng ba bước của job đêm (NightlyDispatchService) với now = ngày đó 01:00 — khách
 * ảo đặt vé, đóng khung, lịch thường lệ. Vòng dự báo bị bỏ qua vì dự báo đọc ngày thật. Kịch bản: bốn đêm liên tiếp
 * từ ngày mai, tắt máy ba đêm, một lần chạy bù, rồi một đêm bình thường. Sau mỗi đêm kiểm trên mọi khung 06/12/18 của
 * tuyến lịch thường lệ, từ hôm nay tới hết lịch:
 * <ul>
 * <li>khung có chuyến bán được TỪ TRƯỚC lần chạy: số khách ảo đã ghi (có chỗ + bị từ chối) đúng bằng số tới hạn
 * {@link SimulatedCustomers#dueBy}; khung chỉ có chuyến chờ duyệt hay chuyến lịch vừa tạo trong lần chạy (bước lịch
 * chạy sau bước khách ảo, ĐV-11): không quá số tới hạn — khách chờ đêm sau;</li>
 * <li>vé trên chuyến = tổng dòng BOOKED — khung đã lệch từ trước khi chạy (ví dụ vé bị sửa ngoài app) phải giữ đúng
 * độ lệch cũ;</li>
 * <li>khung có khách ảo bị từ chối thì không còn ghế; không chuyến nào bán quá ghế; dòng BOOKED chỉ trỏ vào chuyến
 * bán được; không chuyến nào đã tới nơi mà chưa được đóng.</li>
 * </ul>
 * Job 10 giây vẫn chạy theo đồng hồ thật trong lúc này và có thể tạo vài chuyến tăng cường chờ duyệt (không tài xế):
 * đó là hệ quả của việc dời đồng hồ, được đếm riêng.
 */
@EnabledIfSystemProperty(named = "rehearsal", matches = "true")
@SpringBootTest(properties = { "spring.jpa.hibernate.ddl-auto=update", "dispatch.nightly.enabled=false" })
class NightRehearsalTest {

    @Autowired private SimulatedCustomers customers;
    @Autowired private SimulatedOperations operations;
    @Autowired private RegularTimetableService timetable;
    @Autowired private RouteRepository routeRepository;
    @Autowired private JdbcTemplate jdbc;

    @Value(RegularTimetable.ROUTE_IDS_PROPERTY)
    private List<Long> routeIds;

    @Test
    void fourNights_threeNightsOff_aCatchUp_thenANormalNight() {
        assertEquals("busmanagement_test", jdbc.queryForObject("SELECT DATABASE()", String.class), "chỉ chạy trên bản sao");
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM bookings", Integer.class) > 0,
                "bản sao phải có dữ liệu đặt vé (nạp bản sao DB thật trước)");
        LocalDate today = LocalDate.now();
        LocalDateTime started = jdbc.queryForObject("SELECT NOW(6)", Timestamp.class).toLocalDateTime();
        Map<String, Integer> baseline = ticketGaps();

        List<LocalDate> nights = List.of(today.plusDays(1), today.plusDays(2), today.plusDays(3), today.plusDays(4),
                /* tắt máy ba đêm */ today.plusDays(8), today.plusDays(9));
        List<String> violations = new ArrayList<>();
        for (LocalDate day : nights) {
            LocalDateTime now = day.atTime(1, 0);
            LocalDateTime runStart = jdbc.queryForObject("SELECT NOW(6)", Timestamp.class).toLocalDateTime();
            long t0 = System.currentTimeMillis();
            SimulatedCustomers.Result c = customers.bookDueCustomers(now, routeIds);
            SimulatedOperations.Result o = operations.closeFinishedTrips(now, routeIds);
            RegularTimetableRunDto t = timetable.generate(day, RegularTimetableService.DEFAULT_DAYS + 1);
            List<String> found = check(today, day, now, runStart, baseline);
            System.out.printf("REHEARSAL %s: khách +%d / từ chối %d / %d khung / chờ %d | đóng %d chuyến (%d khung, %d vé),"
                    + " hủy chờ duyệt %d, bảo trì %s, chờ tới nơi %d | lịch +%d (+%d chờ phân công) | %d ms | vi phạm %d%n",
                    day, c.booked(), c.refused(), c.slots(), c.waitingSlots(), o.closedTrips(), o.closedSlots(), o.tickets(),
                    o.cancelledPending(), o.serviced(), o.waitingSlots(), t.getCreated(), t.getPending(),
                    System.currentTimeMillis() - t0, found.size());
            found.stream().limit(10).forEach(v -> System.out.println("REHEARSAL   ✗ " + v));
            violations.addAll(found);
        }
        Integer artefacts = jdbc.queryForObject("SELECT COUNT(*) FROM trips WHERE is_extra_trip = 1 AND created_at >= ?"
                + " AND MINUTE(departure_time) = 30", Integer.class, Timestamp.valueOf(started));
        System.out.println("REHEARSAL khung lệch vé từ trước (giữ nguyên độ lệch): " + baseline);
        System.out.println("REHEARSAL chuyến tăng cường job 10 giây tạo theo đồng hồ thật trong lúc chạy: " + artefacts);
        assertTrue(violations.isEmpty(), violations.size() + " vi phạm, ví dụ: " + violations.stream().limit(5).toList());
    }

    /** Khung có dòng đặt vé mà vé trên chuyến ≠ tổng dòng BOOKED: "tuyến|đầu khung" → (dòng BOOKED − vé). */
    private Map<String, Integer> ticketGaps() {
        Map<String, Integer> gaps = new HashMap<>();
        for (Map<String, Object> row : jdbc.queryForList("SELECT b.route_id, DATE_FORMAT(b.slot_start, '%Y-%m-%d %H:00:00') s,"
                + " SUM(IF(b.outcome = 'BOOKED', b.quantity, 0)) booked,"
                + " (SELECT COALESCE(SUM(t.tickets_sold), 0) FROM trips t WHERE t.route_id = b.route_id AND t.is_deleted = 0"
                + "   AND t.status IN ('ACTIVE', 'DEPARTED', 'COMPLETED') AND t.departure_time >= b.slot_start"
                + "   AND t.departure_time < b.slot_start + INTERVAL 1 HOUR) tickets"
                + " FROM bookings b GROUP BY b.route_id, b.slot_start")) {
            int gap = num(row.get("booked")) - num(row.get("tickets"));
            if (gap != 0) {
                gaps.put(row.get("route_id") + "|" + row.get("s"), gap);
            }
        }
        return gaps;
    }

    private List<String> check(LocalDate today, LocalDate day, LocalDateTime now, LocalDateTime runStart,
            Map<String, Integer> baseline) {
        List<String> v = new ArrayList<>();
        List<Route> routes = routeRepository.findAllWithStations().stream().filter(r -> routeIds.contains(r.getId())).toList();
        Map<Long, RouteProfile> profiles = HistoricalDataBackfill.profilesOf(routes);
        HistorySimulation sim = new HistorySimulation(HistoricalDataBackfill.RANDOM_SEED, List.copyOf(profiles.values()), day);
        String ids = routeIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        String slotExpr = "DATE_FORMAT(departure_time, '%Y-%m-%d %H:00:00')";

        Map<String, Map<String, Object>> bookings = new HashMap<>();
        for (Map<String, Object> b : jdbc.queryForList("SELECT route_id, DATE_FORMAT(slot_start, '%Y-%m-%d %H:00:00') s,"
                + " SUM(IF(source = 'SIMULATED', quantity, 0)) sim, SUM(IF(outcome = 'BOOKED', quantity, 0)) booked,"
                + " SUM(IF(source = 'SIMULATED' AND outcome = 'REFUSED', quantity, 0)) sim_refused"
                + " FROM bookings GROUP BY route_id, DATE_FORMAT(slot_start, '%Y-%m-%d %H:00:00')")) {
            bookings.put(b.get("route_id") + "|" + b.get("s"), b);
        }
        for (Map<String, Object> s : jdbc.queryForList("SELECT route_id, " + slotExpr + " s, HOUR(departure_time) h,"
                + " SUM(IF(status IN ('ACTIVE', 'DEPARTED', 'COMPLETED'), tickets_sold, 0)) tickets,"
                + " SUM(IF(status IN ('ACTIVE', 'DEPARTED', 'COMPLETED'), total_seats, 0)) seats,"
                + " SUM(status IN ('ACTIVE', 'DEPARTED', 'COMPLETED') AND created_at < ?) sold_before_run"
                + " FROM trips WHERE is_deleted = 0 AND route_id IN (" + ids + ") AND HOUR(departure_time) IN (6, 12, 18)"
                + " AND departure_time >= ? AND departure_time < ? GROUP BY route_id, " + slotExpr + ", HOUR(departure_time)",
                Timestamp.valueOf(runStart), Timestamp.valueOf(today.atStartOfDay()),
                Timestamp.valueOf(day.plusDays(8).atStartOfDay()))) {
            long routeId = ((Number) s.get("route_id")).longValue();
            String key = routeId + "|" + s.get("s");
            LocalDateTime start = LocalDateTime.parse(((String) s.get("s")).replace(' ', 'T'));
            int demand = sim.demand(profiles.get(routeId), start.toLocalDate(),
                    HistorySimulation.DEPARTURE_HOURS.indexOf(((Number) s.get("h")).intValue()));
            int due = SimulatedCustomers.dueBy(demand, start.toLocalDate(), day);
            boolean soldBeforeRun = num(s.get("sold_before_run")) > 0;
            Map<String, Object> b = bookings.getOrDefault(key, Map.of());
            int simRows = num(b.get("sim"));
            int tickets = num(s.get("tickets"));
            if (soldBeforeRun && simRows != due) {
                v.add(key + ": khách ảo đã ghi " + simRows + " ≠ tới hạn " + due + " (D=" + demand + ")");
            }
            if (!soldBeforeRun && simRows > due) {
                v.add(key + ": khung chưa bán mà đã ghi " + simRows + " > tới hạn " + due);
            }
            int gap = num(b.get("booked")) - tickets;
            if (gap != baseline.getOrDefault(key, 0)) {
                v.add(key + ": dòng BOOKED − vé = " + gap + ", trước khi chạy " + baseline.getOrDefault(key, 0));
            }
            if (num(b.get("sim_refused")) > 0 && tickets < num(s.get("seats"))) {
                v.add(key + ": có khách ảo bị từ chối mà khung còn " + (num(s.get("seats")) - tickets) + " ghế");
            }
        }
        Integer unclosed = jdbc.queryForObject("SELECT COUNT(*) FROM trips t JOIN routes r ON r.id = t.route_id"
                + " WHERE t.is_deleted = 0 AND t.status IN ('ACTIVE', 'DEPARTED') AND t.route_id IN (" + ids + ")"
                + " AND HOUR(t.departure_time) IN (6, 12, 18) AND MINUTE(t.departure_time) = 0"
                + " AND COALESCE(t.arrival_time_expected, t.departure_time + INTERVAL r.estimated_duration MINUTE) <= ?"
                + " AND NOT EXISTS (SELECT 1 FROM trips x WHERE x.route_id = t.route_id AND x.is_deleted = 0"
                + "   AND x.status IN ('ACTIVE', 'DEPARTED') AND x.departure_time >= t.departure_time"
                + "   AND x.departure_time < t.departure_time + INTERVAL 1 HOUR"
                + "   AND COALESCE(x.arrival_time_expected, x.departure_time) > ?)", Integer.class,
                Timestamp.valueOf(now), Timestamp.valueOf(now));
        if (unclosed > 0) {
            v.add(unclosed + " chuyến đã tới nơi mà chưa được đóng");
        }
        Integer over = jdbc.queryForObject("SELECT COUNT(*) FROM trips WHERE is_deleted = 0 AND tickets_sold > total_seats",
                Integer.class);
        if (over > 0) {
            v.add(over + " chuyến bán quá ghế");
        }
        Integer badBooked = jdbc.queryForObject("SELECT COUNT(*) FROM bookings b JOIN trips t ON t.id = b.trip_id"
                + " WHERE b.outcome = 'BOOKED' AND (t.status IN ('PENDING_APPROVAL', 'CANCELLED') OR t.is_deleted = 1)",
                Integer.class);
        if (badBooked > 0) {
            v.add(badBooked + " dòng BOOKED trỏ vào chuyến không bán");
        }
        return v;
    }

    private static int num(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }
}
