package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Booking;
import giang.com.BusManagement.domain.BookingOutcome;
import giang.com.BusManagement.domain.BookingSource;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.dto.CounterSlotDto;
import giang.com.BusManagement.repository.BookingRepository;
import giang.com.BusManagement.repository.TripRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Phase 9 (P9-1) — đặt vé vào một KHUNG (tuyến + ngày + giờ tròn). Đây là lối duy nhất cộng vé cho một chuyến
 * đang bán: Trip.ticketsSold là bộ đếm, tăng cùng giao dịch với dòng đặt vé (ĐV-3). Khách ảo (job đêm) và người
 * thật (form quầy) đi qua cùng luật xếp chuyến, cùng khoá, cùng cách ghi từ chối (ĐV-2).
 *
 * <p><b>Luật xếp (ĐV-1).</b> Khách chỉ chọn khung. Máy thử các chuyến của khung theo {@link #PLACEMENT_ORDER} —
 * chuyến chính trước, rồi chuyến thêm theo giờ đi, rồi id — và xếp cả nhóm vào chuyến ĐẦU TIÊN còn đủ chỗ cho cả
 * nhóm. Nhóm không bao giờ bị tách; không chuyến nào đủ chỗ thì ghi một dòng BỊ TỪ CHỐI.
 *
 * <p><b>Khoá (ĐV-3, đề cương IV.2).</b> Mỗi lượt đặt khoá mọi chuyến ứng viên của khung rồi mới đọc số vé và
 * quyết định, nên mỗi khung chỉ phục vụ một người một lúc:
 * <ul>
 * <li>lấy chuyến của khung bằng câu đọc thường ({@code TripRepository.findPlanTrips}, cùng câu bước đóng khung
 * dùng), rồi khoá TỪNG chuyến theo id tăng dần bằng {@code refresh(…, PESSIMISTIC_WRITE)} — khoá đúng dòng theo
 * khoá chính chứ không theo điều kiện, vì InnoDB khoá mọi dòng nó quét (F-2); thứ tự id cố định để hai lượt
 * không chờ nhau mãi;</li>
 * <li>{@code refresh} kèm khoá là một lần đọc có khoá, nên lấy số vé mới nhất đã commit, ghi đè cả bản cũ đang
 * nằm trong phiên (app bật open-in-view) và cả ảnh chụp REPEATABLE READ của giao dịch (F-3);</li>
 * <li>sau khi khoá, kiểm lại chuyến còn thuộc khung và còn ở trạng thái ứng viên — một lượt sửa hay huỷ vừa
 * commit có thể đã đổi nó. Chuyến vừa được duyệt sau câu đọc đầu tiên thì lượt này không thấy; lượt sau thấy.</li>
 * </ul>
 *
 * <p><b>Ứng viên.</b> Người thật: chuyến đang bán (ACTIVE) chưa tới giờ chạy. Khách ảo: chuyến đang bán hoặc đã
 * khởi hành (ACTIVE, DEPARTED — hai trạng thái bước đóng khung xử lý), không xét giờ, vì khi chạy bù họ vẫn coi
 * như đã đặt lúc 01:00 trước giờ xe chạy (ĐV-10).
 *
 * <p>Docs: docs/development/booking_decisions.md (ĐV-1…ĐV-15, F-1…F-3), booking_progress.md (P9-1).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookingService {

    /**
     * Thứ tự máy thử các chuyến của một khung (ĐV-1): chuyến chính trước, rồi chuyến thêm theo giờ đi (vòng dự
     * báo chạy đúng giờ khung, job 10 giây chạy sau 30 phút), rồi id. Trước P9-4 bước đóng khung rót vé mô phỏng
     * theo đúng thứ tự này; nay nó không rót nữa, nên đây là nơi duy nhất xếp khách vào chuyến đang bán.
     */
    static final Comparator<Trip> PLACEMENT_ORDER = Comparator.comparing(Trip::isExtraTrip)
            .thenComparing(Trip::getDepartureTime)
            .thenComparing(Trip::getId);

    /** Độ dài tối đa của tên và SĐT khách ở quầy — khớp cột của bảng bookings. */
    static final int MAX_NAME_LENGTH = 100;
    static final int MAX_PHONE_LENGTH = 20;

    private static final List<TripStatus> COUNTER_STATUSES = List.of(TripStatus.ACTIVE);
    private static final List<TripStatus> SIMULATED_STATUSES = List.of(TripStatus.ACTIVE, TripStatus.DEPARTED);
    /** Màn quầy hiện mọi chuyến chưa hủy của khung, để nhân viên thấy cả chuyến chờ duyệt (chưa bán được). */
    private static final List<TripStatus> COUNTER_VIEW_STATUSES = List.of(TripStatus.PENDING_APPROVAL,
            TripStatus.ACTIVE, TripStatus.DEPARTED, TripStatus.COMPLETED);
    private static final DateTimeFormatter SLOT_FORMAT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    private final TripRepository tripRepository;
    private final BookingRepository bookingRepository;
    private final EntityManager entityManager;

    /**
     * Kết quả một lượt khách ảo của một khung.
     *
     * @param onSale  false = khung chưa có chuyến đang bán hay đã khởi hành: không ai đặt, không ghi gì, khách chờ
     *                đêm sau (ĐV-13)
     * @param booked  số khách có chỗ (mỗi khách 1 vé)
     * @param refused số khách bị từ chối
     */
    public record SimulatedOutcome(boolean onSale, int booked, int refused) {
    }

    /**
     * Bán vé tại quầy cho một nhóm người thật (ĐV-6, ĐV-14). Có chỗ: cả nhóm vào một chuyến. Không chuyến nào đủ
     * chỗ cho cả nhóm: ghi một dòng bị từ chối. Ba trường hợp KHÔNG ghi gì mà báo lỗi, vì đó không phải nhu cầu
     * bị từ chối:
     * <ul>
     * <li>khung không có chuyến đang bán — chưa mở bán, chuyến còn chờ duyệt (ĐV-13), hay khung đã chạy:
     * IllegalStateException;</li>
     * <li>mọi chuyến đang bán của khung đã tới giờ chạy (ĐV-10): IllegalStateException;</li>
     * <li>nhóm lớn hơn số ghế của chuyến lớn nhất trong khung — gần như chắc là gõ nhầm, và nếu ghi thành "từ
     * chối" thì dự báo sẽ học một nhu cầu ảo (ĐV-14): IllegalArgumentException.</li>
     * </ul>
     *
     * @param routeId       tuyến của khung
     * @param slotStart     đầu khung, giờ tròn
     * @param quantity      số vé của nhóm, từ 1
     * @param customerName  tên khách, không bắt buộc
     * @param customerPhone SĐT khách, không bắt buộc
     * @param now           giờ bấm Bán — chuyến đã tới giờ này thì không bán
     * @return dòng đặt vé vừa ghi (BOOKED kèm chuyến, hay REFUSED)
     */
    @Transactional
    public Booking bookAtCounter(Long routeId, LocalDateTime slotStart, int quantity, String customerName,
            String customerPhone, LocalDateTime now) {
        requireSlot(routeId, slotStart);
        if (quantity < 1) {
            throw new IllegalArgumentException("Số vé phải từ 1 trở lên.");
        }
        String name = optionalText(customerName, MAX_NAME_LENGTH, "Tên khách");
        String phone = optionalText(customerPhone, MAX_PHONE_LENGTH, "Số điện thoại");

        List<Trip> active = lockSlot(routeId, slotStart, COUNTER_STATUSES);
        if (active.isEmpty()) {
            throw new IllegalStateException("Khung " + describe(routeId, slotStart) + " không có chuyến nào đang bán"
                    + " (chưa mở bán, chuyến còn chờ duyệt, hoặc khung đã chạy). Chưa ghi gì.");
        }
        List<Trip> onSale = active.stream().filter(trip -> trip.getDepartureTime().isAfter(now)).toList();
        if (onSale.isEmpty()) {
            throw new IllegalStateException("Khung " + describe(routeId, slotStart) + " đã tới giờ khởi hành: không"
                    + " bán thêm được. Chưa ghi gì.");
        }
        int largest = onSale.stream().mapToInt(Trip::getTotalSeats).max().orElse(0);
        if (quantity > largest) {
            throw new IllegalArgumentException("Nhóm " + quantity + " vé lớn hơn số ghế của chuyến lớn nhất trong"
                    + " khung (" + largest + " ghế): một nhóm luôn đi chung một chuyến. Kiểm lại số vé. Chưa ghi gì.");
        }

        Trip trip = firstWithRoom(onSale, quantity);
        Booking booking = place(onSale.get(0), slotStart, trip, quantity, BookingSource.COUNTER, now);
        booking.setCustomerName(name);
        booking.setCustomerPhone(phone);
        bookingRepository.save(booking);
        if (trip != null) {
            log.info("🎫 Quầy: {} vé khung {} → chuyến #{} ({}/{})", quantity, describe(routeId, slotStart),
                    trip.getId(), trip.getTicketsSold(), trip.getTotalSeats());
        } else {
            log.info("🎫 Quầy: {} vé khung {} → BỊ TỪ CHỐI (không chuyến nào đủ chỗ cho cả nhóm)", quantity,
                    describe(routeId, slotStart));
        }
        return booking;
    }

    /**
     * Cho {@code customers} khách ảo của một khung đặt vé, mỗi khách 1 vé (ĐV-9), trong một giao dịch với một lần
     * khoá. Khách nào cũng được xếp theo {@link #PLACEMENT_ORDER}; hết chỗ thì mỗi khách còn lại một dòng bị từ
     * chối. Khung chưa có chuyến đang bán hay đã khởi hành thì không ghi gì và trả {@code onSale = false}: khách
     * chờ đêm sau, không bị từ chối (ĐV-13). Số khách mỗi đêm do job đêm tính (P9-3, ĐV-12).
     *
     * @param routeId   tuyến của khung
     * @param slotStart đầu khung, giờ tròn
     * @param customers số khách ảo đặt lượt này, từ 1
     * @param now       giờ chạy của job đêm — ghi làm thời điểm đặt (ĐV-8)
     */
    @Transactional
    public SimulatedOutcome bookSimulated(Long routeId, LocalDateTime slotStart, int customers, LocalDateTime now) {
        requireSlot(routeId, slotStart);
        if (customers < 1) {
            throw new IllegalArgumentException("Số khách ảo phải từ 1 trở lên.");
        }
        List<Trip> slot = lockSlot(routeId, slotStart, SIMULATED_STATUSES);
        if (slot.isEmpty()) {
            return new SimulatedOutcome(false, 0, 0);
        }
        List<Booking> rows = new ArrayList<>(customers);
        int booked = 0;
        for (int i = 0; i < customers; i++) {
            Trip trip = firstWithRoom(slot, 1);
            rows.add(place(slot.get(0), slotStart, trip, 1, BookingSource.SIMULATED, now));
            if (trip != null) {
                booked++;
            }
        }
        bookingRepository.saveAll(rows);
        log.debug("🎫 Khách ảo khung {}: {} có chỗ, {} bị từ chối", describe(routeId, slotStart), booked,
                customers - booked);
        return new SimulatedOutcome(true, booked, customers - booked);
    }

    /**
     * Các khung của một tuyến trong một ngày, cho màn "Bán vé tại quầy" (P9-2). Chỉ đọc, không khoá: con số ở đây
     * là để nhân viên xem; lúc bấm Bán, {@link #bookAtCounter} khoá và đọc lại. Mỗi khung liệt kê các chuyến chưa
     * hủy theo đúng thứ tự máy sẽ thử, kèm lý do khi chưa bán được (cùng các trường hợp bookAtCounter từ chối).
     *
     * @param now giờ hiện tại — chuyến đã tới giờ này thì không còn bán ở quầy
     * @return các khung theo giờ; rỗng nếu chưa chọn tuyến hay ngày, hoặc ngày đó tuyến không có chuyến
     */
    @Transactional(readOnly = true)
    public List<CounterSlotDto> counterSlots(Long routeId, LocalDate date, LocalDateTime now) {
        if (routeId == null || date == null) {
            return List.of();
        }
        Map<LocalDateTime, List<Trip>> bySlot = new TreeMap<>();
        for (Trip trip : tripRepository.findPlanTrips(List.of(routeId), COUNTER_VIEW_STATUSES, date.atStartOfDay(),
                date.plusDays(1).atStartOfDay())) {
            bySlot.computeIfAbsent(trip.getDepartureTime().truncatedTo(ChronoUnit.HOURS), key -> new ArrayList<>())
                    .add(trip);
        }
        List<CounterSlotDto> slots = new ArrayList<>(bySlot.size());
        for (Map.Entry<LocalDateTime, List<Trip>> entry : bySlot.entrySet()) {
            List<Trip> trips = new ArrayList<>(entry.getValue());
            trips.sort(PLACEMENT_ORDER);
            List<Trip> active = trips.stream().filter(t -> t.getStatus() == TripStatus.ACTIVE).toList();
            List<Trip> onSale = active.stream().filter(t -> t.getDepartureTime().isAfter(now)).toList();
            String note = null;
            if (onSale.isEmpty()) {
                if (!active.isEmpty()) {
                    note = "Đã tới giờ khởi hành: không bán thêm được.";
                } else if (trips.stream().anyMatch(t -> t.getStatus() == TripStatus.PENDING_APPROVAL)) {
                    note = "Chưa mở bán: chuyến của khung đang chờ duyệt.";
                } else {
                    note = "Khung đã chạy.";
                }
            }
            slots.add(new CounterSlotDto(entry.getKey(), trips,
                    active.stream().mapToInt(Trip::getTicketsSold).sum(),
                    active.stream().mapToInt(Trip::getTotalSeats).sum(),
                    !onSale.isEmpty(),
                    onSale.stream().mapToInt(t -> t.getTotalSeats() - t.getTicketsSold()).max().orElse(0),
                    onSale.stream().mapToInt(Trip::getTotalSeats).max().orElse(0),
                    note));
        }
        return slots;
    }

    /**
     * Khoá các chuyến ứng viên của khung theo id tăng dần và đọc lại chúng dưới khoá (xem javadoc của lớp).
     *
     * @return các chuyến vẫn thuộc khung và vẫn ở trạng thái ứng viên sau khi khoá, sắp theo {@link #PLACEMENT_ORDER}
     */
    private List<Trip> lockSlot(Long routeId, LocalDateTime slotStart, List<TripStatus> statuses) {
        LocalDateTime slotEnd = slotStart.plusHours(1);
        List<Trip> found = new ArrayList<>(tripRepository.findPlanTrips(List.of(routeId), statuses, slotStart,
                slotEnd));
        found.sort(Comparator.comparing(Trip::getId));
        List<Trip> locked = new ArrayList<>(found.size());
        for (Trip trip : found) {
            entityManager.refresh(trip, LockModeType.PESSIMISTIC_WRITE);
            boolean stillInSlot = !trip.isDeleted()
                    && routeId.equals(trip.getRoute().getId())
                    && !trip.getDepartureTime().isBefore(slotStart)
                    && trip.getDepartureTime().isBefore(slotEnd);
            if (stillInSlot && statuses.contains(trip.getStatus())) {
                locked.add(trip);
            }
        }
        locked.sort(PLACEMENT_ORDER);
        return locked;
    }

    /** Chuyến đầu tiên (theo thứ tự đã sắp) còn đủ chỗ cho cả nhóm; null nếu không có. */
    private static Trip firstWithRoom(List<Trip> ordered, int quantity) {
        for (Trip trip : ordered) {
            if (trip.getTotalSeats() - trip.getTicketsSold() >= quantity) {
                return trip;
            }
        }
        return null;
    }

    /**
     * Dựng dòng đặt vé; có chuyến thì cộng vé cho chuyến (đang bị khoá, cùng giao dịch — ĐV-3).
     *
     * @param anyTripOfSlot một chuyến của khung, để lấy tuyến cho cả dòng bị từ chối
     * @param placedOn      chuyến nhận cả nhóm; null = bị từ chối
     */
    private static Booking place(Trip anyTripOfSlot, LocalDateTime slotStart, Trip placedOn, int quantity,
            BookingSource source, LocalDateTime now) {
        Booking booking = new Booking();
        booking.setRoute(anyTripOfSlot.getRoute());
        booking.setSlotStart(slotStart);
        booking.setTrip(placedOn);
        booking.setQuantity(quantity);
        booking.setOutcome(placedOn != null ? BookingOutcome.BOOKED : BookingOutcome.REFUSED);
        booking.setSource(source);
        booking.setBookedAt(now);
        if (placedOn != null) {
            placedOn.setTicketsSold(placedOn.getTicketsSold() + quantity);
        }
        return booking;
    }

    private static void requireSlot(Long routeId, LocalDateTime slotStart) {
        if (routeId == null) {
            throw new IllegalArgumentException("Chưa chọn tuyến.");
        }
        if (slotStart == null || !slotStart.equals(slotStart.truncatedTo(ChronoUnit.HOURS))) {
            throw new IllegalArgumentException("Khung phải bắt đầu đúng giờ tròn (ví dụ 18:00), nhận: " + slotStart);
        }
    }

    /** Ô không bắt buộc: bỏ khoảng trắng hai đầu, rỗng thành null, dài quá thì báo lỗi thay vì cắt im lặng. */
    private static String optionalText(String value, int maxLength, String label) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(label + " dài quá " + maxLength + " ký tự.");
        }
        return trimmed;
    }

    private static String describe(Long routeId, LocalDateTime slotStart) {
        return "tuyến #" + routeId + " " + slotStart.format(SLOT_FORMAT);
    }
}
