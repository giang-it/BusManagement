package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Booking;
import giang.com.BusManagement.domain.BookingOutcome;
import giang.com.BusManagement.domain.BookingSource;
import giang.com.BusManagement.domain.BusType;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.dto.SlotOutcomeViewDto;
import giang.com.BusManagement.dto.SlotOutcomeViewDto.RowDto;
import giang.com.BusManagement.repository.BookingRepository;
import giang.com.BusManagement.repository.BusTypeRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.TripRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 9 P9-5 (ĐV-5) — bảng "Khung đã chạy" đi qua DB test: chỉ chuyến COMPLETED trong cửa sổ 7 / 30 ngày (tính cả
 * hôm nay), chuyến đang bán, đã hủy hay đã xoá mềm không vào; số bị từ chối lấy từ dòng đặt vé của đúng khung; ghế xe
 * chuẩn lấy từ loại xe phù hợp của tuyến. @Transactional nên mọi bản ghi được rollback.
 */
@SpringBootTest
@Transactional
class SlotOutcomeServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 12);

    @Autowired private SlotOutcomeService slotOutcomeService;
    @Autowired private TripRepository tripRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private BusTypeRepository busTypeRepository;
    @Autowired private BookingRepository bookingRepository;

    private Route route;

    @BeforeEach
    void setUp() {
        BusType type = new BusType();
        type.setTypeName("Xe 40 chỗ test P9-5 " + System.nanoTime());
        type.setCapacity(40);
        type = busTypeRepository.save(type);
        route = new Route();
        route.setDistanceKm(300.0);
        route.setEstimatedDuration(360);
        route.setSuitableBusType(type);
        route = routeRepository.save(route);
    }

    @Test
    void theWindow_takesCompletedTripsOnly_withTheRefusalsOfTheirOwnSlot() {
        Trip today = trip(TripStatus.COMPLETED, TODAY.atTime(18, 0), 40, 40);
        trip(TripStatus.COMPLETED, TODAY.atTime(18, 30), 3, 22); // chuyến tăng cường cùng khung
        trip(TripStatus.COMPLETED, TODAY.minusDays(6).atTime(6, 0), 22, 22); // ngày đầu của cửa sổ 7 ngày
        trip(TripStatus.COMPLETED, TODAY.minusDays(7).atTime(6, 0), 30, 40); // ngoài 7 ngày, trong 30 ngày
        trip(TripStatus.COMPLETED, TODAY.minusDays(30).atTime(6, 0), 30, 40); // ngoài cả 30 ngày
        trip(TripStatus.ACTIVE, TODAY.minusDays(1).atTime(12, 0), 10, 40); // chưa chạy xong
        trip(TripStatus.CANCELLED, TODAY.minusDays(1).atTime(18, 0), 5, 40);
        tripRepository.delete(trip(TripStatus.COMPLETED, TODAY.minusDays(2).atTime(12, 0), 9, 40)); // xoá mềm
        booking(today, TODAY.atTime(18, 0), 40, BookingOutcome.BOOKED);
        booking(null, TODAY.atTime(18, 0), 2, BookingOutcome.REFUSED);
        booking(null, TODAY.atTime(18, 0), 4, BookingOutcome.REFUSED);
        booking(null, TODAY.minusDays(1).atTime(12, 0), 7, BookingOutcome.REFUSED); // khung chưa chạy xong

        SlotOutcomeViewDto week = slotOutcomeService.build(7, TODAY);
        List<RowDto> rows = mine(week);

        assertEquals(7, week.getDays());
        assertEquals(TODAY.minusDays(6), week.getFrom());
        assertEquals(TODAY, week.getTo());
        assertEquals(2, rows.size(), rows.toString());
        RowDto evening = rows.get(0);
        assertEquals(TODAY.atTime(18, 0), evening.getSlotStart());
        assertEquals(2, evening.getTrips());
        assertEquals(62, evening.getSeats());
        assertEquals(43, evening.getTickets());
        assertEquals(6, evening.getRefused(), "2 + 4 của đúng khung này");
        assertEquals(19, evening.getEmptySeats());
        assertEquals(40, evening.getStandardSeats());
        RowDto first = rows.get(1);
        assertEquals(TODAY.minusDays(6).atTime(6, 0), first.getSlotStart());
        assertNull(first.getRefused(), "không có dòng đặt vé");
        assertTrue(first.isBelowStandard(), "22 ghế < xe chuẩn 40 chỗ");

        List<RowDto> month = mine(slotOutcomeService.build(30, TODAY));
        assertEquals(3, month.size(), "30 ngày tính cả hôm nay: từ " + TODAY.minusDays(29));
        assertEquals(TODAY.minusDays(7).atTime(6, 0), month.get(2).getSlotStart());

        assertEquals(7, slotOutcomeService.build(5, TODAY).getDays(), "số ngày khác 7 và 30 quy về 7");
    }

    // =====================================================================

    private List<RowDto> mine(SlotOutcomeViewDto view) {
        return view.getRows().stream().filter(r -> r.getRouteId() == route.getId()).toList();
    }

    private Trip trip(TripStatus status, LocalDateTime departure, int sold, int seats) {
        Trip t = new Trip();
        t.setRoute(route);
        t.setDepartureTime(departure);
        t.setArrivalTimeExpected(departure.plusHours(6));
        t.setTotalSeats(seats);
        t.setTicketsSold(sold);
        t.setPrice(new BigDecimal("300000"));
        t.setStatus(status);
        t.setExtraTrip(departure.getMinute() != 0);
        return tripRepository.save(t);
    }

    private void booking(Trip trip, LocalDateTime slotStart, int quantity, BookingOutcome outcome) {
        Booking b = new Booking();
        b.setRoute(route);
        b.setSlotStart(slotStart);
        b.setTrip(trip);
        b.setQuantity(quantity);
        b.setOutcome(outcome);
        b.setSource(BookingSource.SIMULATED);
        b.setBookedAt(slotStart.minusDays(1));
        bookingRepository.save(b);
    }
}
