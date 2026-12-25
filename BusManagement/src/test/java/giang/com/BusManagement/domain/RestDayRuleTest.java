package giang.com.BusManagement.domain;

import giang.com.BusManagement.domain.RestDayRule.Shift;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** LD-13 — cách đếm ngày nghỉ trong tháng. Hàm thuần, không cần DB. */
class RestDayRuleTest {

    private static final YearMonth JANUARY = YearMonth.of(2027, 1);
    private static final YearMonth FEBRUARY = YearMonth.of(2027, 2);

    private static Shift shift(LocalDateTime departure, LocalDateTime arrival) {
        return Shift.of(null, null, departure, arrival);
    }

    /** Mỗi ngày một chuyến 06:00–08:00, từ ngày 1 tới ngày {@code lastDay} của tháng 1. */
    private static List<Shift> januaryUpTo(int lastDay) {
        List<Shift> shifts = new ArrayList<>();
        for (int day = 1; day <= lastDay; day++) {
            shifts.add(shift(JANUARY.atDay(day).atTime(6, 0), JANUARY.atDay(day).atTime(8, 0)));
        }
        return shifts;
    }

    /** Chuyến qua đêm chạm hai ngày; tới nơi đúng 00:00 thì hôm sau vẫn trọn ngày nghỉ. */
    @Test
    void aNightTripTouchesTheNextDay_butArrivingAtMidnightDoesNot() {
        LocalDate day = JANUARY.atDay(10);
        assertEquals(Set.of(day), RestDayRule.workedDays(List.of(shift(day.atTime(18, 0), day.plusDays(1).atStartOfDay()))));
        assertEquals(Set.of(day, day.plusDays(1)),
                RestDayRule.workedDays(List.of(shift(day.atTime(18, 0), day.plusDays(1).atTime(0, 30)))));
    }

    /** Hai chuyến một ngày là một ngày làm; chuyến không có giờ đến tính 5 giờ, như luật giờ lái. */
    @Test
    void twoTripsOnOneDayAreOneWorkedDay_andAMissingArrivalMeansFiveHours() {
        LocalDate day = JANUARY.atDay(10);
        assertEquals(1, RestDayRule.workedDays(List.of(shift(day.atTime(6, 0), day.atTime(8, 0)),
                shift(day.atTime(12, 0), null))).size());
        assertEquals(2, RestDayRule.workedDays(List.of(shift(day.atTime(20, 0), null))).size(), "20:00 + 5 giờ = 01:00");
    }

    /** Giữ xe ở bến xa từ ngày 10 tới ngày 13: kíp ở lại cùng xe, nên cả bốn ngày là ngày làm. Hai chuyến rời thì không. */
    @Test
    void theWaitingDaysOfOneLoopAreWorked_butTheGapBetweenTwoSeparateTripsIsNot() {
        LocalDateTime out = JANUARY.atDay(10).atTime(6, 0);
        LocalDateTime back = JANUARY.atDay(13).atTime(6, 0);
        assertEquals(4, RestDayRule.workedDays(List.of(Shift.of(1L, 7L, out, out.plusHours(6)),
                Shift.of(2L, 7L, back, back.plusHours(6)))).size());
        assertEquals(2, RestDayRule.workedDays(List.of(Shift.of(1L, null, out, out.plusHours(6)),
                Shift.of(2L, null, back, back.plusHours(6)))).size());
    }

    /** Tháng 31 ngày: ngày làm thứ 29 còn được, ngày thứ 30 thì không (chỉ còn 1 ngày nghỉ). */
    @Test
    void theTwentyNinthWorkedDayIsAllowed_theThirtiethIsNot() {
        Shift on29 = shift(JANUARY.atDay(29).atTime(6, 0), JANUARY.atDay(29).atTime(8, 0));
        Shift on30 = shift(JANUARY.atDay(30).atTime(6, 0), JANUARY.atDay(30).atTime(8, 0));
        assertNull(RestDayRule.monthLeftShort(januaryUpTo(28), on29));
        assertEquals(JANUARY, RestDayRule.monthLeftShort(januaryUpTo(29), on30));
        assertEquals(2, RestDayRule.restDays(RestDayRule.workedDays(januaryUpTo(29)), JANUARY));
    }

    /** Tháng đã thiếu sẵn: thêm chuyến vào một ngày đã có việc không lấy đi ngày nghỉ nào, nên không từ chối. */
    @Test
    void aSecondTripOnAWorkedDay_isAllowed_evenWhenTheMonthIsAlreadyShort() {
        assertNull(RestDayRule.monthLeftShort(januaryUpTo(31),
                shift(JANUARY.atDay(15).atTime(12, 0), JANUARY.atDay(15).atTime(14, 0))));
    }

    /** Ca vắt qua hai tháng: chỉ tháng thiếu ngày nghỉ bị nêu; tháng 2 có 28 ngày nên chỉ được làm 26. */
    @Test
    void aShiftAcrossTwoMonths_isCheckedInBoth() {
        Shift overNewMonth = shift(JANUARY.atDay(31).atTime(20, 0), FEBRUARY.atDay(1).atTime(2, 0));
        assertNull(RestDayRule.monthLeftShort(januaryUpTo(28), overNewMonth), "tháng 1: 29 ngày làm; tháng 2: 1");
        List<Shift> february = new ArrayList<>();
        for (int day = 2; day <= 27; day++) {
            february.add(shift(FEBRUARY.atDay(day).atTime(6, 0), FEBRUARY.atDay(day).atTime(8, 0)));
        }
        assertEquals(FEBRUARY, RestDayRule.monthLeftShort(february, overNewMonth));
    }
}
