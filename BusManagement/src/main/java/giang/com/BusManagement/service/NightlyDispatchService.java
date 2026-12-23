package giang.com.BusManagement.service;

import giang.com.BusManagement.config.SimulatedCustomers;
import giang.com.BusManagement.config.SimulatedOperations;
import giang.com.BusManagement.dto.NightlyRunDto;
import giang.com.BusManagement.dto.RegularTimetableRunDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * JOB ĐÊM (route pairs CT8, QĐ-24; CM-10 cách T2). Các bước chạy theo thứ tự, mỗi bước trong transaction riêng
 * (bước khách ảo: mỗi khung một transaction) — bước nào lỗi thì ghi lại, các bước sau vẫn chạy, TRỪ bước đóng khung
 * khi bước khách ảo lỗi (xem dưới):
 * <ol>
 * <li>khách ảo đặt vé ({@link SimulatedCustomers}, Phase 9 P9-3, ĐV-11): ĐỨNG ĐẦU, trước bước đóng khung, để khách
 * của ngày xe chạy (và khách đặt bù khi chạy bù) vào chuyến trước khi chuyến bị đóng — chỉ khi bật
 * {@code dispatch.nightly.simulate-operations};</li>
 * <li>vận hành mô phỏng: đóng các chuyến đã chạy xong với đúng số vé đã đặt ({@link SimulatedOperations}, CM-23 V4;
 * Phase 9 P9-4) — chỉ khi bật {@code dispatch.nightly.simulate-operations}, và chỉ khi bước khách ảo không lỗi: bước
 * đóng khung không còn tự thêm vé, nên đóng một khung mà khách ảo chưa đặt xong sẽ để nó thiếu khách mãi mãi (chuyến
 * đã COMPLETED không nhận khách nữa). Bỏ qua lần này thì lần chạy sau đặt nốt rồi mới đóng, như chạy bù (ĐV-10);</li>
 * <li>lịch thường lệ luôn đủ tới D+7 ({@link RegularTimetableService#generateWaiting}, CM-14) — khung đã có chuyến
 * thì bỏ qua, ngày bảo trì CT7d tự xếp theo; Admin đang bấm "Tạo lịch" thì bước này chờ lần đó xong (lỗi #42);</li>
 * <li>dự báo học lại (trong bước 4: ForecastService khớp lại khi dữ liệu đổi, dùng lại khi không);</li>
 * <li>vòng tăng cường chờ duyệt cho D+3…D+7, rút vòng không còn cần ({@link ForecastLoopService}).</li>
 * </ol>
 *
 * Ba cách kích hoạt: hẹn giờ ({@code dispatch.nightly.cron}, mặc định 01:00 — đã sang ngày mới, trước chuyến
 * 06:00), MỘT lần chạy bù khi app khởi động (app chạy trên máy cá nhân, đêm thường tắt), và nút "Chạy ngay" của màn
 * Đề xuất. Mọi bước chạy lại được an toàn, nên chạy hai lần một ngày không sao. Hẹn giờ và chạy bù chỉ chạy khi
 * {@code dispatch.nightly.enabled=true} — tắt trong test và khi chạy app để kiểm tra chỉ đọc trên DB thật; nút
 * bấm là thao tác chủ ý của Admin nên chạy cả khi tắt. Không bao giờ chạy hai lần chồng nhau. Cờ {@code running}
 * chỉ chặn job chồng chính nó; bước lịch và nút "Tạo lịch" chặn nhau bằng khoá riêng của RegularTimetableService.
 *
 * Job này KHÔNG reset giờ lái và không sửa hồ sơ bảo trì ngoài việc mô phỏng ngày bảo trì lịch đã xếp
 * (roadmap §4, sửa theo QĐ-24).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NightlyDispatchService {

    private final SimulatedCustomers simulatedCustomers;
    private final SimulatedOperations simulatedOperations;
    private final RegularTimetableService regularTimetableService;
    private final ForecastLoopService forecastLoopService;

    @Value("${dispatch.nightly.enabled:false}")
    private boolean enabled;

    @Value("${dispatch.nightly.simulate-operations:false}")
    private boolean simulateOperations;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile NightlyRunDto lastRun;

    @Scheduled(cron = "${dispatch.nightly.cron:0 0 1 * * *}")
    public void nightly() {
        if (enabled) {
            run("hẹn giờ");
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void catchUpOnStartup() {
        if (enabled) {
            run("chạy bù khi khởi động");
        }
    }

    /** Lần chạy gần nhất (null nếu app chưa chạy lần nào kể từ khi khởi động). */
    public NightlyRunDto lastRun() {
        return lastRun;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isSimulatingOperations() {
        return simulateOperations;
    }

    /**
     * Chạy mọi bước một lần. Đang có lần chạy khác thì không chạy chồng, trả null.
     *
     * @param trigger ai kích hoạt, để ghi vào kết quả
     */
    public NightlyRunDto run(String trigger) {
        if (!running.compareAndSet(false, true)) {
            log.warn("🌙 [Job đêm] Đang có một lần chạy khác — bỏ qua lần '{}'", trigger);
            return null;
        }
        try {
            LocalDateTime now = LocalDateTime.now();
            long started = System.currentTimeMillis();
            NightlyRunDto result = new NightlyRunDto();
            result.setTrigger(trigger);
            result.setStartedAt(now.truncatedTo(ChronoUnit.SECONDS));
            log.info("🌙 [Job đêm] Bắt đầu ({})", trigger);

            if (simulateOperations) {
                result.setSimulated(true);
                boolean customersDone = step(result, "Khách ảo đặt vé", () -> {
                    SimulatedCustomers.Result customers = simulatedCustomers.bookDueCustomers(now);
                    result.setCustomersBooked(customers.booked());
                    result.setCustomersRefused(customers.refused());
                    result.setCustomerSlots(customers.slots());
                    result.setCustomerSlotsWaiting(customers.waitingSlots());
                    if (customers.skipped() != null) {
                        result.getErrors().add("Khách ảo đặt vé: bỏ qua — " + customers.skipped());
                    }
                });
                if (customersDone) {
                    step(result, "Vận hành mô phỏng", () -> {
                        SimulatedOperations.Result ops = simulatedOperations.closeFinishedTrips(now);
                        result.setClosedTrips(ops.closedTrips());
                        result.setClosedSlots(ops.closedSlots());
                        result.setClosedTickets(ops.tickets());
                        result.setCancelledPending(ops.cancelledPending());
                        result.setServiced(ops.serviced());
                        result.setWaitingSlots(ops.waitingSlots());
                        result.setBlockedSlots(ops.blockedSlots());
                        if (ops.skipped() != null) {
                            result.getErrors().add("Vận hành mô phỏng: bỏ qua — " + ops.skipped());
                        }
                    });
                } else {
                    result.getErrors().add("Vận hành mô phỏng: bỏ qua — bước khách ảo lỗi; các khung đã chạy xong chờ"
                            + " lần chạy sau, để không bị đóng khi khách ảo chưa đặt xong");
                }
            }
            step(result, "Lịch thường lệ", () -> {
                RegularTimetableRunDto timetable = regularTimetableService.generateWaiting(LocalDate.now(),
                        RegularTimetableService.DEFAULT_DAYS + 1);
                result.setTimetableCreated(timetable.getCreated());
                result.setTimetablePending(timetable.getPending());
                result.setMaintenancePlanned(timetable.getMaintenancePlanned().size());
            });
            step(result, "Vòng dự báo", () -> {
                ForecastLoopService.Result loops = forecastLoopService.reconcile(LocalDateTime.now());
                result.setLoopsCreated(loops.created());
                result.setLoopsKept(loops.kept());
                result.setLoopsWithdrawnByForecast(loops.withdrawnByForecast());
                result.setLoopsWithdrawnByDeadline(loops.withdrawnByDeadline());
                result.setLoopsSkipped(loops.skipped());
                result.setLoopsRefusedSkipped(loops.refusedSkipped());
            });

            result.setElapsedMillis(System.currentTimeMillis() - started);
            lastRun = result;
            log.info("🌙 [Job đêm] Xong ({} ms): khách ảo +{} vé ({} bị từ chối), đóng {} chuyến, lịch +{} chuyến (+{} chờ"
                    + " phân công), vòng dự báo +{} / giữ {} / rút {}, lỗi {}", result.getElapsedMillis(),
                    result.getCustomersBooked(), result.getCustomersRefused(), result.getClosedTrips(),
                    result.getTimetableCreated(),
                    result.getTimetablePending(), result.getLoopsCreated().size(), result.getLoopsKept(),
                    result.getLoopsWithdrawnByForecast().size() + result.getLoopsWithdrawnByDeadline().size(),
                    result.getErrors().size());
            return result;
        } finally {
            running.set(false);
        }
    }

    /**
     * Một bước trong transaction riêng của nó: lỗi thì ghi lại và đi tiếp, không làm hỏng các bước khác.
     *
     * @return true khi bước chạy hết không lỗi
     */
    private static boolean step(NightlyRunDto result, String name, Runnable body) {
        try {
            body.run();
            return true;
        } catch (RuntimeException e) {
            log.error("🌙 [Job đêm] Bước '{}' lỗi: {}", name, e.getMessage(), e);
            result.getErrors().add(name + ": " + e.getMessage());
            return false;
        }
    }
}
