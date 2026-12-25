package giang.com.BusManagement.service;

import giang.com.BusManagement.config.SimulatedCustomers;
import giang.com.BusManagement.config.SimulatedOperations;
import giang.com.BusManagement.dto.NightlyRunDto;
import giang.com.BusManagement.dto.RegularTimetableRunDto;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 9 P9-4 — thứ tự của job đêm khi bước khách ảo lỗi. Bước đóng khung không còn tự thêm vé, nên đóng một khung
 * mà khách ảo chưa đặt xong sẽ để nó thiếu khách mãi mãi (chuyến COMPLETED không nhận khách nữa): khi bước khách ảo
 * lỗi, bước đóng khung chờ lần chạy sau; lịch thường lệ và vòng dự báo vẫn chạy như mọi bước khác.
 *
 * <p>JUnit thuần: mỗi bước là một lớp con viết tay, chỉ ghi lại việc mình được gọi — không cần DB.
 */
class NightlyDispatchServiceTest {

    private final List<String> calls = new ArrayList<>();
    private List<LocalDate> unplanned = List.of();
    private ForecastLoopService.Result reconciled = new ForecastLoopService.Result(List.of(), 0, List.of(), List.of(),
            null, 0);

    @Test
    void whenTheCustomersStepFails_closingWaitsForTheNextRun_whileTheOtherStepsStillRun() {
        NightlyDispatchService job = job(true);

        NightlyRunDto result = job.run("test");

        assertEquals(List.of("khách ảo", "lịch", "vòng"), calls, "không đóng khung");
        assertEquals(2, result.getErrors().size(), result.getErrors().toString());
        assertTrue(result.getErrors().get(0).startsWith("Khách ảo đặt vé: khoá chờ quá lâu"));
        assertTrue(result.getErrors().get(1).startsWith("Vận hành mô phỏng: bỏ qua — bước khách ảo lỗi"));
        assertTrue(result.isSimulated(), "hai bước mô phỏng đang bật, dù lần này bước đóng khung chờ");
        assertEquals(0, result.getClosedTrips());
    }

    @Test
    void whenTheCustomersStepSucceeds_closingRunsRightAfterIt() {
        NightlyDispatchService job = job(false);

        NightlyRunDto result = job.run("test");

        assertEquals(List.of("khách ảo", "đóng khung", "lịch", "vòng"), calls);
        assertTrue(result.getErrors().isEmpty(), result.getErrors().toString());
        assertEquals(3, result.getCustomersBooked());
        assertEquals(2, result.getClosedTrips());
        assertEquals(7, result.getClosedTickets());
    }

    /**
     * LD-11: thiếu từ hai ngày trở lên thì xếp từng ngày, mỗi ngày mở vòng tăng cường của nó TRƯỚC khi lịch ngày kế
     * khoá xe; sau cùng hai bước thường vẫn chạy một lần trên cả tầm. Số liệu của job là tổng mọi lần.
     */
    @Test
    void severalUnplannedDays_areFilledDayByDay_eachWithItsOwnLoops() {
        LocalDate today = LocalDate.now();
        reconciled = new ForecastLoopService.Result(List.of("#9 bước cuối"), 3, List.of("#1 vòng cũ", "#5 xếp bù"),
                List.of(), null, 0);
        unplanned = List.of(today.plusDays(4), today.plusDays(5));

        NightlyRunDto result = job(false).run("test");

        assertEquals(List.of("khách ảo", "đóng khung", "lịch +4 (1 ngày)", "vòng tới +4", "lịch +5 (1 ngày)", "vòng tới +5",
                "lịch", "vòng"), calls);
        assertEquals(3 * 18, result.getTimetableCreated());
        assertEquals(List.of("#4 xếp bù", "#9 bước cuối"), result.getLoopsCreated(), "#5 bị thay ngay trong đêm: không kể");
        assertEquals(List.of("#1 vòng cũ"), result.getLoopsWithdrawnByForecast());
        assertEquals(2, result.getLoopsKept(), "3 vòng được giữ, trong đó #4 vừa mở đêm nay");
        assertTrue(result.getErrors().isEmpty(), result.getErrors().toString());
    }

    /** Đêm bình thường chỉ thiếu ngày cuối tầm: không xếp bù, hai bước chạy đúng như trước. */
    @Test
    void oneUnplannedDay_isLeftToTheNormalSteps() {
        unplanned = List.of(LocalDate.now().plusDays(RegularTimetableService.DEFAULT_DAYS));

        job(false).run("test");

        assertEquals(List.of("khách ảo", "đóng khung", "lịch", "vòng"), calls);
    }

    // =====================================================================

    private NightlyDispatchService job(boolean customersFail) {
        SimulatedCustomers customers = new SimulatedCustomers(null, null, null, null) {
            @Override
            public Result bookDueCustomers(LocalDateTime now) {
                calls.add("khách ảo");
                if (customersFail) {
                    throw new IllegalStateException("khoá chờ quá lâu");
                }
                return new Result(1, 3, 0, 0, null);
            }
        };
        SimulatedOperations operations = new SimulatedOperations(null, null, null, null, null) {
            @Override
            public Result closeFinishedTrips(LocalDateTime now) {
                calls.add("đóng khung");
                return new Result(2, 1, 7, 0, List.of(), 0, List.of(), null);
            }
        };
        RegularTimetableService timetable = new RegularTimetableService(null, null, null, null, null, null, null) {
            @Override
            public RegularTimetableRunDto generateWaiting(LocalDate from, int days) { // job chờ nút "Tạo lịch" (#42)
                calls.add(days > 1 ? "lịch" : "lịch +" + ChronoUnit.DAYS.between(LocalDate.now(), from) + " (1 ngày)");
                RegularTimetableRunDto run = new RegularTimetableRunDto();
                run.setCreated(18);
                run.setMaintenancePlanned(List.of());
                return run;
            }

            @Override
            public List<LocalDate> unplannedDays(LocalDate from, int days) {
                return unplanned;
            }
        };
        ForecastLoopService loops = new ForecastLoopService(null, null, null, null) {
            @Override
            public Result reconcile(LocalDateTime now) {
                calls.add("vòng");
                return reconciled;
            }

            @Override
            public List<String> addLoops(LocalDateTime now, LocalDate lastDay) {
                long ahead = ChronoUnit.DAYS.between(LocalDate.now(), lastDay);
                calls.add("vòng tới +" + ahead);
                return List.of("#" + ahead + " xếp bù");
            }
        };
        NightlyDispatchService job = new NightlyDispatchService(customers, operations, timetable, loops);
        ReflectionTestUtils.setField(job, "simulateOperations", true);
        return job;
    }
}
