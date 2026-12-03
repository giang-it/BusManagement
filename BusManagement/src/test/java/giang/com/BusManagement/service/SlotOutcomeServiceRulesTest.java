package giang.com.BusManagement.service;

import giang.com.BusManagement.dto.SlotOutcomeViewDto.RowDto;
import giang.com.BusManagement.dto.SlotOutcomeViewDto.TotalsDto;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 9 P9-5 (ĐV-5) — luật của bảng "Khung đã chạy" trên các khung dựng sẵn, không cần DB. Hai khung đầu là ví dụ
 * của ĐV-5 (booking_decisions.md): dự báo trượt, 1 xe → 40 / 40 / 10 / 0; dự báo trúng, 2 xe → 80 / 50 / 0 / 30.
 */
class SlotOutcomeServiceRulesTest {

    private static final Map<Long, SlotOutcomeService.RouteInfo> ROUTES = Map.of(
            1L, new SlotOutcomeService.RouteInfo("Miền Đông → Đà Lạt", 40),
            2L, new SlotOutcomeService.RouteInfo("Đà Lạt → Miền Đông", 40));

    @Test
    void slots_gatherTheirCompletedTrips_andTheirRefusals() {
        List<RowDto> rows = SlotOutcomeService.rows(TRIPS, REFUSED, BOOKED, ROUTES);

        assertEquals(4, rows.size(), "dòng từ chối của khung chưa có chuyến chạy xong không tạo khung");

        RowDto hit = rows.get(0);
        assertEquals(at("2026-12-11T18:00"), hit.getSlotStart(), "khung mới nhất trước");
        assertEquals(2, hit.getTrips(), "chuyến tăng cường 18:30 nằm trong khung 18:00");
        assertEquals(80, hit.getSeats());
        assertEquals(50, hit.getTickets());
        assertEquals(0, hit.getRefused(), "có dòng đặt vé, không ai bị từ chối: 0, không phải —");
        assertEquals(30, hit.getEmptySeats());
        assertFalse(hit.isBelowStandard());

        RowDto small = rows.get(1);
        assertEquals("Đà Lạt → Miền Đông", small.getRouteLabel());
        assertEquals(22, small.getSeats());
        assertEquals(40, small.getStandardSeats());
        assertEquals(8, small.getRefused());
        assertTrue(small.isBelowStandard(), "mục 4A: 22 ghế < một xe chuẩn 40 chỗ");

        RowDto miss = rows.get(2);
        assertEquals(at("2026-12-10T18:00"), miss.getSlotStart());
        assertEquals(1, miss.getTrips());
        assertEquals(40, miss.getSeats());
        assertEquals(40, miss.getTickets());
        assertEquals(10, miss.getRefused(), "4 + 6: các dòng của cùng khung cộng dồn");
        assertEquals(0, miss.getEmptySeats());
        assertFalse(miss.isBelowStandard(), "40 ghế = đúng một xe chuẩn");

        RowDto history = rows.get(3);
        assertNull(history.getRefused(), "không có dòng đặt vé nào: không biết, không phải 0");
        assertEquals(10, history.getEmptySeats());
    }

    @Test
    void totals_countRefusalsAndServedShare_onlyOnSlotsWithBookings() {
        TotalsDto t = SlotOutcomeService.totals(SlotOutcomeService.rows(TRIPS, REFUSED, BOOKED, ROUTES));

        assertEquals(4, t.getSlots());
        assertEquals(5, t.getTrips());
        assertEquals(182, t.getSeats());
        assertEquals(142, t.getTickets());
        assertEquals(40, t.getEmptySeats());
        assertEquals(100.0 * 142 / 182, t.getLoadFactor(), 1e-9);
        assertEquals(3, t.getSlotsWithBookings(), "khung lịch sử không vào");
        assertEquals(112, t.getTicketsWithBookings(), "40 + 50 + 22");
        assertEquals(18, t.getRefused());
        assertEquals(2, t.getSlotsWithRefusals());
        assertEquals(100.0 * 112 / 130, t.getServedShare(), 1e-9, "112 ÷ (112 + 18), không tính 30 vé của khung lịch sử");
        assertEquals(1, t.getSlotsBelowStandard());
        assertEquals(8, t.getRefusedBelowStandard());
    }

    @Test
    void noBookingsAtAll_givesNoServedShare_andAnUnknownRouteKeepsItsId() {
        List<RowDto> rows = SlotOutcomeService.rows(
                List.<Object[]>of(new Object[] { 9L, at("2026-11-01T06:00"), 30, 40 }), List.of(), List.of(), Map.of());

        assertEquals("Tuyến #9", rows.get(0).getRouteLabel());
        assertNull(rows.get(0).getStandardSeats());
        assertFalse(rows.get(0).isBelowStandard(), "không có xe chuẩn thì không so");
        TotalsDto t = SlotOutcomeService.totals(rows);
        assertNull(t.getServedShare());
        assertEquals(0, t.getSlotsWithBookings());
        assertNull(SlotOutcomeService.totals(List.of()).getLoadFactor(), "không có khung nào");
    }

    // =====================================================================

    /** (routeId, departureTime, ticketsSold, totalSeats) như TripRepository.findDemandHistoryByStatusBetween. */
    private static final List<Object[]> TRIPS = List.of(
            new Object[] { 1L, at("2026-12-10T18:00"), 40, 40 }, // dự báo trượt: 1 xe, đầy
            new Object[] { 1L, at("2026-12-11T18:00"), 40, 40 }, // dự báo trúng: chuyến chính…
            new Object[] { 1L, at("2026-12-11T18:30"), 10, 40 }, // …và chuyến tăng cường cùng khung
            new Object[] { 2L, at("2026-12-11T12:00"), 22, 22 }, // xe 22 chỗ trên tuyến xe chuẩn 40 chỗ
            new Object[] { 1L, at("2026-11-01T06:00"), 30, 40 }); // lịch sử mô phỏng, không có dòng đặt vé

    /** (routeId, slotStart, tổng) như BookingRepository.sumQuantityBySlotWithOutcome. */
    private static final List<Object[]> REFUSED = List.of(
            new Object[] { 1L, at("2026-12-10T18:00"), 4L },
            new Object[] { 1L, at("2026-12-10T18:00"), 6L },
            new Object[] { 2L, at("2026-12-11T12:00"), 8L },
            new Object[] { 1L, at("2026-12-12T18:00"), 5L }); // khung chưa chạy xong

    private static final List<Object[]> BOOKED = List.of(
            new Object[] { 1L, at("2026-12-10T18:00"), 40L },
            new Object[] { 1L, at("2026-12-11T18:00"), 50L },
            new Object[] { 2L, at("2026-12-11T12:00"), 22L });

    private static LocalDateTime at(String value) {
        return LocalDateTime.parse(value);
    }
}
