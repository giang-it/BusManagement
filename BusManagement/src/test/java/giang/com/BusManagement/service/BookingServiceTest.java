package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Booking;
import giang.com.BusManagement.domain.BookingOutcome;
import giang.com.BusManagement.domain.BookingSource;
import giang.com.BusManagement.domain.BusType;
import giang.com.BusManagement.domain.Route;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.dto.CounterSlotDto;
import giang.com.BusManagement.repository.BookingRepository;
import giang.com.BusManagement.repository.BusTypeRepository;
import giang.com.BusManagement.repository.RouteRepository;
import giang.com.BusManagement.repository.TripRepository;
import jakarta.persistence.EntityManager;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 9 P9-1 — luật của BookingService (docs/development/booking_decisions.md): xếp chuyến chính trước rồi
 * chuyến thêm theo giờ đi (ĐV-1), nhóm không bị tách, bị từ chối khi không chuyến nào đủ chỗ cho cả nhóm, ba lỗi
 * của quầy không ghi gì (ĐV-13, ĐV-10, ĐV-14), khách ảo mỗi người 1 vé (ĐV-9), được đặt bù vào chuyến đã khởi
 * hành (ĐV-10) và chờ khi khung chưa có chuyến bán (ĐV-13). Khoá giữa hai lượt đặt cùng lúc nằm ở
 * BookingServiceLockTest (cần giao dịch thật, không chạy được trong @Transactional của test).
 *
 * <p>Khung mẫu: 18 giờ, ba ngày sau hôm nay; "now" truyền tường minh.
 */
@SpringBootTest
@Transactional
class BookingServiceTest {

    @Autowired private BookingService bookingService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private TripRepository tripRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private BusTypeRepository busTypeRepository;
    @Autowired private EntityManager em;

    private BusType type;
    private Route route;
    private LocalDateTime slot;
    private LocalDateTime dayBefore;

    @BeforeEach
    void setUp() {
        type = busType();
        route = route();
        slot = LocalDate.now().plusDays(3).atTime(18, 0);
        dayBefore = slot.minusDays(1);
    }

    /**
     * Thứ tự xếp không theo id: các chuyến được tạo theo thứ tự ngược lại (chuyến thêm 18:30 trước, chuyến chính
     * sau cùng), mà máy vẫn thử chuyến chính → chuyến thêm 18:00 (vòng dự báo) → chuyến thêm 18:30 (job 10 giây).
     * Chuyến 19:00 cùng tuyến và chuyến 18:00 tuyến khác không thuộc khung.
     */
    @Test
    void counter_fillsTheMainTripFirst_thenTheExtrasByDepartureTime() {
        Trip tenSecondExtra = trip(route, slot.plusMinutes(30), 40, 0, true, TripStatus.ACTIVE);
        Trip loopExtra = trip(route, slot, 22, 20, true, TripStatus.ACTIVE);
        Trip main = trip(route, slot, 40, 39, false, TripStatus.ACTIVE);
        Trip nextSlot = trip(route, slot.plusHours(1), 40, 0, false, TripStatus.ACTIVE);
        Trip otherRoute = trip(route(), slot, 40, 0, false, TripStatus.ACTIVE);

        Booking one = bookingService.bookAtCounter(route.getId(), slot, 1, null, null, dayBefore);
        Booking two = bookingService.bookAtCounter(route.getId(), slot, 2, null, null, dayBefore);
        Booking three = bookingService.bookAtCounter(route.getId(), slot, 3, null, null, dayBefore);

        assertEquals(main.getId(), one.getTrip().getId(), "1 vé: chuyến chính còn 1 chỗ");
        assertEquals(loopExtra.getId(), two.getTrip().getId(), "2 vé: chuyến chính đã đầy, chuyến thêm 18:00 trước");
        assertEquals(tenSecondExtra.getId(), three.getTrip().getId(), "3 vé: chuyến thêm 18:00 đã đầy, tới 18:30");
        for (Booking b : List.of(one, two, three)) {
            assertEquals(BookingOutcome.BOOKED, b.getOutcome());
            assertEquals(BookingSource.COUNTER, b.getSource());
            assertEquals(slot, b.getSlotStart());
            assertEquals(route.getId(), b.getRoute().getId());
            assertEquals(dayBefore, b.getBookedAt());
        }

        assertEquals(40, sold(main));
        assertEquals(22, sold(loopExtra));
        assertEquals(3, sold(tenSecondExtra));
        assertEquals(0, sold(nextSlot));
        assertEquals(0, sold(otherRoute));
        assertEquals(3, bookingsOf(route).size());
    }

    /**
     * Ghế lẻ cộng lại đủ nhưng không chuyến nào một mình đủ: nhóm 3 người bị từ chối, không chuyến nào bị cộng
     * vé (giới hạn 6 của booking_decisions.md). Nhóm 2 người sau đó vẫn vào được chuyến còn 2 chỗ.
     */
    @Test
    void counter_neverSplitsAGroup_andRefusesItWhenNoSingleTripHasRoomForAllOfIt() {
        Trip main = trip(route, slot, 40, 39, false, TripStatus.ACTIVE);
        Trip extra = trip(route, slot.plusMinutes(30), 40, 38, true, TripStatus.ACTIVE);

        Booking refused = bookingService.bookAtCounter(route.getId(), slot, 3, null, null, dayBefore);
        Booking booked = bookingService.bookAtCounter(route.getId(), slot, 2, null, null, dayBefore);

        assertEquals(BookingOutcome.REFUSED, refused.getOutcome());
        assertNull(refused.getTrip());
        assertEquals(3, refused.getQuantity());
        assertEquals(route.getId(), refused.getRoute().getId(), "dòng bị từ chối vẫn mang tuyến và khung");
        assertEquals(slot, refused.getSlotStart());
        assertEquals(BookingOutcome.BOOKED, booked.getOutcome());
        assertEquals(extra.getId(), booked.getTrip().getId());
        assertEquals(39, sold(main));
        assertEquals(40, sold(extra));
    }

    /** Người thật không đặt được chuyến đã tới giờ chạy, kể cả khi chuyến đó còn trống và vẫn "đang bán" (ĐV-10). */
    @Test
    void counter_skipsATripThatHasAlreadyLeft() {
        Trip main = trip(route, slot, 40, 10, false, TripStatus.ACTIVE);
        Trip extra = trip(route, slot.plusMinutes(30), 40, 0, true, TripStatus.ACTIVE);

        Booking booking = bookingService.bookAtCounter(route.getId(), slot, 2, null, null, slot.plusMinutes(10));

        assertEquals(extra.getId(), booking.getTrip().getId());
        assertEquals(10, sold(main));
        assertEquals(2, sold(extra));
    }

    /**
     * Ba trường hợp quầy báo lỗi và KHÔNG ghi gì (không phải nhu cầu bị từ chối): khung chỉ có chuyến chờ duyệt
     * (ĐV-13), chuyến đang bán đã tới giờ (ĐV-10), nhóm lớn hơn chuyến lớn nhất — gõ 41 cho xe 40 chỗ (ĐV-14).
     * Cùng với số vé < 1 và khung không đúng giờ tròn.
     */
    @Test
    void counter_recordsNothing_whenTheSlotIsNotOnSale_hasLeft_orTheGroupCannotFitAnyBus() {
        Trip pending = trip(route, slot, 40, 0, false, TripStatus.PENDING_APPROVAL);
        LocalDateTime gone = slot.plusHours(2);
        Trip left = trip(route, gone, 40, 5, false, TripStatus.ACTIVE);
        LocalDateTime open = slot.plusHours(4);
        Trip onSale = trip(route, open, 40, 0, false, TripStatus.ACTIVE);
        Long r = route.getId();

        assertThrows(IllegalStateException.class, () -> bookingService.bookAtCounter(r, slot, 1, null, null, dayBefore),
                "chỉ có chuyến chờ duyệt: chưa mở bán");
        assertThrows(IllegalStateException.class,
                () -> bookingService.bookAtCounter(r, gone, 1, null, null, gone.plusMinutes(1)), "đã tới giờ chạy");
        assertThrows(IllegalArgumentException.class,
                () -> bookingService.bookAtCounter(r, open, 41, null, null, dayBefore), "41 vé cho xe 40 chỗ");
        assertThrows(IllegalArgumentException.class,
                () -> bookingService.bookAtCounter(r, open, 0, null, null, dayBefore));
        assertThrows(IllegalArgumentException.class,
                () -> bookingService.bookAtCounter(r, open.plusMinutes(30), 1, null, null, dayBefore));

        assertTrue(bookingsOf(route).isEmpty());
        assertEquals(0, sold(pending));
        assertEquals(5, sold(left));
        assertEquals(0, sold(onSale));
    }

    /** Tên và SĐT không bắt buộc: ô trống thành null, khoảng trắng hai đầu bị bỏ, dài quá thì báo lỗi (ĐV-14). */
    @Test
    void counter_customerFieldsAreOptional_trimmed_andLengthChecked() {
        trip(route, slot, 40, 0, false, TripStatus.ACTIVE);

        Booking booking = bookingService.bookAtCounter(route.getId(), slot, 1, "   ", " 0901234567 ", dayBefore);

        assertNull(booking.getCustomerName());
        assertEquals("0901234567", booking.getCustomerPhone());
        String tooLong = "x".repeat(BookingService.MAX_NAME_LENGTH + 1);
        assertThrows(IllegalArgumentException.class,
                () -> bookingService.bookAtCounter(route.getId(), slot, 1, tooLong, null, dayBefore));
    }

    /**
     * Khách ảo: mỗi khách 1 vé, mỗi khách một dòng (ĐV-9); xếp cùng luật với quầy (chính trước, rồi chuyến thêm);
     * hết chỗ thì từng khách còn lại bị từ chối.
     */
    @Test
    void simulated_eachCustomerTakesOneTicket_inPlacementOrder_andTheRestAreRefused() {
        Trip extra = trip(route, slot.plusMinutes(30), 22, 20, true, TripStatus.ACTIVE);
        Trip main = trip(route, slot, 40, 39, false, TripStatus.ACTIVE);

        BookingService.SimulatedOutcome outcome = bookingService.bookSimulated(route.getId(), slot, 5, dayBefore);

        assertEquals(new BookingService.SimulatedOutcome(true, 3, 2), outcome);
        assertEquals(40, sold(main));
        assertEquals(22, sold(extra));
        List<Booking> rows = bookingsOf(route);
        assertEquals(5, rows.size());
        assertTrue(rows.stream().allMatch(b -> b.getQuantity() == 1 && b.getSource() == BookingSource.SIMULATED
                && dayBefore.equals(b.getBookedAt()) && b.getCustomerName() == null));
        assertEquals(1, rows.stream().filter(b -> b.getTrip() != null && b.getTrip().getId().equals(main.getId())).count());
        assertEquals(2, rows.stream().filter(b -> b.getTrip() != null && b.getTrip().getId().equals(extra.getId())).count());
        assertEquals(2, rows.stream().filter(b -> b.getOutcome() == BookingOutcome.REFUSED && b.getTrip() == null).count());
    }

    /** Chạy bù sau giờ xe chạy: khách ảo vẫn đặt vào chuyến đã khởi hành mà chưa được đóng (ĐV-10). */
    @Test
    void simulated_catchUp_alsoBooksIntoATripThatHasAlreadyLeft() {
        Trip departed = trip(route, slot, 40, 30, false, TripStatus.DEPARTED);

        BookingService.SimulatedOutcome outcome = bookingService.bookSimulated(route.getId(), slot, 3,
                slot.plusDays(1));

        assertEquals(new BookingService.SimulatedOutcome(true, 3, 0), outcome);
        assertEquals(33, sold(departed));
    }

    /**
     * Khung chưa có chuyến đang bán hay đã khởi hành (chỉ có chuyến chờ duyệt, chuyến đã huỷ, chuyến đã chạy xong):
     * không ai đặt, không ai bị từ chối, không ghi gì — khách chờ đêm sau (ĐV-13).
     */
    @Test
    void simulated_waits_whenTheSlotHasNoTripOnSale() {
        trip(route, slot, 40, 0, false, TripStatus.PENDING_APPROVAL);
        trip(route, slot.plusMinutes(30), 40, 0, true, TripStatus.CANCELLED);
        trip(route, slot.plusMinutes(40), 40, 12, true, TripStatus.COMPLETED);

        BookingService.SimulatedOutcome outcome = bookingService.bookSimulated(route.getId(), slot, 4, dayBefore);

        assertEquals(new BookingService.SimulatedOutcome(false, 0, 0), outcome);
        assertTrue(bookingsOf(route).isEmpty());
    }

    /**
     * Màn quầy (P9-2): các khung của ngày theo giờ; mỗi khung liệt kê chuyến chưa hủy theo đúng thứ tự máy xếp, kèm
     * lý do khi chưa bán được — cùng các trường hợp bookAtCounter từ chối. Lúc 09:00: khung 06:00 đã tới giờ, khung
     * 12:00 chỉ có chuyến chờ duyệt, khung 18:00 đang bán (chuyến hủy không hiện).
     */
    @Test
    void counterSlots_listEachSlotsTripsInPlacementOrder_withWhyItCannotBeSold() {
        LocalDate day = slot.toLocalDate();
        trip(route, day.atTime(6, 0), 40, 12, false, TripStatus.ACTIVE);
        trip(route, day.atTime(12, 0), 40, 0, false, TripStatus.PENDING_APPROVAL);
        // chuyến thêm cùng giờ 18:00 (kiểu vòng dự báo) và tạo TRƯỚC chuyến chính: chỉ phép sắp theo thứ tự xếp mới
        // đưa chuyến chính lên đầu (câu đọc trả theo giờ đi rồi id)
        Trip extra = trip(route, slot, 22, 2, true, TripStatus.ACTIVE);
        Trip main = trip(route, slot, 40, 30, false, TripStatus.ACTIVE);
        trip(route, slot.plusMinutes(40), 40, 0, true, TripStatus.CANCELLED);
        trip(route(), slot, 40, 0, false, TripStatus.ACTIVE); // tuyến khác
        LocalDateTime nineAm = day.atTime(9, 0);

        List<CounterSlotDto> slots = bookingService.counterSlots(route.getId(), day, nineAm);

        assertEquals(List.of(day.atTime(6, 0), day.atTime(12, 0), slot),
                slots.stream().map(CounterSlotDto::getSlotStart).toList());
        CounterSlotDto morning = slots.get(0);
        CounterSlotDto noon = slots.get(1);
        CounterSlotDto evening = slots.get(2);
        assertFalse(morning.isOnSale());
        assertTrue(morning.getNote().contains("giờ khởi hành"), morning.getNote());
        assertFalse(noon.isOnSale());
        assertTrue(noon.getNote().contains("chờ duyệt"), noon.getNote());
        assertTrue(evening.isOnSale());
        assertNull(evening.getNote());
        assertEquals(List.of(main.getId(), extra.getId()), evening.getTrips().stream().map(Trip::getId).toList(),
                "chính trước, chuyến hủy không hiện");
        assertEquals(32, evening.getSoldActive());
        assertEquals(62, evening.getSeatsActive());
        assertEquals(20, evening.getLargestRoom(), "chuyến thêm còn 20, chuyến chính còn 10");
        assertEquals(40, evening.getMaxGroup());
        assertTrue(bookingService.counterSlots(null, day, nineAm).isEmpty());
    }

    // ── fixture ─────────────────────────────────────────────────────────────

    private BusType busType() {
        BusType t = new BusType();
        t.setTypeName("Booking-40 " + System.nanoTime());
        t.setCapacity(40);
        return busTypeRepository.save(t);
    }

    private Route route() {
        Route r = new Route();
        r.setDistanceKm(300.0);
        r.setEstimatedDuration(360);
        r.setSuitableBusType(type);
        return routeRepository.save(r);
    }

    private Trip trip(Route on, LocalDateTime at, int seats, int sold, boolean extra, TripStatus status) {
        Trip t = new Trip();
        t.setRoute(on);
        t.setDepartureTime(at);
        t.setArrivalTimeExpected(at.plusHours(6));
        t.setTotalSeats(seats);
        t.setTicketsSold(sold);
        t.setPrice(new BigDecimal("250000"));
        t.setStatus(status);
        t.setExtraTrip(extra);
        return tripRepository.save(t);
    }

    /** Số vé đọc thẳng từ DB, không qua bản trong phiên. */
    private int sold(Trip trip) {
        em.flush();
        return ((Number) em.createNativeQuery("SELECT tickets_sold FROM trips WHERE id = :id")
                .setParameter("id", trip.getId()).getSingleResult()).intValue();
    }

    private List<Booking> bookingsOf(Route on) {
        em.flush();
        return bookingRepository.findAll().stream().filter(b -> b.getRoute().getId().equals(on.getId())).toList();
    }
}
