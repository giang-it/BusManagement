package giang.com.BusManagement.controller.admin;

import giang.com.BusManagement.domain.Booking;
import giang.com.BusManagement.domain.BookingOutcome;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.service.BookingService;
import giang.com.BusManagement.service.RouteService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Bán vé tại quầy (Phase 9 P9-2, ĐV-6): cửa cho người thật vào cùng BookingService với khách ảo. Nhân viên chọn
 * tuyến và ngày, xem các khung (mỗi khung kèm các chuyến theo đúng thứ tự máy xếp), rồi bán n vé vào một khung —
 * máy chọn chuyến (ĐV-1). Mọi luật nằm ở BookingService; controller chỉ nhận đầu vào và hiện kết quả qua flash,
 * theo khuôn AdminTimetableController (chỉ gọi service).
 */
@Controller
@RequestMapping("/admin/bookings/counter")
@RequiredArgsConstructor
public class BookingCounterController {

    private static final DateTimeFormatter SLOT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final BookingService bookingService;
    private final RouteService routeService;

    @GetMapping
    public String view(@RequestParam(required = false) Long routeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            Model model) {
        LocalDate day = date != null ? date : LocalDate.now();
        model.addAttribute("routes", routeService.findAllWithStations());
        model.addAttribute("routeId", routeId);
        model.addAttribute("date", day);
        model.addAttribute("slots", routeId != null
                ? bookingService.counterSlots(routeId, day, LocalDateTime.now())
                : List.of());
        return "admin/counter-sale";
    }

    /**
     * Bán một lượt. Có chỗ: báo chuyến đã nhận cả nhóm. Hết chỗ: báo đã ghi bị từ chối (dự báo tính họ vào nhu
     * cầu, ĐV-4). Ba lỗi không ghi gì (chưa mở bán, đã tới giờ, nhóm lớn hơn chuyến lớn nhất): báo lỗi.
     */
    @PostMapping
    public String sell(@RequestParam Long routeId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime slotStart,
            @RequestParam(required = false) Integer quantity,
            @RequestParam(required = false) String customerName,
            @RequestParam(required = false) String customerPhone,
            RedirectAttributes redirectAttributes) {
        int tickets = quantity != null ? quantity : 0;
        try {
            Booking booking = bookingService.bookAtCounter(routeId, slotStart, tickets, customerName, customerPhone,
                    LocalDateTime.now());
            if (booking.getOutcome() == BookingOutcome.BOOKED) {
                Trip trip = booking.getTrip();
                redirectAttributes.addFlashAttribute("success", String.format(
                        "Đã bán %d vé khung %s: xếp vào chuyến #%d (%s, %s) — chuyến này giờ %d/%d vé.",
                        tickets, slotStart.format(SLOT), trip.getId(), trip.getDepartureTime().format(TIME),
                        trip.isExtraTrip() ? "tăng cường" : "chuyến chính", trip.getTicketsSold(),
                        trip.getTotalSeats()));
            } else {
                redirectAttributes.addFlashAttribute("warning", String.format(
                        "Hết chỗ: không chuyến nào của khung %s còn đủ %d chỗ cho cả nhóm (nhóm không bị tách). "
                                + "Đã ghi %d vé bị từ chối — dự báo sẽ tính các khách này vào nhu cầu.",
                        slotStart.format(SLOT), tickets, tickets));
            }
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Lỗi: " + e.getMessage());
        }
        return "redirect:/admin/bookings/counter?routeId=" + routeId + "&date=" + slotStart.toLocalDate();
    }
}
