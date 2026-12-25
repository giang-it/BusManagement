package giang.com.BusManagement.config;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 9 P9-3 — đường đặt vé của khách ảo (ĐV-12 trong docs/development/booking_decisions.md): 15/25/60 trên ba
 * nhóm ngày N-6…N-4, N-3…N-2, N-1…N, chia bằng phép tính. Không cần Spring hay DB.
 */
class SimulatedCustomersShareTest {

    private static final LocalDate N = LocalDate.of(2026, 12, 10);

    /** Ví dụ trong sổ quyết định: 50 khách → 8 / 12 / 30 → 3, 3, 2, 6, 6, 15, 15. */
    @Test
    void fiftyCustomers_matchTheWorkedExample() {
        assertArrayEquals(new int[] { 3, 3, 2, 6, 6, 15, 15 }, SimulatedCustomers.dailyShares(50));
        int[] cumulative = { 0, 3, 6, 8, 14, 20, 35, 50, 50 };
        for (int daysBefore = 7; daysBefore >= -1; daysBefore--) {
            assertEquals(cumulative[7 - daysBefore], SimulatedCustomers.dueBy(50, N, N.minusDays(daysBefore)),
                    "cộng dồn tới N-" + daysBefore);
        }
    }

    /** Số lẻ: phần dư lớn hơn được trước; ví dụ 7 khách → 1,05 / 1,75 / 4,2 → 1 / 2 / 4. */
    @Test
    void leftoverCustomers_goToTheLargestRemainder_thenToTheEarlierDay() {
        assertArrayEquals(new int[] { 1, 0, 0, 1, 1, 2, 2 }, SimulatedCustomers.dailyShares(7));
        assertArrayEquals(new int[] { 0, 0, 0, 0, 0, 1, 0 }, SimulatedCustomers.dailyShares(1), "1 khách: nhóm muộn");
        assertArrayEquals(new int[7], SimulatedCustomers.dailyShares(0));
    }

    /** Với mọi D từ 0 tới 300: tổng đúng bằng D, không ngày nào âm, mỗi nhóm lệch tỉ lệ dưới 1 khách. */
    @Test
    void everyDemand_isSplitWithoutLosingOrInventingCustomers() {
        for (int d = 0; d <= 300; d++) {
            int[] shares = SimulatedCustomers.dailyShares(d);
            assertEquals(d, Arrays.stream(shares).sum(), "D=" + d);
            assertTrue(Arrays.stream(shares).allMatch(s -> s >= 0), "D=" + d);
            int early = shares[0] + shares[1] + shares[2];
            int mid = shares[3] + shares[4];
            int late = shares[5] + shares[6];
            assertTrue(Math.abs(early - d * 0.15) < 1 && Math.abs(mid - d * 0.25) < 1 && Math.abs(late - d * 0.60) < 1,
                    "D=" + d + ": " + Arrays.toString(shares));
            assertEquals(d, SimulatedCustomers.dueBy(d, N, N), "đủ D vào ngày xe chạy");
            assertEquals(0, SimulatedCustomers.dueBy(d, N, N.minusDays(7)), "chưa ai đặt trước N-6");
        }
    }

    /**
     * LD-6: khung Tết (mùng 1 là 06/02/2027; khung 04/02 nằm trong cửa sổ). 100 khách: 60 người đặt đều từ N-30 tới
     * N-7, 40 người theo đường 15/25/60 của tuần cuối (2, 2, 2, 5, 5, 12, 12).
     */
    @Test
    void tetCustomers_bookFromThirtyDaysBefore() {
        LocalDate day = LocalDate.of(2027, 2, 4);
        assertTrue(SimulatedCustomers.isTet(day));
        assertEquals(0, SimulatedCustomers.dueBy(100, day, day.minusDays(31)));
        assertEquals(3, SimulatedCustomers.dueBy(100, day, day.minusDays(30)), "60 = 24 × 2 + 12: 12 ngày đầu 3 khách");
        assertEquals(36, SimulatedCustomers.dueBy(100, day, day.minusDays(19)));
        assertEquals(50, SimulatedCustomers.dueBy(100, day, day.minusDays(12)));
        assertEquals(60, SimulatedCustomers.dueBy(100, day, day.minusDays(7)));
        int[] lastWeek = { 62, 64, 66, 71, 76, 88, 100 };
        for (int daysBefore = 6; daysBefore >= 0; daysBefore--) {
            assertEquals(lastWeek[6 - daysBefore], SimulatedCustomers.dueBy(100, day, day.minusDays(daysBefore)),
                    "cộng dồn tới N-" + daysBefore);
        }
    }

    /** Mọi D: tổng vẫn đúng bằng D, và số tới hạn không bao giờ giảm từ ngày này sang ngày sau. */
    @Test
    void everyTetDemand_isSplitWithoutLosingCustomers() {
        LocalDate day = LocalDate.of(2027, 2, 4);
        for (int d = 0; d <= 300; d++) {
            int previous = 0;
            for (int daysBefore = 31; daysBefore >= 0; daysBefore--) {
                int due = SimulatedCustomers.dueBy(d, day, day.minusDays(daysBefore));
                assertTrue(due >= previous, "D=" + d + ", N-" + daysBefore);
                previous = due;
            }
            assertEquals(d, previous, "D=" + d);
        }
    }

    /** Chỉ cửa sổ Tết Nguyên đán đặt sớm: Tết Dương lịch, 30/4 và ngày thường vẫn từ N-6 (ĐV-11, ĐV-12). */
    @Test
    void otherHolidays_andOrdinaryDays_keepTheSevenDayCurve() {
        for (LocalDate day : new LocalDate[] { LocalDate.of(2027, 1, 1), LocalDate.of(2027, 4, 30),
                LocalDate.of(2026, 12, 10) }) {
            assertTrue(!SimulatedCustomers.isTet(day), day.toString());
            assertEquals(0, SimulatedCustomers.dueBy(100, day, day.minusDays(7)), day.toString());
            assertEquals(5, SimulatedCustomers.dueBy(100, day, day.minusDays(6)), day.toString());
        }
    }
}
