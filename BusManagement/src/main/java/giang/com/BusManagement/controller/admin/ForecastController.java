package giang.com.BusManagement.controller.admin;

import giang.com.BusManagement.dto.DemandForecastViewDto;
import giang.com.BusManagement.service.ForecastService;
import giang.com.BusManagement.service.PairPlanService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Dự Báo Nhu Cầu (Phase 6) — dự báo thống kê (hồi quy Poisson theo lịch).
 *
 * Chỉ đọc, không có action ghi nào: màn hình đưa ra DỰ BÁO để Admin tự quyết
 * định, không tạo chuyến và không phân công ai.
 *
 * TRANG RIÊNG, KHÔNG PHẢI TAB — sai lệch có chủ ý so với câu chữ của Phase 6
 * trong THESIS_ROADMAP.md ("wired into a new tab in dashboard-analytics.html"),
 * đã được chủ dự án duyệt ngày 2026-07-22. Lý do: Demand Forecast thuộc trụ cột
 * 2 (Hỗ trợ ra quyết định), và chính roadmap đã ghi ở Developer Note của Phase 4
 * rằng nhét deliverable trụ cột 2 thành thêm một tab giữa các bảng thống kê trụ
 * cột 1 sẽ chôn vùi đúng cái ranh giới mà luận văn cần bảo vệ. Lý do CƠ HỌC từng
 * buộc Phase 4 phải tách trang (getOverview() không nhận tham số) không áp dụng
 * ở đây, nhưng lý do KHÁI NIỆM thì áp dụng nguyên vẹn.
 *
 * Vẫn nằm dưới /admin/analytics/ và được liên kết từ trang Analytics, giống
 * cách Phase 4 đặt màn Đề xuất tài xế.
 *
 * Chỉ inject Service (mẫu AdminBusController), không đụng Repository.
 */
@Controller
@RequestMapping("/admin/analytics/forecast")
@RequiredArgsConstructor
public class ForecastController {

    private final ForecastService forecastService;
    private final PairPlanService pairPlanService;

    /**
     * Không nhận tham số: chân trời dự báo cố định 45 ngày kể từ ngày mai (xem trước 90
     * ngày), và phạm vi lịch sử là toàn bộ dữ liệu sẵn có. Chưa có nhu cầu nào cần Admin
     * chỉnh các giá trị đó, nên không thêm tham số chỉ vì có thể thêm.
     *
     * buildForecastPage() chứ không phải buildForecast(): chỉ màn này cần phần tự chấm
     * điểm (QĐ-16, G5-4).
     */
    @GetMapping
    public String viewForecast(Model model) {
        DemandForecastViewDto view = forecastService.buildForecastPage();
        model.addAttribute("view", view);
        // Route pairs CT7 (phần M1): bảng từng tuần gom theo cặp tuyến — chỉ đổi thứ tự hiển thị.
        model.addAttribute("pairGroups", pairPlanService.forecastByPair(view.getSeries()));
        return "admin/demand-forecast";
    }
}
