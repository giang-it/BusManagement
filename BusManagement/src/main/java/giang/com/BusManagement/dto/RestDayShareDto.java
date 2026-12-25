package giang.com.BusManagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Kết quả một lần "Chia lại ngày nghỉ" (LD-13). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RestDayShareDto {
    /** Số lượt (người, tháng) thiếu ngày nghỉ trước khi chia. */
    private int shortBefore;
    /** "tên (tháng)" của những lượt vẫn thiếu, vì không ai thay được; rỗng = mọi người đều đủ. */
    private List<String> stillShort;
    /** Số chuyến có người được đổi. */
    private int changedTrips;
}
