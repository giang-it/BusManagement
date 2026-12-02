package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.HolidayFlow;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.dto.ForecastAccuracyDto.ScoreDto;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.SortedMap;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Các luật của ForecastService mới (GĐ5, QĐ-16) mà không cần DB: gom khung (G5-2), cờ tăng cường
 * và số chuyến cần (G5-6, sửa ở QĐ-18), mốc SN4 sạch và cách chấm điểm (G5-7), khóa nhớ (G5-4); và số khách của
 * một chuyến thêm (GĐ6, QĐ-17, G6-1). JUnit thuần — cùng lý do WhatIfCoverageTest chốt thẳng số học
 * của What-if.
 */
class ForecastServiceRulesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 22);

    @Test
    void tripsOfTheSameRouteHourAndDay_formOneSlot() {
        List<Object[]> rows = List.of(
                row(1, "2026-10-20T06:00", 22, 22), // chuyến gốc, bán hết
                row(1, "2026-10-20T06:30", 15, 40), // chuyến tăng cường: cùng khung
                row(1, "2026-10-20T07:00", 5, 22), // 07h là chuỗi khác
                row(2, "2026-10-20T06:00", 10, 40), // tuyến khác
                row(1, "2026-10-21T06:00", 18, 22),
                row(1, "2026-10-23T06:00", 9, 22), // sau hôm nay: chưa phải lịch sử
                row(1, "2022-12-31T06:00", 9, 22), // trước lịch ngày lễ: bỏ, nếu không mô hình ném lỗi
                row(1, "2026-10-19T06:00", 9, 0), // không có ghế
                new Object[] { 1L, null, 9, 22 }); // thiếu giờ khởi hành

        SortedMap<ForecastService.SlotKey, SortedMap<LocalDate, int[]>> slots =
                ForecastService.aggregateSlots(rows, List.of(), TODAY);

        assertEquals(Set.of(key(1, 6), key(1, 7), key(2, 6)), slots.keySet());
        SortedMap<LocalDate, int[]> slot = slots.get(key(1, 6));
        assertEquals(2, slot.size(), "chỉ 20/10 và 21/10");
        assertArrayEquals(new int[] { 37, 62 }, slot.get(LocalDate.of(2026, 10, 20)), "22 + 15 vé, 22 + 40 ghế");
        assertArrayEquals(new int[] { 18, 22 }, slot.get(LocalDate.of(2026, 10, 21)));
        assertEquals(List.of(key(1, 6), key(1, 7), key(2, 6)), List.copyOf(slots.keySet()), "sắp theo tuyến rồi giờ");
    }

    /**
     * D1 (Phase 9 P9-4, ĐV-4): khung có người bị từ chối → {vé + bị từ chối, vé + bị từ chối}, tức "nhu cầu ít nhất
     * bằng đó", kể cả khi mức đó thấp hơn số ghế; các dòng của cùng khung cộng dồn. Khung không ai bị từ chối giữ
     * nguyên {vé, ghế}. Dòng từ chối không tạo khung: khung chưa chạy xong, giờ hay tuyến không có chuyến thì bỏ.
     */
    @Test
    void refusedPeople_censorTheirSlotAtTicketsPlusRefused() {
        List<Object[]> rows = List.of(
                row(1, "2026-10-19T06:00", 40, 40), // bán hết, không ai bị từ chối
                row(1, "2026-10-20T06:00", 40, 40), // bán hết, 6 người bị từ chối
                row(1, "2026-10-21T06:00", 37, 40), // hai chuyến cùng còn 3 chỗ: đoàn 5 người bị từ chối
                row(1, "2026-10-21T06:30", 37, 40));
        List<Object[]> refused = List.of(
                refusedRow(1, "2026-10-20T06:00", 4),
                refusedRow(1, "2026-10-20T06:00", 2),
                refusedRow(1, "2026-10-21T06:00", 5),
                refusedRow(1, "2026-10-23T06:00", 9), // sau hôm nay: khung chưa chạy
                refusedRow(1, "2026-10-20T18:00", 9), // giờ không có chuyến
                refusedRow(2, "2026-10-20T06:00", 9), // tuyến không có chuyến
                new Object[] { 1L, null, 9 });

        SortedMap<ForecastService.SlotKey, SortedMap<LocalDate, int[]>> slots =
                ForecastService.aggregateSlots(rows, refused, TODAY);

        assertEquals(Set.of(key(1, 6)), slots.keySet(), "dòng từ chối không tạo khung");
        SortedMap<LocalDate, int[]> slot = slots.get(key(1, 6));
        assertEquals(3, slot.size());
        assertArrayEquals(new int[] { 40, 40 }, slot.get(LocalDate.of(2026, 10, 19)), "không ai bị từ chối: {vé, ghế}");
        assertArrayEquals(new int[] { 46, 46 }, slot.get(LocalDate.of(2026, 10, 20)), "40 vé + 6 bị từ chối");
        assertArrayEquals(new int[] { 79, 79 }, slot.get(LocalDate.of(2026, 10, 21)), "74 vé + 5: chặn ở 79 < 80 ghế");
        assertArrayEquals(new int[] { 40, 40 }, ForecastService.aggregateSlots(rows, List.of(), TODAY)
                .get(key(1, 6)).get(LocalDate.of(2026, 10, 20)), "không có dòng từ chối: như trước P9-4");
    }

    /** Một định nghĩa "chuyến nóng": cần ≥ 2 chuyến đúng khi nhu cầu vượt 90% xe chuẩn, ở mọi mức nhu cầu. */
    @Test
    void reinforcementFlag_andTripsNeeded_areOneDefinition() {
        for (int seats : new int[] { 22, 40, 50 }) {
            for (int c = 0; c <= 30_000; c++) {
                double demand = c / 100.0;
                boolean hot = ForecastService.isHot(demand, seats);
                int trips = ForecastService.tripsNeeded(demand, seats);
                assertEquals(hot, demand / seats > 0.90);
                assertEquals(hot, trips >= 2, demand + " khách / " + seats + " chỗ");
                if (hot) {
                    // QĐ-18: mỗi xe chở tới đủ ghế của nó — không còn chia cho 0,9 × ghế.
                    assertEquals(Math.max(2, (int) Math.ceil(demand / seats)), trips);
                }
            }
        }
        // Sát ngưỡng: với xe 21 chỗ, 0,9 × 21 = 18,900000000000002 nên 18,900000000000002 / 21 > 0,9 (khung
        // nóng), trong khi ⌈18,900000000000002 / 21⌉ = 1. Tính số chuyến QUA cờ, cộng max(2, …), nên "cần
        // tăng cường" và "cần ≥ 2 chuyến" không bao giờ lệch nhau.
        for (int seats : new int[] { 13, 21, 26, 37, 42, 47, 52 }) {
            double demand = 0.9 * seats;
            assertTrue(ForecastService.isHot(demand, seats), seats + " chỗ: phép chia làm tròn lên trên 0,9");
            assertEquals(2, ForecastService.tripsNeeded(demand, seats), seats + " chỗ");
        }
        // Ví dụ của vòng thảo luận GĐ5 (kết quả không đổi dưới QĐ-18).
        assertEquals(2, ForecastService.tripsNeeded(57.6, 40), "tuyến 4, 18:00, 25/10/2026");
        assertEquals(3, ForecastService.tripsNeeded(53.8, 22), "tuyến 1, 06:00, 13/02/2026");
        assertEquals(1, ForecastService.tripsNeeded(36.0, 40), "đúng 90% là chưa vượt ngưỡng");
        assertFalse(ForecastService.isHot(30, 0), "chưa rõ xe chuẩn thì không gắn cờ");
        // Ví dụ của vòng thảo luận QĐ-18 (2026-11-11 → 16), xe 22 chỗ.
        assertEquals(2, ForecastService.tripsNeeded(40, 22), "40 khách: xe chính 22 + một chuyến thêm (công thức cũ ra 3)");
        assertEquals(2, ForecastService.tripsNeeded(44, 22), "44 khách vừa đủ hai xe");
        assertEquals(3, ForecastService.tripsNeeded(44.01, 22), "quá hai xe mới cần xe thứ ba");
        assertEquals(2, ForecastService.tripsNeeded(21, 22), "21 khách: nóng (95%) nên vẫn cần ít nhất 2");
        assertEquals(3, ForecastService.tripsNeeded(45, 22), "45 khách: ra 3 ở cả công thức cũ lẫn mới");
    }

    /**
     * GĐ6 (QĐ-17, G6-1): chuyến thêm chỉ chở khách TRÀN rơi vào ghế của nó. Số mong đợi lấy từ scipy
     * (reference_overflow.csv, size 82,2 như lần khớp 21/10/2026) — đúng các ví dụ của vòng thảo luận.
     */
    @Test
    void extraTrip_carriesOnlyTheOverflowThatFallsIntoItsSeats() {
        double size = 82.2;
        // 20,1 khách / xe 22 chỗ: phép trừ nhu cầu − ghế ra 0, cầu nối cũ coi như 20 khách; khách tràn kỳ vọng ≈ 1,2.
        assertEquals(1.2141750040029584 - 4.183368146134918e-05,
                ForecastService.extraTripPassengers(20.1, 22, 22, size), 1e-9);
        // 57,6 khách / xe 40 chỗ: tràn nhiều thì gần bằng phép trừ (17,6).
        assertEquals(17.692793587956434 - 0.07155945868728579,
                ForecastService.extraTripPassengers(57.6, 40, 40, size), 1e-9);
        // Tết, tuyến 1 06:00 ngày 11/02/2026, 43,2 khách / 22 chỗ, cần 3 chuyến: chuyến thêm thứ hai chở ít hơn hẳn.
        assertEquals(21.202763865978955 - 2.860406233287883,
                ForecastService.extraTripPassengers(43.2, 22, 22, size), 1e-9);
        assertEquals(2.860406233287883 - 0.015883058036572077,
                ForecastService.extraTripPassengers(43.2, 44, 22, size), 1e-9);
    }

    /** Tổng khách của các chuyến thêm + khách vẫn tràn = khách tràn của xe chuẩn; không chuyến nào chở quá ghế của nó. */
    @Test
    void extraTrips_neverCarryMoreThanTheOverflow_andEachCarriesLessThanTheOneBefore() {
        double size = 82.2;
        for (double demand : new double[] { 5, 20.1, 28.8, 43.2, 53.8, 90 }) {
            int seats = 22;
            double carried = 0;
            double previous = Double.POSITIVE_INFINITY;
            int seatsSoFar = seats;
            for (int extraSeats : new int[] { 22, 40, 22, 50 }) {
                double k = ForecastService.extraTripPassengers(demand, seatsSoFar, extraSeats, size);
                assertTrue(k >= 0 && k <= extraSeats, demand + ": " + k);
                carried += k;
                seatsSoFar += extraSeats;
                double perSeat = k / extraSeats;
                assertTrue(perSeat <= previous + 1e-12, "mỗi ghế thêm chở ít khách hơn ghế trước: " + demand);
                previous = perSeat;
            }
            assertEquals(SlotDemandModel.expectedOverflow(demand, seats, size),
                    carried + SlotDemandModel.expectedOverflow(demand, seatsSoFar, size), 1e-9, "bảo toàn: " + demand);
        }
        assertEquals(0.0, ForecastService.extraTripPassengers(0, 22, 22, size), 0.0, "không ai muốn đi");
    }

    /** Đúng cách bước 0 đo: 4 NGÀY cùng thứ gần nhất, bỏ ngày lễ; ngày không quan sát vẫn chiếm chỗ. */
    @Test
    void seasonalNaive_averagesTheLastFourSameWeekdays_skippingHolidays() {
        double[][] sales = new double[50][1];
        for (int d = 0; d < sales.length; d++) {
            sales[d][0] = d; // số vé = chỉ số ngày, dễ kiểm
        }
        boolean[] holiday = new boolean[50];
        holiday[30] = true;
        sales[23][0] = Double.NaN;

        // Ngày gốc 41, ngày cần dự báo 44: cùng thứ là 37, 30 (lễ, bỏ), 23 (không quan sát), 16, 9.
        assertEquals((37 + 16 + 9) / 3.0, ForecastService.seasonalNaive(sales, holiday, 0, 41, 44), 1e-12);
        // Ngày cần dự báo cùng thứ với ngày gốc: bắt đầu từ chính ngày gốc.
        assertEquals((41 + 34 + 27 + 20) / 4.0, ForecastService.seasonalNaive(sales, holiday, 0, 41, 48), 1e-12);

        for (double[] day : sales) {
            day[0] = Double.NaN;
        }
        assertTrue(Double.isNaN(ForecastService.seasonalNaive(sales, holiday, 0, 41, 44)), "không có gì để lấy trung bình");
    }

    /**
     * Chấm min(dự báo; số ghế) với số vé: 13/02/2026, tuyến 1 06:00 — mô hình 53,8 khách, SN4 17,8;
     * xe 22 chỗ bán hết 22 vé. So thẳng nhu cầu với số vé sẽ ghi mô hình sai 31,8 khách.
     */
    @Test
    void score_capsForecastsAtTheSeatsThatRan() {
        ScoreDto s = ForecastService.score(List.of(new ForecastService.Scored(0, 53.8, 17.8, 22, 22)), new int[] { 22 });

        assertEquals(1, s.getTestedSlotDays());
        assertEquals(0.0, s.getModelWape(), 1e-12);
        assertEquals(100 * 4.2 / 22, s.getBaselineWape(), 1e-9);
        assertTrue(s.isModelBeatsBaseline());
        assertEquals(1, s.getSoldOutSlotDays());
        assertEquals(100.0, s.getModelSoldOutCaught());
        assertEquals(0.0, s.getBaselineSoldOutCaught());
        assertEquals(1, s.getHotSlotDays(), "22 vé > 90% của 22 chỗ");
        assertEquals(100.0, s.getModelFlagRecall());
        assertEquals(0.0, s.getBaselineFlagRecall());
        assertEquals(100.0, s.getModelFlagPrecision());
        assertNull(s.getBaselineFlagPrecision(), "SN4 không bật cờ nào: không có gì để chia");
    }

    @Test
    void score_ofNothing_isUndefined_notZero() {
        ScoreDto s = ForecastService.score(List.of(), new int[0]);
        assertEquals(0, s.getTestedSlotDays());
        assertNull(s.getModelWape());
        assertNull(s.getModelSoldOutCaught());
        assertFalse(s.isModelBeatsBaseline());
    }

    @Test
    void holidayLabels_nameTheDayRelativeToTheHoliday() {
        assertEquals("Tết D−4", ForecastService.holidayLabel(LocalDate.of(2026, 2, 13)));
        assertEquals("Tết D", ForecastService.holidayLabel(LocalDate.of(2026, 2, 17)));
        assertEquals("2/9 D+1", ForecastService.holidayLabel(LocalDate.of(2026, 9, 3)));
        assertEquals("Giỗ Tổ D · 30/4 D−4", ForecastService.holidayLabel(LocalDate.of(2026, 4, 26)),
                "hai cửa sổ chồng nhau");
        assertNull(ForecastService.holidayLabel(LocalDate.of(2026, 10, 22)));
        assertNull(ForecastService.holidayLabel(LocalDate.of(2033, 1, 1)), "ngoài lịch: không ném lỗi");
    }

    @Test
    void groups_followTheRouteFlow_numberedAsInThePythonReference() {
        assertEquals(ForecastService.GROUP_NO_FLOW, ForecastService.groupOf(null));
        Route route = new Route();
        assertEquals(2, ForecastService.groupOf(route));
        route.setHolidayFlow(HolidayFlow.LEAVING_HUB);
        assertEquals(0, ForecastService.groupOf(route));
        route.setHolidayFlow(HolidayFlow.TOWARD_HUB);
        assertEquals(1, ForecastService.groupOf(route));
    }

    /** Khóa nhớ (G5-4): giống hệt thì dùng lại, khác dù một vé hay một nhóm chiều thì không. */
    @Test
    void modelInput_isTheSameOnlyWhenEverySlotIsTheSame() {
        List<Object[]> rows = new ArrayList<>();
        for (int d = 1; d <= 30; d++) {
            rows.add(row(1, TODAY.minusDays(d) + "T06:00", 20, 40));
        }
        ForecastService.ModelInput a = input(rows, new int[] { 0 });
        ForecastService.ModelInput b = input(rows, new int[] { 0 });
        assertTrue(a.sameAs(b));
        assertFalse(a.sameAs(input(rows, new int[] { 2 })), "đổi chiều tuyến");

        List<Object[]> oneTicketMore = new ArrayList<>(rows);
        oneTicketMore.set(5, row(1, TODAY.minusDays(6) + "T06:00", 21, 40));
        assertFalse(a.sameAs(input(oneTicketMore, new int[] { 0 })), "thêm một vé");
        assertFalse(a.sameAs(null));
    }

    // =====================================================================

    private static ForecastService.ModelInput input(List<Object[]> rows, int[] groups) {
        SortedMap<ForecastService.SlotKey, SortedMap<LocalDate, int[]>> slots =
                ForecastService.aggregateSlots(rows, List.of(), TODAY);
        return ForecastService.ModelInput.of(List.copyOf(slots.keySet()), slots, groups);
    }

    private static Object[] row(long route, String departure, int sold, int seats) {
        return new Object[] { route, LocalDateTime.parse(departure), sold, seats };
    }

    /** Một dòng như BookingRepository.sumQuantityBySlotWithOutcome(REFUSED) trả về. */
    private static Object[] refusedRow(long route, String slotStart, long refused) {
        return new Object[] { route, LocalDateTime.parse(slotStart), refused };
    }

    private static ForecastService.SlotKey key(long route, int hour) {
        return new ForecastService.SlotKey(route, hour);
    }
}
