package giang.com.BusManagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Màn "Khung đã chạy" (Phase 9 P9-5, ĐV-5): mỗi khung đã chạy xong trong 7 hay 30 ngày gần nhất — ghế, vé, số người
 * bị từ chối, ghế trống — và dòng tổng. Trả lời câu "dự báo và điều chuyến phục vụ được bao nhiêu phần nhu cầu" cho
 * chương đánh giá. Mọi con số do SlotOutcomeService tính sẵn; template chỉ hiển thị.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SlotOutcomeViewDto {

    /** Số ngày của cửa sổ: 7 hay 30. */
    private int days;
    /** Ngày đầu và ngày cuối (hôm nay) của cửa sổ, tính theo ngày khởi hành. */
    private LocalDate from;
    private LocalDate to;

    /** Mỗi khung một dòng, khung mới nhất trước. */
    private List<RowDto> rows;
    private TotalsDto totals;

    /**
     * Một khung (tuyến + ngày + giờ tròn) đã chạy xong: các chuyến COMPLETED của nó, như dự báo gom
     * (ForecastService.aggregateSlots) — chuyến tăng cường 18:30 nằm trong khung 18:00.
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RowDto {
        private long routeId;
        private String routeLabel;
        private LocalDateTime slotStart;
        /** Số chuyến đã chạy của khung: 1 chuyến chính, thêm 1 cho mỗi chuyến tăng cường. */
        private int trips;
        /** Tổng ghế của các chuyến đã chạy. */
        private int seats;
        /** Ghế xe chuẩn của tuyến (loại xe phù hợp); null khi tuyến chưa có. */
        private Integer standardSeats;
        private int tickets;
        /**
         * Số người bị từ chối (khách ảo lẫn quầy). null = khung không có dòng đặt vé nào: lịch sử mô phỏng và các
         * khung chạy trước Phase 9 không ghi người bị từ chối, nên "không biết", không phải 0.
         */
        private Integer refused;
        /** Ghế − vé. */
        private int emptySeats;
        /** Mục 4A: khung chạy ít ghế hơn một xe chuẩn của tuyến — "khung đông" lại được đo theo xe chuẩn. */
        private boolean belowStandard;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TotalsDto {
        private int slots;
        private int trips;
        private int seats;
        private int tickets;
        private int emptySeats;
        /** % vé trên ghế; null khi không có ghế nào. */
        private Double loadFactor;

        /** Số khung có dòng đặt vé — chỉ các khung này mới biết số người bị từ chối. */
        private int slotsWithBookings;
        /** Vé của các khung có dòng đặt vé. */
        private int ticketsWithBookings;
        /** Tổng người bị từ chối (trên các khung có dòng đặt vé). */
        private int refused;
        private int slotsWithRefusals;
        /**
         * % nhu cầu được phục vụ trên các khung có dòng đặt vé: vé ÷ (vé + bị từ chối). null khi chưa có khung nào có
         * dòng đặt vé.
         */
        private Double servedShare;

        /** Mục 4A: số khung chạy dưới một xe chuẩn, và số người bị từ chối ở các khung đó. */
        private int slotsBelowStandard;
        private int refusedBelowStandard;
    }
}
