package giang.com.BusManagement.config;

import giang.com.BusManagement.domain.Bus;
import giang.com.BusManagement.domain.HolidayCalendar;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.repository.BusRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.TripRepository;
import giang.com.BusManagement.service.BusService;
import giang.com.BusManagement.service.TripService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * VẬN HÀNH MÔ PHỎNG (route pairs CT8a, CM-23 cách V4) — bước đóng khung của job đêm, ngay SAU bước khách ảo đặt vé
 * ({@link SimulatedCustomers}, Phase 9 P9-3, ĐV-11). Không ai bấm "Xuất phát / Hoàn thành", nên chuyến thường lệ đã
 * chạy xong vẫn nằm ở trạng thái mở bán: dự báo (chỉ học chuyến COMPLETED) không có thêm quan sát nào, Bảng điều
 * hành đầy chuyến "trễ giờ", và km của xe không bao giờ vào odometer. Bước này "vận hành" thay nhà xe:
 *
 * <ul>
 * <li>Mỗi KHUNG (tuyến × ngày × giờ khung) của các tuyến lịch thường lệ mà mọi chuyến đang bán hay đang chạy đều
 * đã tới nơi: mỗi chuyến giữ ĐÚNG số vé đã đặt — khách ảo của bước trước cộng vé bán ở quầy (Phase 9 P9-4, ĐV-7).
 * Bước này không tự thêm vé nào. Trước P9-4 nó "rót" số khách mô phỏng của khung vào các chuyến lúc đóng; nay khách
 * ảo đã đặt dần trong những ngày mở bán, người không có chỗ đã được ghi "bị từ chối", nên rót lại sẽ đếm họ hai lần
 * (một lần bị từ chối, một lần thành vé của chuyến tăng cường duyệt muộn) và nuốt vé quầy vào số khách ảo.
 * Khung bán hết hay có người bị từ chối thì dự báo hiểu là nhu cầu ≥ vé + số bị từ chối (D1, ĐV-4).</li>
 * <li>Rồi đúng FSM: ACTIVE → DEPARTED → COMPLETED qua {@link TripService#updateTripStatus} — xe về READY,
 * odometer cộng quãng đường tuyến. {@code Trip} mang {@code @DynamicUpdate}, nên đổi trạng thái không ghi lại cột
 * vé. Không ai thêm vé vào khung lúc này: quầy chỉ bán chuyến chưa tới giờ chạy, khách ảo đặt ở bước trước trong
 * cùng lần chạy, và job đêm không chạy chồng.</li>
 * <li>Lỗi #29 (ruling V3): trước khi đóng, mỗi chuyến chưa xuất phát của khung được hỏi đúng luật Xuất phát của
 * {@link TripService#departRefusalReason}. Xe còn chuyến khởi hành trước mà vẫn DEPARTED (Admin bấm Xuất phát rồi
 * quên Hoàn thành, thường ở tuyến ngoài lịch) thì bỏ qua CẢ khung — dự báo không đọc nửa khung — và báo lý do; các khung
 * khác vẫn đóng. Không bỏ qua thì updateTripStatus ném giữa vòng lặp và cả bước rollback. Khung đó tự đóng ở lần chạy
 * sau khi chuyến kia được hoàn thành. Chuyến 18:00 đã được bấm Xuất phát thì KHÔNG chặn việc ghi bù chuyến 12:00 của
 * cùng xe: xe vẫn giữ TRAVELING (xem updateTripStatus).</li>
 * <li>Ngày bảo trì dự kiến (CT7d) đã qua: xe đã đứng ở bến nhà cả ngày đó như lịch xếp, nên lần bảo trì được ghi
 * nhận ({@link BusService#recordPlannedService}) đúng thứ tự thời gian giữa các chuyến của xe.</li>
 * <li>Chuyến chờ duyệt đã qua giờ khởi hành (không ai duyệt) → CANCELLED, qua FSM; lượt của vòng job 10 giây thì cả
 * vòng ({@link TripService#cancelExpiredPending}, LD-12).</li>
 * </ul>
 *
 * Không mô phỏng bão hay hủy chuyến đã lên lịch (giữ nguyên chuỗi vị trí của xe và người). Chuyến ngoài các tuyến
 * lịch thường lệ, hay khởi hành ngoài giờ khung, không bị đụng tới. Ngày nằm ngoài lịch ngày lễ thì bỏ qua như bước
 * khách ảo — đóng khung khi khách ảo không đặt được sẽ để lại những ngày 0 vé trong dữ liệu học. Bật / tắt cùng bước
 * khách ảo bằng {@code dispatch.nightly.simulate-operations}.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SimulatedOperations {

    private static final List<TripStatus> RUNNING = List.of(TripStatus.ACTIVE, TripStatus.DEPARTED);

    private final TripRepository tripRepository;
    private final RouteRepository routeRepository;
    private final BusRepository busRepository;
    private final TripService tripService;
    private final BusService busService;

    /** Các tuyến của lịch thường lệ — cùng khoá cấu hình với bộ sinh và lịch thật (CM-4). */
    @Value(giang.com.BusManagement.domain.RegularTimetable.ROUTE_IDS_PROPERTY)
    private List<Long> routeIds;

    /**
     * @param closedTrips     số chuyến vừa chuyển COMPLETED
     * @param closedSlots     số khung đã đóng
     * @param tickets         tổng số vé (khách ảo + quầy) của các chuyến vừa đóng
     * @param cancelledPending số chuyến chờ duyệt đã qua giờ, vừa hủy
     * @param serviced        các lần bảo trì vừa ghi nhận ("biển số dd/MM")
     * @param waitingSlots    khung đã khởi hành nhưng còn chuyến chưa tới nơi — để lần sau
     * @param blockedSlots    khung chưa đóng vì xe còn chuyến trước đang chạy (lỗi #29): "khung …: lý do" — để lần sau
     * @param skipped         lý do không làm gì, hay null
     */
    public record Result(int closedTrips, int closedSlots, int tickets, int cancelledPending, List<String> serviced,
            int waitingSlots, List<String> blockedSlots, String skipped) {
        static Result skipped(String reason) {
            return new Result(0, 0, 0, 0, List.of(), 0, List.of(), reason);
        }
    }

    /** Một việc theo thời gian: đóng một khung, hay ghi nhận một ngày bảo trì đã qua. */
    private record Step(LocalDateTime at, List<Trip> slot, Bus serviced) {
    }

    @Transactional
    public Result closeFinishedTrips(LocalDateTime now) {
        return closeFinishedTrips(now, routeIds);
    }

    /** Như trên, cho một danh sách tuyến cho trước (test truyền tuyến của chính nó). */
    @Transactional
    Result closeFinishedTrips(LocalDateTime now, List<Long> routeIdsToRun) {
        LocalDate today = now.toLocalDate();
        if (!HolidayCalendar.covers(today)) {
            return Result.skipped("ngày " + today + " nằm ngoài lịch ngày lễ của mô phỏng");
        }
        List<Route> routes = routeRepository.findAllWithStations().stream()
                .filter(route -> routeIdsToRun != null && routeIdsToRun.contains(route.getId()))
                .toList();
        if (routes.isEmpty()) {
            return Result.skipped("không có tuyến nào của lịch thường lệ");
        }
        List<Long> ids = routes.stream().map(Route::getId).toList();
        LocalDateTime epoch = HistorySimulation.EPOCH.atStartOfDay();

        int cancelledPending = 0;
        for (Trip pending : tripRepository.findPlanTrips(ids, List.of(TripStatus.PENDING_APPROVAL), epoch, now)) {
            // LD-12: lượt của vòng job 10 giây thì hủy cả vòng, kể cả lượt chưa tới giờ
            cancelledPending += tripService.cancelExpiredPending(pending.getId());
        }

        // Khung → các chuyến đang bán / đang chạy đã khởi hành; chỉ giờ khung mới có nhu cầu mô phỏng.
        Map<String, List<Trip>> slots = new TreeMap<>();
        for (Trip trip : tripRepository.findPlanTrips(ids, RUNNING, epoch, now)) {
            if (HistorySimulation.DEPARTURE_HOURS.contains(trip.getDepartureTime().getHour())) {
                slots.computeIfAbsent(slotKey(trip), key -> new ArrayList<>()).add(trip);
            }
        }
        List<Step> steps = new ArrayList<>();
        int waiting = 0;
        for (List<Trip> slot : slots.values()) {
            if (slot.stream().allMatch(trip -> !arrival(trip).isAfter(now))) {
                steps.add(new Step(slotStart(slot.get(0)), slot, null));
            } else {
                waiting++;
            }
        }
        for (Bus bus : busRepository.findAll()) {
            for (LocalDate day : bus.allPlannedMaintenanceDays().headSet(today, false)) { // LD-5: tắt máy lâu thì có thể nhiều ngày
                steps.add(new Step(day.atStartOfDay(), null, bus));
            }
        }
        steps.sort(Comparator.comparing(Step::at));

        int closedTrips = 0;
        int closedSlots = 0;
        int tickets = 0;
        List<String> serviced = new ArrayList<>();
        List<String> blockedSlots = new ArrayList<>();
        for (Step step : steps) {
            if (step.serviced() != null) {
                serviced.add(step.serviced().getLicensePlate() + " "
                        + String.format("%02d/%02d", step.at().getDayOfMonth(), step.at().getMonthValue()));
                busService.recordPlannedService(step.serviced(), step.at().toLocalDate());
                continue;
            }
            String blocked = departRefusal(step.slot());
            if (blocked != null) {
                blockedSlots.add(blocked);
                continue;
            }
            tickets += close(step.slot());
            closedTrips += step.slot().size();
            closedSlots++;
        }

        log.info("🌙 [Job đêm] Vận hành mô phỏng: đóng {} chuyến ({} khung, {} vé), hủy {} chuyến chờ duyệt đã qua giờ, "
                + "bảo trì {}, {} khung chờ chuyến tới nơi, {} khung chờ xe về", closedTrips, closedSlots, tickets,
                cancelledPending, serviced, waiting, blockedSlots.size());
        blockedSlots.forEach(blocked -> log.warn("🌙 [Job đêm] Chưa đóng {}", blocked));
        return new Result(closedTrips, closedSlots, tickets, cancelledPending, serviced, waiting, blockedSlots, null);
    }

    /**
     * Đóng một khung: từng chuyến đi hết FSM với đúng số vé nó đang có (P9-4 — không rót thêm). Trả tổng vé của các
     * chuyến vừa đóng.
     */
    private int close(List<Trip> slot) {
        int tickets = 0;
        List<Trip> ordered = slot.stream()
                .sorted(Comparator.comparing(Trip::getDepartureTime).thenComparing(Trip::getId))
                .toList();
        for (Trip trip : ordered) {
            tickets += trip.getTicketsSold();
            if (trip.getStatus() == TripStatus.ACTIVE) {
                tripService.updateTripStatus(trip.getId(), TripStatus.DEPARTED);
            }
            tripService.updateTripStatus(trip.getId(), TripStatus.COMPLETED);
        }
        return tickets;
    }

    private static LocalDateTime arrival(Trip trip) {
        if (trip.getArrivalTimeExpected() != null) {
            return trip.getArrivalTimeExpected();
        }
        Integer minutes = trip.getRoute().getEstimatedDuration();
        return trip.getDepartureTime().plusMinutes(minutes != null ? minutes : 0);
    }

    /**
     * Lỗi #29: khung có chuyến chưa xuất phát mà xe chưa về từ chuyến trước → "khung HH:mm dd/MM, tuyến #id: lý do";
     * không thì null. Hỏi đúng luật của {@link TripService#departRefusalReasons}, một câu truy vấn cho cả khung.
     */
    private String departRefusal(List<Trip> slot) {
        List<Trip> notDeparted = slot.stream().filter(trip -> trip.getStatus() == TripStatus.ACTIVE).toList();
        java.util.Map<Long, String> refusals = tripService.departRefusalReasons(notDeparted);
        if (refusals.isEmpty()) {
            return null;
        }
        Trip first = slot.get(0);
        return "khung " + slotStart(first).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm dd/MM"))
                + ", tuyến #" + first.getRoute().getId() + ": " + refusals.values().iterator().next();
    }

    private static LocalDateTime slotStart(Trip trip) {
        return trip.getDepartureTime().toLocalDate().atTime(trip.getDepartureTime().getHour(), 0);
    }

    /** Khoá sắp được theo thời gian: "yyyy-MM-ddTHH|routeId". */
    private static String slotKey(Trip trip) {
        return slotStart(trip) + "|" + String.format("%06d", trip.getRoute().getId());
    }
}
