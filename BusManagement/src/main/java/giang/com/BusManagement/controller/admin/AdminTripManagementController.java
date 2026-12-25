package giang.com.BusManagement.controller.admin;

import giang.com.BusManagement.domain.*;
import giang.com.BusManagement.repository.*;
import giang.com.BusManagement.service.TripFollowUpService;
import giang.com.BusManagement.service.TripService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/admin/trip-management")
@RequiredArgsConstructor
public class AdminTripManagementController {

    private final TripRepository tripRepository;
    private final RouteRepository routeRepository;
    private final BusRepository busRepository;
    private final DriverRepository driverRepository;
    private final TripService tripService;
    private final TripFollowUpService tripFollowUpService;

    // ==================== DANH SÁCH TRIPS ====================

    /**
     * Cửa sổ (ngày) cho chuyến ĐÃ KẾT THÚC trên danh sách; chuyến chưa kết thúc theo cửa sổ dưới
     * (QĐ-12, docs/development/forecast_decisions.md). Không có lựa chọn "tất cả": với lịch
     * sử mô phỏng từ 2023 (~21 nghìn chuyến) trang nạp toàn bộ sẽ nặng ~80 MB — lịch sử
     * đầy đủ được đọc qua các màn Thống kê / Dự báo, không qua bảng này.
     */
    static final List<Integer> FINISHED_WINDOW_DAYS_OPTIONS = List.of(7, 30, 90);
    static final int DEFAULT_FINISHED_WINDOW_DAYS = 30;

    /**
     * Chuyến đang mở bán khởi hành trong từng này ngày tới (0 = mọi chuyến). Lịch thường lệ dài 45 ngày (LD-10): hiện
     * hết thì hơn 800 chuyến sắp tới đẩy chuyến của hôm nay xuống cuối trang.
     */
    static final List<Integer> UPCOMING_WINDOW_DAYS_OPTIONS = List.of(7, 30, 0);
    static final int DEFAULT_UPCOMING_WINDOW_DAYS = 7;

    /**
     * Danh sách chuyến xe: chuyến đang mở bán trong DEFAULT_UPCOMING_WINDOW_DAYS ngày tới, mọi chuyến chờ duyệt và
     * đang chạy, cộng chuyến đã kết thúc trong DEFAULT_FINISHED_WINDOW_DAYS ngày gần nhất.
     */
    @GetMapping("/trips")
    public String listAllTrips(Model model) {
        showTripList(model, null, DEFAULT_FINISHED_WINDOW_DAYS, DEFAULT_UPCOMING_WINDOW_DAYS);
        return "admin/trip-list";
    }

    /**
     * Lọc trips theo trạng thái, cửa sổ ngày của chuyến đã kết thúc và của chuyến sắp chạy. Giá trị days, ahead
     * không nằm trong danh sách lựa chọn thì dùng mặc định.
     */
    @GetMapping("/trips/filter")
    public String filterTrips(@RequestParam(required = false) String status,
            @RequestParam(required = false) Integer days, @RequestParam(required = false) Integer ahead, Model model) {
        TripStatus tripStatus = (status != null && !status.isEmpty()) ? TripStatus.valueOf(status) : null;
        int windowDays = days != null && FINISHED_WINDOW_DAYS_OPTIONS.contains(days)
                ? days
                : DEFAULT_FINISHED_WINDOW_DAYS;
        showTripList(model, tripStatus, windowDays, ahead != null && UPCOMING_WINDOW_DAYS_OPTIONS.contains(ahead)
                ? ahead
                : DEFAULT_UPCOMING_WINDOW_DAYS);
        model.addAttribute("selectedStatus", status);
        return "admin/trip-list";
    }

    /**
     * Bảng chuyến, kèm nhãn "không ở bến đi" của các chuyến sắp chạy (TripFollowUpService.misplaced). Nhãn tính trên cả
     * lịch, kể cả chuyến bị ẩn: vị trí của xe và người suy từ mọi chuyến trước đó.
     */
    private void showTripList(Model model, TripStatus status, int windowDays, int aheadDays) {
        LocalDateTime since = LocalDate.now().minusDays(windowDays).atStartOfDay();
        List<Trip> all = tripService.getTripsForList(status, since);
        LocalDate lastShown = LocalDate.now().plusDays(aheadDays);
        List<Trip> trips = aheadDays == 0 ? all : all.stream().filter(trip -> trip.getStatus() != TripStatus.ACTIVE
                || !trip.getDepartureTime().toLocalDate().isAfter(lastShown)).toList();
        populateTripList(model, trips);
        model.addAttribute("misplaced", tripFollowUpService.misplaced(all, status == null));
        model.addAttribute("hiddenCount", all.size() - trips.size());
        model.addAttribute("lastShown", lastShown);
        model.addAttribute("aheadDays", aheadDays);
        model.addAttribute("aheadDaysOptions", UPCOMING_WINDOW_DAYS_OPTIONS);
        model.addAttribute("windowDays", windowDays);
        model.addAttribute("windowDaysOptions", FINISHED_WINDOW_DAYS_OPTIONS);
    }

    /**
     * Đổ danh sách chuyến vào model kèm ba tập id quyết định NÚT NÀO ĐƯỢC MỜI:
     * sửa / hủy / xóa. Template chỉ hỏi {@code contains(trip.id)} — nó KHÔNG còn tự
     * chép điều kiện trạng thái bằng tay (lỗi #23).
     *
     * Mỗi tập được suy từ đúng chính sách mà tầng chấp nhận sẽ áp:
     * <ul>
     * <li>sửa — {@link #editRefusalReason} (lỗi #18), cùng method mà GET/POST sửa dùng;</li>
     * <li>hủy — {@code TripService.cancelTripOrLoopRefusalReason(trip)} == null: FSM cho sang
     * CANCELLED, chuyến chưa ở CANCELLED (FSM cho same-state qua như một no-op, nhưng
     * nút "Hủy" trên chuyến đã hủy là nút vô nghĩa), từ Phase 9 (ĐV-3) chuyến đang bán chưa có vé,
     * và lượt của vòng dự báo hủy theo cả vòng (#37) — đúng chính sách mà cancelTripOrLoop() thực thi;</li>
     * <li>xóa — {@code TripService.deleteTripOrLoopRefusalReason(trip)} == null, tức đúng
     * chính sách mà deleteTripOrLoop() sẽ thực thi.</li>
     * </ul>
     * Trước đây nút Hủy hiện cả trên DEPARTED (FSM cấm DEPARTED → CANCELLED) và nút
     * Xóa hiện theo {@code ticketsSold == 0} — chỉ đúng cho nhánh ACTIVE — nên vừa
     * mời thứ bị từ chối (10 nút trên dữ liệu thật) vừa giấu thứ được phép (136
     * chuyến). Đây là lớp KHÔNG-MỜI; lớp chặn thật vẫn ở service và không đổi.
     *
     * Ba lần lặp trên danh sách đã nạp sẵn, không truy vấn thêm — trừ lượt của vòng
     * dự báo (một truy vấn đọc các lượt cùng vòng) — rẻ kể cả với hơn hai nghìn dòng.
     */
    private void populateTripList(Model model, List<Trip> trips) {
        java.util.Set<Long> editableIds = new java.util.HashSet<>();
        java.util.Set<Long> cancellableIds = new java.util.HashSet<>();
        java.util.Set<Long> deletableIds = new java.util.HashSet<>();
        for (Trip trip : trips) {
            if (editRefusalReason(trip) == null) {
                editableIds.add(trip.getId());
            }
            if (tripService.cancelTripOrLoopRefusalReason(trip) == null) {
                cancellableIds.add(trip.getId());
            }
            if (tripService.deleteTripOrLoopRefusalReason(trip) == null) {
                deletableIds.add(trip.getId());
            }
        }
        model.addAttribute("trips", trips);
        model.addAttribute("statuses", TripStatus.values());
        model.addAttribute("editableIds", editableIds);
        model.addAttribute("cancellableIds", cancellableIds);
        model.addAttribute("deletableIds", deletableIds);
    }

    // ==================== TẠO TRIP THỦ CÔNG ====================

    /**
     * Hiển thị form tạo trip thủ công
     */
    @GetMapping("/trips/create")
    public String showCreateTripForm(Model model) {
        model.addAttribute("trip", new Trip());
        model.addAttribute("routes", routeRepository.findAllWithStations());
        model.addAttribute("buses", busRepository.findAll());
        model.addAttribute("drivers", driverRepository.findAll());
        return "admin/trip-create-form";
    }

    /**
     * Lưu trip mới
     */
    @PostMapping("/trips/create")
    public String createTrip(@ModelAttribute Trip trip,
            @RequestParam Long routeId,
            @RequestParam Long busId,
            @RequestParam Long driverId,
            @RequestParam(required = false) Long assistantId,
            @RequestParam(required = false) List<Long> coDriverIds,
            RedirectAttributes redirectAttributes) {
        try {
            // Gán route, bus, driver
            Route route = routeRepository.findById(routeId)
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy tuyến"));
            Bus bus = busRepository.findById(busId)
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy xe"));
            Driver driver = driverRepository.findById(driverId)
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy tài xế"));

            trip.setRoute(route);
            trip.setBus(bus);
            trip.setDriver(driver);

            // Gán phụ xe nếu có
            if (assistantId != null && assistantId > 0) {
                Driver assistant = driverRepository.findById(assistantId)
                        .orElseThrow(() -> new RuntimeException("Không tìm thấy phụ xe"));
                trip.setAssistant(assistant);
            }

            // Gán tài xế phụ nếu có
            trip.getCoDrivers().clear();
            if (coDriverIds != null) {
                for (Long cdId : coDriverIds) {
                    if (cdId != null && cdId > 0) {
                        Driver cd = driverRepository.findById(cdId)
                                .orElseThrow(() -> new RuntimeException("Không tìm thấy tài xế phụ #" + cdId));
                        trip.getCoDrivers().add(cd);
                    }
                }
            }

            // Đặt trạng thái mặc định
            trip.setStatus(TripStatus.ACTIVE);
            trip.setExtraTrip(false);
            // Lỗi #28: @ModelAttribute bind mọi setter của Trip, nên một POST tự chế mang được số vé, mốc mở bán, mã vòng
            // dự báo. Chuyến mới của form chưa bán vé, chưa mở bán (changeStatusToActive đóng dấu khi null), không thuộc
            // vòng dự báo nào, không là chuyến tăng cường của chuyến nào — ghim lại như trạng thái ở trên.
            trip.setTicketsSold(0);
            trip.setSaleOpenedAt(null);
            trip.setForecastLoopId(null);
            trip.setForecastLoopHold(null); trip.setLoopByScan(null);
            trip.setOriginalTrip(null);

            // Lưu qua Service để kích hoạt Validate; lối form Tạo còn chặn giờ khởi hành đã qua (#28)
            String warning = tripService.createTripFromForm(trip);

            redirectAttributes.addFlashAttribute("success", "Tạo chuyến xe thành công!");
            if (warning != null) {
                redirectAttributes.addFlashAttribute("warning", warning);
            }
            return "redirect:/admin/trip-management/trips";

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Lỗi: " + e.getMessage());
            return "redirect:/admin/trip-management/trips/create";
        }
    }

    // ==================== SỬA & XÓA TRIP ====================

    /**
     * Hiển thị form sửa trip.
     *
     * Danh sách xe đưa vào dropdown được lọc qua
     * tripService.getAvailableBusesForTrip(id)
     * — CÙNG logic với form tạo trip (READY, không bận, chưa quá hạn/sắp đến hạn
     * bảo trì) — để Create và Edit nhất quán, không cho Admin chọn lại một xe mà
     * validateBusForTrip() sẽ từ chối khi submit.
     *
     * Xe ĐANG được gán cho chính chuyến này luôn được thêm vào danh sách (nếu
     * chưa có) để dropdown hiển thị đúng lựa chọn hiện tại, dù xe đó vừa rơi vào
     * trạng thái không hợp lệ sau khi trip đã được tạo (ví dụ vừa quá hạn bảo
     * trì) — Admin vẫn cần thấy xe nào đang được gán để chủ động đổi sang xe khác.
     */
    /**
     * Chính sách SỬA chuyến theo trạng thái — soi gương chính sách XOÁ đã viết
     * thành văn ở TripService.deleteTrip():1485-1507. Xem lỗi #18.
     *
     * Trước bản sửa này, updateTrip() không xét trạng thái ở bất kỳ đâu, nên
     * deleteTrip cấm XOÁ một chuyến COMPLETED (thao tác ồn ào, có xác nhận) trong
     * khi SỬA MỌI TRƯỜNG của chính chuyến đó (thao tác im lặng, không xác nhận,
     * không log) thì trót lọt và báo thành công. Cấm cái ồn ào, thả cái im lặng.
     *
     * Luật phát biểu bằng MỘT câu: chuyến sửa được cho tới khi xuất phát; sau khi
     * xuất phát nó là BẢN GHI, không còn là kế hoạch. Đó đúng là tập trạng thái
     * mà deleteTrip nêu tên, nên hai lối vào nay khớp nhau từng trạng thái một.
     *
     * DEPARTED cũng là thứ giữ bất biến ghép đôi của FSM (trip_lifecycle_fsm.md
     * §8.1): xe được đặt TRAVELING lúc vào DEPARTED phải chính là xe được trả
     * READY lúc vào COMPLETED, mà FSM không nhớ nó đã đánh dấu xe nào — nó đọc
     * lại trip.getBus() ở cả hai đầu. Khoá cả chuyến là điều kiện MẠNH HƠN "khoá
     * mỗi ô xe" của bản sửa #14, nên #14 được gộp vào đây thay vì giữ song song;
     * nó còn đóng thêm kẽ mà #14 không với tới: đổi TUYẾN của chuyến đang chạy
     * làm đổi luôn số km cộng vào odometer lúc hoàn thành (TripService:621-627).
     *
     * KHÔNG chặn CANCELLED: deleteTrip cũng cho xoá CANCELLED ("đã kết thúc vòng
     * đời"), nên code khớp chính sách từng dòng chứ không khớp đại khái.
     *
     * Việc này KHÔNG lấy mất năng lực nào, đã kiểm trước khi sửa:
     * - Hoàn thành một chuyến DEPARTED vẫn làm ở Bảng Điều Hành, một endpoint
     *   khác hẳn (POST /admin/dispatch/status). Query của bảng
     *   (findDispatchBoardTrips) KHÔNG có cận dưới thời gian, nên mọi chuyến
     *   DEPARTED dù cũ tới đâu vẫn hiện — đo ngày 2026-08-11: đủ 5/5, 0 chuyến
     *   bị bỏ sót.
     * - "Ghi nhận xe chạy trễ" vốn KHÔNG làm được: Trip chỉ có departureTime và
     *   arrivalTimeExpected, không có trường giờ đến thực tế. Sửa
     *   arrivalTimeExpected của chuyến đang chạy là sửa lại KẾ HOẠCH cho khớp
     *   thực tế, tức đúng thứ mục #18 đang cấm.
     *
     * @return câu từ chối, hoặc null nếu chuyến còn sửa được
     */
    private String editRefusalReason(Trip trip) {
        return switch (trip.getStatus()) {
            case DEPARTED -> "Chuyến #" + trip.getId() + " đang trên đường (DEPARTED). "
                    + "Không thể sửa chuyến đang vận hành — thông tin chuyến phải khớp với hành trình thực tế. "
                    + "Dùng Bảng Điều Hành để đánh dấu hoàn thành.";

            case COMPLETED -> "Chuyến #" + trip.getId() + " đã hoàn thành (COMPLETED). "
                    + "Dữ liệu lịch sử và báo cáo tài chính phải được giữ nguyên, không thể sửa.";

            // PENDING_APPROVAL, ACTIVE, CANCELLED: chuyến chưa lăn bánh hoặc đã bị
            // huỷ — sửa được. Switch cố ý KHÔNG có default: thêm một TripStatus mới
            // sẽ làm vỡ biên dịch, buộc người thêm phải quyết định, y như deleteTrip.
            case PENDING_APPROVAL, ACTIVE, CANCELLED -> null;
        };
    }

    @GetMapping("/trips/edit/{id}")
    public String showEditTripForm(@PathVariable Long id, Model model,
            RedirectAttributes redirectAttributes) {
        Trip trip = tripRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy chuyến"));

        // Không MỞ form cho chuyến mà mọi submit đều bị từ chối. Nút Sửa ở
        // trip-list.html đã ẩn cho hai trạng thái này; đây là chặn cho URL gõ tay.
        String refusal = editRefusalReason(trip);
        if (refusal != null) {
            redirectAttributes.addFlashAttribute("error", refusal);
            return "redirect:/admin/trip-management/trips";
        }

        List<Long> savedCoDriverIds = trip.getCoDrivers().stream()
                .map(Driver::getUserId)
                .toList();

        List<Bus> availableBuses = new java.util.ArrayList<>(tripService.getAvailableBusesForTrip(id));
        Bus currentBus = trip.getBus();
        if (currentBus != null && availableBuses.stream().noneMatch(b -> b.getId().equals(currentBus.getId()))) {
            availableBuses.add(currentBus);
        }

        model.addAttribute("trip", trip);
        model.addAttribute("savedCoDriverIds", savedCoDriverIds);
        model.addAttribute("routes", routeRepository.findAllWithStations());
        model.addAttribute("buses", availableBuses);
        // 🟣#3 (project_report.md, ruling 2026-12-18): ô người dùng hai danh sách đã lọc của màn Duyệt tay — tài xế
        // (trần 8h) cho Tài xế chính, Tài xế phụ; phụ xe (không trần giờ lái) cho Phụ xe, như bài học #13 — thay vì MỌI
        // hồ sơ, kể cả người bị khoá, hết bằng. Người ĐANG giữ vai được thêm lại vào ô của vai đó, như ô Xe ở trên.
        // Lọc theo giờ đã lưu của chuyến, như ô Xe; đổi giờ ở form thì bước lưu vẫn kiểm lại đủ luật.
        List<Driver> availableDrivers = tripService.getAvailableDriversForTrip(id);
        List<Driver> drivers = withAssigned(availableDrivers, java.util.Collections.singletonList(trip.getDriver()));
        model.addAttribute("drivers", drivers);
        model.addAttribute("assistants", withAssigned(tripService.getAvailableAssistantsForTrip(id),
                java.util.Collections.singletonList(trip.getAssistant())));
        // Vị trí (route pairs CT5b, CM-5 cách B): ai đang ở bến đi lên đầu, ai ở bến khác có ghi chú
        Map<Long, String> personNotes = tripService.personLocationNotes(trip);
        model.addAttribute("busNotes", tripService.busLocationNotes(trip));
        model.addAttribute("personNotes", personNotes);
        // Select trạng thái chỉ MỜI những đích mà FSM sẽ nhận (kèm chính trạng thái
        // hiện tại). Trước đây liệt kê đủ TripStatus.values() nên một chuyến ACTIVE
        // được mời cả COMPLETED/PENDING_APPROVAL rồi bị canTransition() từ chối
        // sau khi các trường khác đã lưu — lỗi #24. Lớp chặn thật nằm ở updateTrip().
        // Phase 9 (ĐV-3): chuyến đang bán đã có vé không hủy được, nên không mời CANCELLED (trừ khi chuyến đã ở
        // CANCELLED — đó là giá trị hiện tại của select).
        List<TripStatus> statuses = new java.util.ArrayList<>(tripService.allowedTransitionsFrom(trip.getStatus()));
        if (trip.getStatus() != TripStatus.CANCELLED && tripService.cancelRefusalReason(trip) != null) {
            statuses.remove(TripStatus.CANCELLED);
        }
        // Lỗi #51: chưa tới 30 phút trước giờ đi thì không mời DEPARTED, và ghi mốc chọn được. Xe chưa về từ chuyến trước
        // (#29) thì vẫn mời, kèm lý do: đổi sang xe khác ngay ở form này là xuất phát được.
        String departNote = null;
        if (statuses.contains(TripStatus.DEPARTED)) {
            departNote = tripService.departRefusalReason(id, currentBus != null ? currentBus.getId() : null,
                    trip.getDepartureTime());
            if (TripTimingRule.departRefusal(trip.getDepartureTime(), LocalDateTime.now()) != null) {
                statuses.remove(TripStatus.DEPARTED);
            }
        }
        model.addAttribute("departNote", departNote);
        // Lỗi #37, #38: lượt của vòng dự báo không đổi trạng thái từng lượt ở đây (duyệt / từ chối / hủy cả vòng ở chỗ
        // khác); chuyến bị ràng buộc giữ tuyến, giờ; vòng chờ duyệt giữ cả xe và kíp. Ô bị khoá hiện chỉ đọc, kèm lý do.
        String statusLock = null;
        for (TripStatus status : List.copyOf(statuses)) {
            String loopRefusal = tripService.loopStatusRefusalReason(trip, status);
            if (loopRefusal != null) {
                statuses.remove(status);
                statusLock = loopRefusal;
            }
        }
        model.addAttribute("statuses", statuses);
        model.addAttribute("statusLock", statusLock);
        model.addAttribute("routeTimeLock", tripService.routeTimeLockReason(trip));
        model.addAttribute("crewLock", tripService.crewLockReason(trip));

        // Ô tài xế phụ (JS): cùng danh sách tài xế, cộng những người đang là tài xế phụ của chuyến
        List<Map<String, Object>> driversForJs = withAssigned(availableDrivers, trip.getCoDrivers()).stream().map(d -> {
            Map<String, Object> map = new HashMap<>();
            map.put("userId", d.getUserId());
            map.put("fullName", d.getUser() != null ? d.getUser().getFullName() : "ID: " + d.getUserId());
            map.put("note", personNotes.get(d.getUserId())); // CT5b: ghi chú vị trí, null = ở bến đi
            return map;
        }).toList();

        // Đẩy danh sách rút gọn này sang View
        model.addAttribute("driversForJs", driversForJs);

        return "admin/trip-edit-form";
    }

    // ===== AFTER =====
    /**
     * Cập nhật trip.
     *
     * Tách biệt 2 luồng:
     * 1. Cập nhật thông tin chuyến (route, bus, driver, thời gian, giá...) qua
     * updateManualTrip(trip, before) — từ lỗi #37, #38 nó còn từ chối đổi tuyến, giờ của
     * chuyến đã có vé hay thuộc vòng dự báo, và đổi xe, kíp của vòng chờ duyệt.
     * 2. Chuyển trạng thái (nếu có thay đổi) qua updateTripStatus() để FSM được
     * thực thi.
     *
     * Thứ tự quan trọng: updateManualTrip() phải chạy TRƯỚC để lưu thông tin mới
     * xuống DB, sau đó updateTripStatus() re-fetch trip từ DB và apply FSM
     * transition trên trạng thái hiện tại.
     *
     * ⚠️ HAI BƯỚC LÀ HAI TRANSACTION (controller không @Transactional), nên nếu bước
     * 2 bị FSM từ chối thì bước 1 ĐÃ commit. Trước đây đúng thế xảy ra: chọn một
     * đích FSM cấm, các trường khác được ghi, màn hình lại báo "Không thể đổi trạng
     * thái" như thể chưa lưu gì (lỗi #24). Nay transition được HỎI TRƯỚC bằng
     * TripService.allowedTransitionsFrom() — cùng whitelist mà updateTripStatus()
     * sẽ kiểm — và từ chối ngay khi chưa ghi gì; select trạng thái ở form cũng chỉ
     * mời đúng danh sách đó (showEditTripForm). Vẫn giữ hai bước thay vì gộp vào
     * một method service mới, vì gộp là tái cấu trúc đường bán vé (§3 "minimize
     * changes to TripService") cho một lỗ mà pre-check đã đóng: sau pre-check,
     * updateTripStatus() không còn lý do nào để từ chối ngoài chuyến biến mất giữa
     * hai request.
     *
     * ⚠️ ĐỒNG BỘ BusStatus CHỈ CHẠY KHI TRẠNG THÁI ĐỔI. Khối ở cuối method gọi
     * updateTripStatus() dưới điều kiện {@code status != newStatus}, nên sửa một
     * chuyến mà KHÔNG đổi trạng thái sẽ không chạy đồng bộ BusStatus nào cả —
     * updateManualTrip() chỉ validate và save(), nó không đụng Bus.status.
     *
     * Câu trước đây ở chỗ này khẳng định ngược lại ("đảm bảo BusStatus
     * synchronization cũng chạy đúng trên bus mới nếu bus bị thay") — mô tả một
     * hành vi mà điều kiện bên dưới không cho xảy ra, và chính câu sai đó đã che
     * lỗi #14 khỏi các lần rà trước.
     *
     * Hệ quả của việc đồng bộ chỉ chạy khi trạng thái đổi nay đã VÔ HẠI, vì
     * editRefusalReason() chặn mọi thao tác sửa trên chuyến DEPARTED/COMPLETED —
     * tức trip.bus không thể đổi trong khoảng giữa hai đầu của cặp bất biến FSM.
     * Trạng thái chỉ còn đi tiếp qua Bảng Điều Hành (POST /admin/dispatch/status),
     * nơi duy nhất còn phơi ra transition, đúng như bản sửa #10 đã siết.
     */
    @PostMapping("/trips/update")
    public String updateTrip(@ModelAttribute Trip trip,
            @RequestParam Long routeId,
            @RequestParam Long busId,
            @RequestParam Long driverId,
            @RequestParam(required = false) Long assistantId,
            @RequestParam(required = false) List<Long> coDriverIds,
            RedirectAttributes redirectAttributes) {
        try {
            // Lấy trip cũ từ DB
            Trip existingTrip = tripRepository.findByIdWithDetails(trip.getId())
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy chuyến"));

            // Capture requested status TRƯỚC khi ghi đè existingTrip
            TripStatus newStatus = trip.getStatus();

            // RÀNG BUỘC: chuyến đã XUẤT PHÁT hoặc đã HOÀN THÀNH thì không sửa được
            // trường nào. Luật và toàn bộ lý do nằm ở editRefusalReason() — cùng một
            // chỗ với lối GET, để hai lối vào không thể trôi ra khác nhau.
            //
            // Đây là lớp CHẶN THẬT. Nút Sửa ẩn ở trip-list.html và form GET bị từ
            // chối chỉ là lớp KHÔNG-MỜI: chúng không cản được một POST tự chế, còn
            // dòng này thì có. Cùng phân vai với allow-list BOARD_ACTIONS của bản
            // sửa #10 — TripService không bị đụng tới.
            String refusal = editRefusalReason(existingTrip);
            if (refusal != null) {
                redirectAttributes.addFlashAttribute("error", refusal);
                return "redirect:/admin/trip-management/trips";
            }

            // RÀNG BUỘC: đích trạng thái phải hợp lệ theo FSM — kiểm Ở ĐÂY, TRƯỚC KHI
            // ghi bất cứ gì, vì hai bước bên dưới là hai transaction (lỗi #24). Đây là
            // lớp CHẶN THẬT cho một POST tự chế; select ở form Sửa là lớp KHÔNG-MỜI.
            // Luật vẫn là canTransition() của TripService — ở đây chỉ hỏi.
            if (newStatus != null && !tripService.allowedTransitionsFrom(existingTrip.getStatus()).contains(newStatus)) {
                redirectAttributes.addFlashAttribute("error", String.format(
                        "Không thể đổi trạng thái chuyến #%d từ [%s] sang [%s] — chưa có thay đổi nào được lưu. "
                                + "Các đích hợp lệ: %s.",
                        existingTrip.getId(), existingTrip.getStatus(), newStatus,
                        tripService.allowedTransitionsFrom(existingTrip.getStatus())));
                return "redirect:/admin/trip-management/trips/edit/" + trip.getId();
            }
            // Phase 9 (ĐV-3): cùng lý do — hủy một chuyến đang bán đã có vé bị từ chối ở bước 2, nên chặn TRƯỚC khi
            // bước 1 lưu các ô khác. Đây là lớp hỏi trước; lớp chặn thật (đếm vé dưới khoá) vẫn ở updateTripStatus().
            if (newStatus == TripStatus.CANCELLED && existingTrip.getStatus() != TripStatus.CANCELLED) {
                String cancelRefusal = tripService.cancelRefusalReason(existingTrip);
                if (cancelRefusal != null) {
                    redirectAttributes.addFlashAttribute("error", cancelRefusal + " Chưa có thay đổi nào được lưu.");
                    return "redirect:/admin/trip-management/trips/edit/" + trip.getId();
                }
            }
            // Lỗi #37: lượt của vòng dự báo không đổi trạng thái kiểu từng lượt ở form Sửa — cùng lý do, chặn trước bước 1.
            String loopStatusRefusal = tripService.loopStatusRefusalReason(existingTrip, newStatus);
            if (loopStatusRefusal != null) {
                redirectAttributes.addFlashAttribute("error", loopStatusRefusal + " Chưa có thay đổi nào được lưu.");
                return "redirect:/admin/trip-management/trips/edit/" + trip.getId();
            }
            // Lỗi #29, #51: Xuất phát khi xe chưa về, hay sớm hơn 30 phút, bị từ chối ở bước 2 — chặn trước bước 1. Hỏi
            // với xe và giờ đi của FORM, vì bước 1 sẽ lưu chúng; lớp chặn thật vẫn ở updateTripStatus().
            if (newStatus == TripStatus.DEPARTED) {
                String departRefusal = tripService.departRefusalReason(existingTrip.getId(), busId,
                        trip.getDepartureTime());
                if (departRefusal != null) {
                    redirectAttributes.addFlashAttribute("error", departRefusal + " Chưa có thay đổi nào được lưu.");
                    return "redirect:/admin/trip-management/trips/edit/" + trip.getId();
                }
            }

            // Lỗi #37, #38: chụp tuyến, giờ, xe, kíp TRƯỚC khi chép các ô của form vào entity — bước 1 so với bản này
            // để từ chối đổi tuyến, giờ của chuyến bị ràng buộc (và kíp của vòng chờ duyệt), dưới khoá, trước khi ghi.
            TripService.EditBaseline before = TripService.EditBaseline.of(existingTrip);

            // Cập nhật các trường thông tin (KHÔNG setStatus)
            Route route = routeRepository.findById(routeId).orElseThrow();
            Bus bus = busRepository.findById(busId).orElseThrow();
            Driver driver = driverRepository.findById(driverId).orElseThrow();

            existingTrip.setRoute(route);
            existingTrip.setBus(bus);
            existingTrip.setDriver(driver);
            existingTrip.setDepartureTime(trip.getDepartureTime());
            existingTrip.setArrivalTimeExpected(trip.getArrivalTimeExpected());
            existingTrip.setTotalSeats(trip.getTotalSeats());
            existingTrip.setPrice(trip.getPrice());
            // existingTrip.setStatus() KHÔNG được gọi ở đây — status chỉ thay đổi qua FSM
            // bên dưới

            // Cập nhật phụ xe
            if (assistantId != null && assistantId > 0) {
                Driver assistant = driverRepository.findById(assistantId).orElseThrow();
                existingTrip.setAssistant(assistant);
            } else {
                existingTrip.setAssistant(null);
            }

            // Cập nhật tài xế phụ
            existingTrip.getCoDrivers().clear();
            if (coDriverIds != null) {
                for (Long cdId : coDriverIds) {
                    if (cdId != null && cdId > 0) {
                        Driver cd = driverRepository.findById(cdId)
                                .orElseThrow(() -> new RuntimeException("Không tìm thấy tài xế phụ #" + cdId));
                        existingTrip.getCoDrivers().add(cd);
                    }
                }
            }

            // Bước 1: Lưu thông tin chuyến (status không đổi ở bước này)
            String warning = tripService.updateManualTrip(existingTrip, before);

            // Bước 2: Nếu admin muốn đổi trạng thái → delegate qua FSM
            // updateTripStatus() re-fetch trip từ DB, chạy canTransition(), đồng bộ
            // BusStatus
            if (existingTrip.getStatus() != newStatus) {
                tripService.updateTripStatus(existingTrip.getId(), newStatus);
            }

            redirectAttributes.addFlashAttribute("success", "Cập nhật chuyến xe thành công!");
            if (warning != null) {
                redirectAttributes.addFlashAttribute("warning", warning);
            }
            // Vừa đổi xe hay đổi người: chuyến nào của họ sau đó thiếu xe, thiếu người thì hỏi có đổi theo luôn không.
            redirectAttributes.addFlashAttribute("followUps",
                    tripFollowUpService.after(existingTrip.getId(), before));
            return "redirect:/admin/trip-management/trips";

        } catch (IllegalStateException e) {
            // FSM từ chối ở bước 2 — chỉ còn xảy ra khi trạng thái chuyến đổi giữa hai
            // request (pre-check ở trên đã lọc đích không hợp lệ). Bước 1 đã commit,
            // nên nói thẳng điều đó thay vì để người dùng tưởng chưa lưu gì (lỗi #24).
            redirectAttributes.addFlashAttribute("error",
                    "Thông tin chuyến ĐÃ được lưu, nhưng không đổi được trạng thái: " + e.getMessage());
            return "redirect:/admin/trip-management/trips/edit/" + trip.getId();
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Lỗi: " + e.getMessage());
            return "redirect:/admin/trip-management/trips/edit/" + trip.getId();
        }
    }

    /**
     * Nút "Đổi ngay" của hộp nhắc hiện sau khi lưu form Sửa. Mọi luật được hỏi lại trong TripFollowUpService.apply();
     * không còn đổi được thì chuyến đó giữ nguyên và hộp hiện lại kèm lý do. "Để sau" chỉ đóng dòng, không gọi vào đây.
     *
     * @param apply  mã của dòng vừa bấm
     * @param tokens mã của mọi dòng đang mở, để các dòng còn lại hiện tiếp sau khi trang tải lại
     */
    @PostMapping("/trips/follow-up")
    public String applyFollowUp(@RequestParam String apply,
            @RequestParam(required = false) List<String> tokens,
            RedirectAttributes redirectAttributes) {
        List<String> open = tokens != null ? tokens : List.of();
        try {
            TripFollowUpService.Applied applied = tripFollowUpService.apply(apply);
            redirectAttributes.addFlashAttribute("success", applied.message());
            if (applied.warning() != null) {
                redirectAttributes.addFlashAttribute("warning", applied.warning());
            }
            redirectAttributes.addFlashAttribute("followUps", tripFollowUpService.remaining(open, applied.next()));
        } catch (IllegalStateException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("error", "Chưa đổi được: " + e.getMessage());
            redirectAttributes.addFlashAttribute("followUps", stillOpen(open));
        }
        return "redirect:/admin/trip-management/trips";
    }

    private List<giang.com.BusManagement.dto.TripFollowUpDto> stillOpen(List<String> tokens) {
        try {
            return tripFollowUpService.refresh(tokens);
        } catch (IllegalArgumentException e) {
            return List.of(); // mã hỏng trong một POST tự chế
        }
    }

    /**
     * Hủy trip.
     * Delegate sang tripService.cancelTripOrLoop(): chuyến thường đi qua updateTripStatus() để FSM
     * canTransition() được thực thi; lượt của vòng dự báo hủy theo cả vòng (lỗi #37).
     * Các trạng thái hợp lệ để hủy: PENDING_APPROVAL, ACTIVE.
     * COMPLETED và CANCELLED là terminal states — FSM sẽ reject và ném
     * IllegalStateException.
     */
    @PostMapping("/trips/cancel/{id}")
    public String cancelTrip(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            List<Long> cancelled = tripService.cancelTripOrLoop(id);
            redirectAttributes.addFlashAttribute("success", cancelled.size() > 1
                    ? "Đã hủy cả vòng: chuyến " + legList(cancelled) + "."
                    : "Hủy chuyến thành công!");
        } catch (IllegalStateException e) {
            // FSM từ chối transition không hợp lệ (ví dụ: COMPLETED → CANCELLED)
            redirectAttributes.addFlashAttribute("error", "Không thể hủy: " + e.getMessage());
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Lỗi: " + e.getMessage());
        }
        return "redirect:/admin/trip-management/trips";
    }

    /**
     * Xóa mềm chuyến xe — toàn bộ kiểm tra nghiệp vụ nằm trong
     * TripService.deleteTrip(), gọi qua deleteTripOrLoop(): lượt của vòng dự báo xoá
     * theo cả vòng (lỗi #37).
     *
     * Các trường hợp lỗi được phân biệt rõ ràng:
     * IllegalStateException → Vi phạm quy tắc nghiệp vụ (chuyến đang chạy, đã bán
     * vé...)
     * EntityNotFoundException → Không tìm thấy chuyến trong DB
     * Exception → Lỗi hệ thống không mong đợi
     */
    @PostMapping("/trips/delete/{id}")
    public String deleteTrip(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            List<Long> deleted = tripService.deleteTripOrLoop(id);
            redirectAttributes.addFlashAttribute("success", deleted.size() > 1
                    ? "✅ Đã xóa cả vòng: chuyến " + legList(deleted) + "."
                    : "✅ Đã xóa chuyến xe #" + id + " thành công.");
        } catch (IllegalStateException e) {
            // Vi phạm ràng buộc nghiệp vụ → thông báo rõ ràng cho Admin
            redirectAttributes.addFlashAttribute("error", "⛔ Không thể xóa: " + e.getMessage());
        } catch (jakarta.persistence.EntityNotFoundException e) {
            redirectAttributes.addFlashAttribute("error", "❌ Không tìm thấy chuyến xe #" + id);
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "❌ Lỗi hệ thống: " + e.getMessage());
        }
        return "redirect:/admin/trip-management/trips";
    }

    /** "#51905, #51906" — các lượt vừa hủy / xoá cùng vòng, để câu báo nói rõ không chỉ một chuyến đổi. */
    private static String legList(List<Long> tripIds) {
        return tripIds.stream().map(tripId -> "#" + tripId).collect(java.util.stream.Collectors.joining(", "));
    }

    /**
     * 🟣#3: danh sách đã lọc của một vai, cộng (ở cuối) những người đang giữ vai đó mà danh sách không có — cùng lý do
     * ô Xe thêm lại xe đang gán: ô chọn phải hiện đúng lựa chọn hiện tại, kể cả khi người đó nay không còn hợp lệ
     * (vd bị khoá sau khi chuyến đã hủy), để Admin thấy và đổi người khác. So theo userId, như ô Xe so theo id.
     */
    private static List<Driver> withAssigned(List<Driver> available, java.util.Collection<Driver> assigned) {
        List<Driver> people = new java.util.ArrayList<>(available);
        for (Driver person : assigned) {
            if (person != null && people.stream().noneMatch(d -> d.getUserId().equals(person.getUserId()))) {
                people.add(person);
            }
        }
        return people;
    }
}