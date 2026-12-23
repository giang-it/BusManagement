package giang.com.BusManagement.dto;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Một dòng của hộp "Còn chuyến cần đổi theo" hiện sau khi lưu form Sửa chuyến (TripFollowUpService): chuyến
 * {@code tripId} đang ghi một chiếc xe hay một người không còn ở bến đi của nó.
 *
 * @param token       mã của dòng, gửi lại nguyên văn khi bấm "Đổi ngay"
 * @param kind        thiếu xe, thiếu người, hay lượt kia của cùng vòng dự báo
 * @param sourceId    chuyến Admin vừa sửa
 * @param tripId      chuyến cần đổi theo
 * @param current     xe / người / xe và kíp mà chuyến đó đang ghi
 * @param replacement xe / người / xe và kíp sẽ thay; null khi người cũ bị bỏ mà không có ai thay
 * @param seats       số ghế đang mở bán
 * @param newSeats    số ghế sau khi đổi (bằng số chỗ của xe mới); bằng seats khi không đổi xe
 * @param refusal     vì sao không đổi ngay được; null = nút "Đổi ngay" bấm được
 */
public record TripFollowUpDto(String token, Kind kind, Long sourceId, Long tripId, LocalDateTime departure,
        String from, String to, String current, String replacement, int seats, int newSeats, String refusal)
        implements Serializable {

    public enum Kind {
        BUS, PERSON, LOOP
    }
}
