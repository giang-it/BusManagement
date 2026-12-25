package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.repository.TripRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lỗi #23/#24 — hai chính sách của TripService được phơi ra cho tầng UI HỎI thay
 * vì tự chép: {@code allowedTransitionsFrom(status)} (whitelist FSM) và
 * {@code deleteRefusalReason(trip)} (chính sách xóa theo trạng thái).
 *
 * Điều đáng chốt không phải giá trị trả về mà là TÍNH TƯƠNG ĐƯƠNG: cái UI được
 * mời phải đúng bằng cái service chấp nhận. Nên mỗi hàm được đối chiếu với đường
 * thực thi thật trên MỌI trạng thái: {@code allowedTransitionsFrom} với
 * {@code updateTripStatus()} trên cả 25 cặp (from, to); {@code deleteRefusalReason}
 * với {@code deleteTrip()} trên 5 trạng thái × có/không có vé. Nếu ai sửa bảng
 * canTransition() hay switch trong deleteRefusalReason() mà quên bên kia, test này
 * đỏ.
 *
 * Chạy trên busmanagement_test, @Transactional nên mọi bản ghi được rollback.
 */
@SpringBootTest
@Transactional
class TripServicePolicyExposureTest {

    @Autowired private TripService tripService;
    @Autowired private TripRepository tripRepository;

    // =====================================================================
    // allowedTransitionsFrom — bảng, và tương đương với updateTripStatus()
    // =====================================================================

    @Test
    void allowedTransitions_matchTheDocumentedWhitelist_includingSelf() {
        assertEquals(List.of(TripStatus.ACTIVE, TripStatus.PENDING_APPROVAL, TripStatus.CANCELLED),
                tripService.allowedTransitionsFrom(TripStatus.PENDING_APPROVAL));
        assertEquals(List.of(TripStatus.ACTIVE, TripStatus.DEPARTED, TripStatus.CANCELLED),
                tripService.allowedTransitionsFrom(TripStatus.ACTIVE));
        assertEquals(List.of(TripStatus.DEPARTED, TripStatus.COMPLETED),
                tripService.allowedTransitionsFrom(TripStatus.DEPARTED));
        assertEquals(List.of(TripStatus.COMPLETED), tripService.allowedTransitionsFrom(TripStatus.COMPLETED),
                "terminal: chỉ còn chính nó");
        assertEquals(List.of(TripStatus.CANCELLED), tripService.allowedTransitionsFrom(TripStatus.CANCELLED),
                "terminal: chỉ còn chính nó");
    }

    @Test
    void allowedTransitions_isExactlyWhatUpdateTripStatusAccepts_onAll25Pairs() {
        for (TripStatus from : TripStatus.values()) {
            for (TripStatus to : TripStatus.values()) {
                Trip t = saveTrip(from, 0);
                // Bảng này chỉ hỏi whitelist: chuyến đã chạy xong giờ, để luật giờ (#51) không xen vào.
                t.setDepartureTime(LocalDateTime.now().minusHours(3));
                t.setArrivalTimeExpected(LocalDateTime.now().minusHours(1));
                boolean offered = tripService.allowedTransitionsFrom(from).contains(to);
                boolean accepted;
                try {
                    tripService.updateTripStatus(t.getId(), to);
                    accepted = true;
                } catch (IllegalStateException refused) {
                    accepted = false;
                }
                assertEquals(accepted, offered,
                        "(" + from + " → " + to + "): UI mời=" + offered + " nhưng FSM nhận=" + accepted);
            }
        }
    }

    @Test
    void cancelButtonRule_theBoardWillOffer_onlyPendingAndActive() {
        // Đúng cái nút "Hủy" của trip-list.html sẽ hỏi (lỗi #23): DEPARTED không còn hủy được.
        assertTrue(tripService.allowedTransitionsFrom(TripStatus.PENDING_APPROVAL).contains(TripStatus.CANCELLED));
        assertTrue(tripService.allowedTransitionsFrom(TripStatus.ACTIVE).contains(TripStatus.CANCELLED));
        assertFalse(tripService.allowedTransitionsFrom(TripStatus.DEPARTED).contains(TripStatus.CANCELLED));
        assertFalse(tripService.allowedTransitionsFrom(TripStatus.COMPLETED).contains(TripStatus.CANCELLED));
        // CANCELLED chứa chính nó (same-state luôn hợp lệ) — nhưng "hủy một chuyến đã
        // hủy" là no-op, nên cancelRefusalReason() (nút Hủy hỏi nó từ Phase 9) loại thêm
        // same-state trước khi mời. Chốt ở đây để biết hai lớp cố ý khác nhau đúng điều
        // kiện đó (cộng luật vé của ĐV-3, xem phần cancelRefusalReason bên dưới).
        assertTrue(tripService.allowedTransitionsFrom(TripStatus.CANCELLED).contains(TripStatus.CANCELLED));
    }

    // =====================================================================
    // cancelRefusalReason (Phase 9, ĐV-3) — bảng, và tương đương với updateTripStatus(CANCELLED)
    // =====================================================================

    @Test
    void cancelRefusal_followsThePolicy_activeWithTicketsCannotBeCancelled() {
        assertNull(tripService.cancelRefusalReason(saveTrip(TripStatus.PENDING_APPROVAL, 0)));
        assertNull(tripService.cancelRefusalReason(saveTrip(TripStatus.PENDING_APPROVAL, 7)),
                "chờ duyệt không bán được vé; số vé lịch sử không chặn");
        assertNull(tripService.cancelRefusalReason(saveTrip(TripStatus.ACTIVE, 0)), "đang bán, chưa có vé → hủy được");
        assertNotNull(tripService.cancelRefusalReason(saveTrip(TripStatus.ACTIVE, 5)), "đang bán, đã có vé → không");
        assertNotNull(tripService.cancelRefusalReason(saveTrip(TripStatus.DEPARTED, 0)));
        assertNotNull(tripService.cancelRefusalReason(saveTrip(TripStatus.COMPLETED, 0)));
        assertNotNull(tripService.cancelRefusalReason(saveTrip(TripStatus.CANCELLED, 0)), "đã hủy: không mời");
    }

    /**
     * Cái nút "Hủy" được mời phải đúng bằng cái updateTripStatus(CANCELLED) nhận, trên mọi trạng thái × có/không
     * vé — và cùng một câu từ chối. Riêng CANCELLED: FSM nhận như một no-op nhưng UI không mời (xem ca trên).
     */
    @Test
    void cancelRefusal_isExactlyWhatUpdateTripStatusEnforces_onAllStatusesWithAndWithoutTickets() {
        for (TripStatus status : TripStatus.values()) {
            if (status == TripStatus.CANCELLED) {
                continue;
            }
            for (int sold : new int[] { 0, 3 }) {
                Trip t = saveTrip(status, sold);
                String reason = tripService.cancelRefusalReason(t);
                if (reason == null) {
                    tripService.updateTripStatus(t.getId(), TripStatus.CANCELLED); // không được ném
                    assertEquals(TripStatus.CANCELLED, tripRepository.findById(t.getId()).orElseThrow().getStatus(),
                            status + "/" + sold + " vé");
                } else {
                    IllegalStateException ex = assertThrows(IllegalStateException.class,
                            () -> tripService.updateTripStatus(t.getId(), TripStatus.CANCELLED), status + "/" + sold);
                    if (status == TripStatus.ACTIVE) {
                        assertEquals(reason, ex.getMessage(), "luật vé: cùng một câu từ chối ở cả hai nơi");
                    }
                }
            }
        }
    }

    // =====================================================================
    // deleteRefusalReason — bảng, và tương đương với deleteTrip()
    // =====================================================================

    @Test
    void deleteRefusal_followsThePerStatusPolicy() {
        assertNotNull(tripService.deleteRefusalReason(saveTrip(TripStatus.DEPARTED, 0)));
        assertNotNull(tripService.deleteRefusalReason(saveTrip(TripStatus.COMPLETED, 0)));
        assertNotNull(tripService.deleteRefusalReason(saveTrip(TripStatus.ACTIVE, 5)), "ACTIVE có vé → không xóa (và từ Phase 9 cũng không hủy)");
        assertNull(tripService.deleteRefusalReason(saveTrip(TripStatus.ACTIVE, 0)), "ACTIVE chưa bán vé → xóa được");
        assertNull(tripService.deleteRefusalReason(saveTrip(TripStatus.PENDING_APPROVAL, 7)), "PENDING xóa được kể cả có vé");
        assertNull(tripService.deleteRefusalReason(saveTrip(TripStatus.CANCELLED, 21)), "CANCELLED xóa được kể cả có vé");
    }

    @Test
    void deleteRefusal_isExactlyWhatDeleteTripEnforces_onAllStatusesWithAndWithoutTickets() {
        for (TripStatus status : TripStatus.values()) {
            for (int sold : new int[] { 0, 3 }) {
                Trip t = saveTrip(status, sold);
                String reason = tripService.deleteRefusalReason(t);
                if (reason == null) {
                    tripService.deleteTrip(t.getId()); // không được ném
                    assertTrue(tripRepository.findById(t.getId()).isEmpty(),
                            status + "/" + sold + " vé: đã báo xóa được thì phải xóa mềm thật");
                } else {
                    IllegalStateException ex = assertThrows(IllegalStateException.class,
                            () -> tripService.deleteTrip(t.getId()), status + "/" + sold + " vé");
                    assertEquals(reason, ex.getMessage(), "cùng một câu từ chối ở cả hai nơi");
                }
            }
        }
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private Trip saveTrip(TripStatus status, int sold) {
        Trip t = new Trip();
        t.setStatus(status);
        t.setTotalSeats(40);
        t.setTicketsSold(sold);
        t.setDepartureTime(LocalDateTime.now().plusDays(2));
        t.setArrivalTimeExpected(LocalDateTime.now().plusDays(2).plusHours(2));
        return tripRepository.save(t);
    }
}
