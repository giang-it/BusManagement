package giang.com.BusManagement.controller.admin;

import giang.com.BusManagement.service.SlotOutcomeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Khung đã chạy (Phase 9 P9-5, ĐV-5): ghế, vé, người bị từ chối, ghế trống của từng khung đã chạy xong.
 *
 * Chỉ đọc, chỉ inject Service — cùng khuôn với các màn hình phân tích dưới /admin/analytics/.
 */
@Controller
@RequestMapping("/admin/analytics/slot-outcomes")
@RequiredArgsConstructor
public class SlotOutcomeController {

    private final SlotOutcomeService slotOutcomeService;

    /** @param days 7 hay 30 ngày gần nhất; số khác quy về 7 (SlotOutcomeService). */
    @GetMapping
    public String view(@RequestParam(defaultValue = "7") int days, Model model) {
        model.addAttribute("view", slotOutcomeService.build(days));
        return "admin/slot-outcomes";
    }
}
