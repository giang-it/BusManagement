package giang.com.BusManagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.YearMonth;
import java.util.List;

/**
 * Ai đã đủ, ai chưa đủ ngày nghỉ trong tháng (LD-13, đề cương I.3.b), theo lịch đã xếp tới lúc xem. Ngày chưa xếp lịch
 * được đếm là ngày nghỉ (RestDayRule), nên tháng mới xếp được vài ngày thì con số còn cao.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RestDayViewDto {

    /** Số ngày nghỉ ít nhất mỗi tháng (RestDayRule.MIN_REST_DAYS_PER_MONTH). */
    private int minimum;
    private List<YearMonth> months;
    /** Mỗi tài xế, phụ xe đang hoạt động một dòng, người ít ngày nghỉ nhất trước. */
    private List<Row> rows;

    /** Số người chưa đủ ngày nghỉ trong tháng thứ {@code month} của {@link #months}. */
    public long shortCount(int month) {
        return rows.stream().filter(row -> row.getRestDays().get(month) < minimum).count();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Row {
        private Long userId;
        private String fullName;
        /** Số ngày nghỉ từng tháng, cùng thứ tự với months. */
        private List<Integer> restDays;
    }
}
