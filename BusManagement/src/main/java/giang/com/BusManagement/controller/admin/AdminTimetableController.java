package giang.com.BusManagement.controller.admin;

import giang.com.BusManagement.dto.RegularTimetableRunDto;
import giang.com.BusManagement.dto.RestDayShareDto;
import giang.com.BusManagement.service.RegularTimetableService;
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

/**
 * Lịch thường lệ (route pairs CT6, CM-14): Admin xem các cặp tuyến có lịch và bấm nút tạo chuyến
 * thường lệ cho N ngày tới. Mọi luật nằm ở RegularTimetableService / TripService; controller chỉ
 * nhận đầu vào và hiện kết quả qua flash, theo khuôn AdminBusController.
 */
@Controller
@RequestMapping("/admin/timetable")
@RequiredArgsConstructor
public class AdminTimetableController {

    private static final java.time.format.DateTimeFormatter DAY = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RegularTimetableService regularTimetableService;

    @GetMapping
    public String view(Model model) {
        model.addAttribute("view", regularTimetableService.overview());
        return "admin/timetable";
    }

    @PostMapping("/generate")
    public String generate(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam int days, RedirectAttributes redirectAttributes) {
        try {
            RegularTimetableRunDto run = regularTimetableService.generate(from, days);
            redirectAttributes.addFlashAttribute("run", run);
            redirectAttributes.addFlashAttribute("success", "Đã xếp lịch " + run.getFrom().format(DAY) + " → "
                    + run.getTo().format(DAY) + ": " + run.getCreated() + " chuyến mở bán, " + run.getPending()
                    + " chuyến chờ phân công xe.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Lỗi: " + e.getMessage());
        }
        return "redirect:/admin/timetable";
    }

    /** "Chia lại ngày nghỉ" (LD-13): người thiếu ngày nghỉ nhường vài lượt đi–về cho người còn dư; xe, giờ, vé giữ nguyên. */
    @PostMapping("/share-rest-days")
    public String shareRestDays(RedirectAttributes redirectAttributes) {
        try {
            RestDayShareDto result = regularTimetableService.shareRestDays();
            redirectAttributes.addFlashAttribute(result.getStillShort().isEmpty() ? "success" : "error",
                    result.getShortBefore() == 0 ? "Mọi người đã đủ ngày nghỉ, không cần đổi ai."
                            : "Đã đổi người ở " + result.getChangedTrips() + " chuyến. Số lượt người thiếu ngày nghỉ: "
                                    + result.getShortBefore() + " → " + result.getStillShort().size()
                                    + (result.getStillShort().isEmpty() ? "." : ". Còn thiếu vì không ai thay được: "
                                            + String.join(", ", result.getStillShort()) + "."));
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Lỗi: " + e.getMessage());
        }
        return "redirect:/admin/timetable";
    }
}
