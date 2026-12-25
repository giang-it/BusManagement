package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Bus;
import giang.com.BusManagement.domain.BusStatus;
import giang.com.BusManagement.domain.BusType;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.repository.BusRepository;
import giang.com.BusManagement.repository.BusTypeRepository;
import giang.com.BusManagement.repository.IncidentRepository;
import giang.com.BusManagement.repository.TripRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class BusService {

    private final BusRepository busRepository;
    private final BusTypeRepository busTypeRepository;
    private final TripRepository tripRepository;
    private final IncidentRepository incidentRepository;

    /**
     * Các trạng thái khiến một chuyến được coi là CHƯA KẾT THÚC, tức xe vẫn còn
     * ràng buộc với nó — đúng PHẦN BÙ của tập trạng thái cuối trong FSM (xem
     * TripService.canTransition) và đúng bằng DriverService.BUSY_STATUSES, guard
     * anh em chặn khóa tài xế còn chuyến dở dang.
     *
     * Gom thành hằng số vì trong updateBus() có HAI guard cùng hỏi câu này (trạng
     * thái REPAIRING của lỗi #15, và loại xe nhỏ hơn của mục Group C(d)); để hai
     * bản sao của cùng một tập trạng thái trong cùng một method là đúng thứ
     * DriverService đã ghi chú là không nên ("không định nghĩa lại khái niệm này ở
     * tầng khác").
     */
    private static final List<TripStatus> UNFINISHED_TRIP_STATUSES = List.of(
            TripStatus.PENDING_APPROVAL, TripStatus.ACTIVE, TripStatus.DEPARTED);

    public List<Bus> findAllWithBusType() {
        return busRepository.findAllWithBusType();
    }

    public Optional<Bus> findById(Long id) {
        return busRepository.findById(id);
    }

    public List<BusType> findAllBusTypes() {
        return busTypeRepository.findAll();
    }

    /**
     * TẠO MỚI một xe. CHỈ dùng cho việc tạo — cập nhật phải đi qua
     * {@link #updateBus(Long, Bus)}.
     *
     * Ba giá trị odometer được điền mặc định khi null, vì form tạo xe không bắt
     * buộc nhập chúng: một chiếc xe vừa nhập đội hợp lệ khi chưa có số km nào.
     * Mặc định đó CHỈ đúng ở đây — áp nó cho luồng sửa thì "ô để trống" biến
     * thành "đặt về 0", tức xoá mất số km trọn đời. Đó chính là lỗi #16 trong
     * docs/todo/current_bugs_found.md.
     */
    @Transactional
    public void saveBus(Bus bus) {
        // Tripwire: entity đã có id nghĩa là người gọi đang muốn CẬP NHẬT. Nếu để
        // lọt xuống dưới, JPA sẽ merge và ghi đè mọi cột của bản ghi cũ bằng nội
        // dung của form — kể cả các mặc định điền ở ngay bên dưới, tức lỗi #16 quay
        // lại — đồng thời đi vòng qua ràng buộc REPAIRING nay nằm trong updateBus().
        if (bus.getId() != null) {
            throw new IllegalArgumentException(
                    "saveBus() chỉ dùng để tạo xe mới. Cập nhật phải gọi updateBus(id, form).");
        }

        // Khởi tạo các giá trị Odometer an toàn tránh lỗi NullPointerException
        if (bus.getMaintenanceThreshold() == null) {
            bus.setMaintenanceThreshold(5000.0);
        }
        if (bus.getLastMaintenanceOdometer() == null) {
            bus.setLastMaintenanceOdometer(0.0);
        }
        if (bus.getOdometer() == null) {
            bus.setOdometer(0.0);
        }
        bus.clearPlannedMaintenance(); // CT7d, LD-5: chỉ Lịch thường lệ đặt các ngày này; POST tự chế không đặt được
        validate(bus);
        refusePlateOfAnotherBus(bus.getLicensePlate(), null);
        busRepository.save(bus);
    }

    /**
     * CẬP NHẬT một xe: chép từng field từ object của form sang bản ghi đã có
     * trong DB, thay vì lưu thẳng object rời.
     *
     * ====================================================================
     * VÌ SAO Ô SỐ ĐỂ TRỐNG NGHĨA LÀ "GIỮ NGUYÊN", KHÔNG PHẢI "ĐẶT VỀ 0"
     * ====================================================================
     * AdminBusController dựng một Bus MỚI từ form, nên field vắng mặt hoặc ô để
     * trống đều bind thành null. Trước đây null rơi vào nhánh mặc-định-lúc-tạo và
     * biến thành 0.0: chỉ cần xoá trắng ô "Odometer Hiện Tại" rồi bấm Lưu là mất
     * sạch số km trọn đời, kèm thông báo THÀNH CÔNG. Hậu quả không dừng ở con số
     * hiển thị — kmSinceLastMaintenance thành âm nên xe KHÔNG BAO GIỜ tới hạn bảo
     * trì nữa, và màn Đề Xuất Thay Xe (70% điểm theo odometer) xếp sai. Giá trị cũ
     * không còn ở đâu để khôi phục.
     *
     * Đây đúng khuôn IncidentService.updateIncident(): "form không gửi X, nên lưu
     * thẳng sẽ ghi đè X thành null". Muốn đặt odometer bằng 0 (xe mới tinh) thì
     * GÕ SỐ 0 — validate() cho phép 0, nên không lựa chọn nào bị mất.
     *
     * Chỉ BA Ô SỐ áp quy tắc này. Biển số / hãng / trạng thái vẫn chép nguyên như
     * form gửi: cả ba đều `required` nên form không bao giờ gửi rỗng, và chúng không
     * tham gia phép tính nào — mất một trong số đó là lỗi hiển thị thấy ngay. Loại
     * xe thì quyết định số chỗ, nên thiếu là bị validate() từ chối (lỗi #46), như
     * bến nhà. Giữ nguyên khuôn IncidentService.updateIncident(), nơi các FK bắt
     * buộc cũng được chép thẳng.
     */
    @Transactional
    public void updateBus(Long id, Bus form) {
        Bus existing = busRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy xe với ID: " + id));
        refusePlateOfAnotherBus(form.getLicensePlate(), existing.getLicensePlate());

        // RÀNG BUỘC 1A: Không cho chuyển xe sang REPAIRING khi xe còn chuyến CHƯA
        // KẾT THÚC — tức ĐÚNG PHẦN BÙ của tập trạng thái cuối trong FSM (xem
        // TripService.canTransition), đúng như current_functional_spec.md phát biểu,
        // và ĐÚNG BẰNG DriverService.BUSY_STATUSES (guard anh em chặn khóa tài xế
        // còn chuyến dở dang, vốn đã đủ ba trạng thái từ trước — nên hai câu thông
        // báo cũng dùng chung cách diễn đạt).
        //
        // DEPARTED từng bị BỎ SÓT, mà đó là ràng buộc MẠNH NHẤT: xe đang lăn bánh
        // thật. Hệ quả (lỗi #15): Admin đánh dấu REPAIRING giữa chuyến → báo THÀNH
        // CÔNG → rồi side-effect của COMPLETED (TripService:618, đúng và đã tài liệu
        // hoá) đặt lại READY mà không xét trạng thái cũ, XOÁ dấu bảo trì không một
        // dòng cảnh báo. Chặn ở đây làm đường xoá âm thầm đó biến mất hẳn: không còn
        // cách nào để xe ở REPAIRING trong lúc còn chuyến chưa kết thúc, nên cũng
        // không còn dấu nào để bị ghi đè.
        if (form.getStatus() == BusStatus.REPAIRING) {
            boolean hasUnfinishedTrips = tripRepository.existsByBusIdAndStatusIn(
                    id, UNFINISHED_TRIP_STATUSES);
            if (hasUnfinishedTrips) {
                throw new RuntimeException(
                        "Không thể chuyển trạng thái xe sang bảo trì vì xe đang được phân công cho chuyến xe chưa kết thúc (chờ duyệt / đang bán vé / đang trên đường). Hãy gỡ xe khỏi các chuyến đó trước: chuyến chưa xuất phát thì đổi sang xe khác ở form Sửa chuyến (lượt của vòng dự báo còn chờ duyệt thì Xóa cả vòng); chuyến đang trên đường thì bấm Hoàn thành ở Bảng Điều Hành.");
            }
        }

        // RÀNG BUỘC (Group C(d)): không cho HẠ sức chứa của xe xuống dưới số ghế mà
        // một chuyến CHƯA KẾT THÚC của nó đang mở bán.
        //
        // VÌ SAO CẦN: luật #22 ("ghế mở bán <= sức chứa xe") sống trong
        // validateBusForTrip(), nên nó chỉ được kiểm khi GÁN XE VÀO CHUYẾN. Đổi
        // LOẠI XE sau đó là một cửa sau đi vòng qua nó: form Sửa xe chép thẳng
        // busType, nên hạ một xe Ghế ngồi (50) xuống Limousine (22) làm mọi chuyến
        // đang mở của nó lập tức bán nhiều ghế hơn số chỗ thật, kèm thông báo
        // THÀNH CÔNG. Đo trên DB thật 2026-09-23: 4 xe (6, 7, 14, 15) đang bán
        // ĐÚNG BẰNG sức chứa, nên hạ một bậc là vỡ ngay.
        //
        // VÌ SAO SO VỚI SỨC CHỨA CŨ, KHÔNG CHỈ SO VỚI SỐ GHẾ ĐANG BÁN: xe 20 đã
        // vi phạm #22 SẴN từ trước bản vá đó (chuyến 6, DEPARTED, bán 40 ghế trên
        // xe 22 chỗ — dữ liệu lịch sử, đã chốt để nguyên). Nếu guard chỉ hỏi
        // "sức chứa mới < số ghế đang bán" thì MỌI lần lưu xe 20 đều bị từ chối,
        // kể cả khi không đổi loại xe — Admin không sửa nổi cả odometer của nó.
        // Đó đúng là cái bẫy mà #22 đã gài cho chuyến 8 và phải sửa tay. Nên luật
        // phát biểu là "KHÔNG ĐƯỢC LÀM TỆ HƠN": chỉ chặn khi loại mới NHỎ HƠN loại
        // đang có; giữ nguyên loại hoặc nâng lên loại lớn hơn thì luôn cho qua (và
        // nâng lên chính là đường Admin tự khắc phục một vi phạm tồn đọng).
        //
        // Xe chưa gán loại (null ở một trong hai phía) thì không có sức chứa để so
        // — bỏ qua thay vì đoán, đúng cách validateBusForTrip() bỏ qua luật #22 khi
        // xe chưa có loại. Đo cùng ngày: 0 xe không gán loại đang giữ chuyến mở.
        Integer newCapacity = form.getBusType() != null ? form.getBusType().getCapacity() : null;
        Integer oldCapacity = existing.getBusType() != null ? existing.getBusType().getCapacity() : null;
        if (newCapacity != null && oldCapacity != null && newCapacity < oldCapacity) {
            Integer maxOpenSeats = tripRepository.findMaxTotalSeatsForBus(id, UNFINISHED_TRIP_STATUSES);
            if (maxOpenSeats != null && newCapacity < maxOpenSeats) {
                throw new RuntimeException(String.format(
                        "Không thể đổi xe %s sang loại %s (%d chỗ) vì xe đang có chuyến chưa kết thúc mở bán tới %d ghế "
                                + "(chờ duyệt / đang bán vé / đang trên đường). Hãy giảm số ghế của các chuyến đó, "
                                + "hoặc chọn loại xe có sức chứa từ %d chỗ trở lên!",
                        existing.getLicensePlate(), form.getBusType().getTypeName(), newCapacity,
                        maxOpenSeats, maxOpenSeats));
            }
        }

        existing.setLicensePlate(form.getLicensePlate());
        existing.setBrand(form.getBrand());
        existing.setBusType(form.getBusType());
        existing.setStatus(form.getStatus());

        if (form.getOdometer() != null) {
            existing.setOdometer(form.getOdometer());
        }
        if (form.getLastMaintenanceOdometer() != null) {
            recordMaintenance(existing, form.getLastMaintenanceOdometer()); // CT7d: kèm xoá ngày bảo trì dự kiến
        }
        if (form.getMaintenanceThreshold() != null) {
            existing.setMaintenanceThreshold(form.getMaintenanceThreshold());
        }

        existing.setHomeStation(form.getHomeStation());
        validate(existing);
        busRepository.save(existing);
    }

    /**
     * Ràng buộc tính hợp lệ của ba con số bảo trì, dùng chung cho cả tạo lẫn sửa.
     *
     * Validate ở tầng service theo đúng tiền lệ RouteService.validateRoute() và
     * CostParameterService.validate() (lỗi #11): form chỉ là hàng rào phía client.
     * Ba ca dưới đây đều đã tái hiện được trên app thật — xem lỗi #16.
     *
     * - Số âm: odometer/km bảo trì âm không có nghĩa vật lý.
     * - odometer < lastMaintenanceOdometer: kmSinceLastMaintenance (Bus.java:42-46)
     *   thành ÂM, nên needsMaintenance()/isNearMaintenance() vĩnh viễn false — xe
     *   không bao giờ được đưa đi bảo trì nữa.
     * - maintenanceThreshold <= 0: needsMaintenance() là {@code km >= threshold},
     *   mà {@code 0 >= 0} luôn đúng ⇒ xe bị coi là QUÁ HẠN vĩnh viễn và bị
     *   validateBusForTrip() loại khỏi mọi chuyến. Ngay cả thao tác nghiệp vụ
     *   "vừa bảo trì xong" (đặt lastMaintenanceOdometer = odometer) cũng không gỡ
     *   được — chỉ sửa lại chính ô ngưỡng mới thoát.
     */
    private void validate(Bus bus) {
        if (bus.getOdometer() == null || bus.getOdometer() < 0) {
            throw new IllegalArgumentException("Odometer không được âm!");
        }
        if (bus.getLastMaintenanceOdometer() == null || bus.getLastMaintenanceOdometer() < 0) {
            throw new IllegalArgumentException("Km lần bảo trì cuối không được âm!");
        }
        if (bus.getOdometer() < bus.getLastMaintenanceOdometer()) {
            throw new IllegalArgumentException(String.format(
                    "Odometer (%.1f km) không được nhỏ hơn km lần bảo trì cuối (%.1f km)!",
                    bus.getOdometer(), bus.getLastMaintenanceOdometer()));
        }
        if (bus.getMaintenanceThreshold() == null || bus.getMaintenanceThreshold() <= 0) {
            throw new IllegalArgumentException("Ngưỡng cảnh báo bảo trì phải lớn hơn 0 km!");
        }
        requireBusType(bus);
        requireHomeStation(bus);
    }

    @Transactional
    public void deleteBus(Long id) {
        Bus bus = busRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy xe cần xóa với ID: " + id));

        // RÀNG BUỘC 1A: Chặn xóa tuyệt đối xe đã nằm trong hệ thống chuyến đi để giữ
        // lịch sử giao dịch/vé
        boolean hasAnyTrip = tripRepository.existsByBusId(id);
        if (hasAnyTrip) {
            throw new RuntimeException(
                    "Không thể xóa xe này vì xe đã có dữ liệu lịch sử vận hành hoặc phân công. Hãy đổi trạng thái sang bảo trì thay vì xóa cứng!");
        }

        // RÀNG BUỘC: Chặn xóa xe còn bản ghi sự cố trỏ tới nó — cùng nguyên tắc giữ
        // lịch sử vận hành với ràng buộc chuyến ở trên.
        // Kiểm tra ở tầng service là bắt buộc, KHÔNG thể dựa vào FK: JDBC URL đặt
        // sessionVariables=foreign_key_checks=0 nên MySQL không chặn, xóa sẽ âm thầm
        // để lại incidents.bus_id trỏ vào xe không còn tồn tại — trong khi Incident
        // khai báo bus là optional=false/nullable=false.
        // Incident.bus BẮT BUỘC nên Admin không thể gỡ liên kết; lối thoát duy nhất
        // là xóa bản ghi sự cố trước (Incident cho xóa tự do, không guard).
        if (incidentRepository.existsByBusId(id)) {
            throw new RuntimeException(
                    "Không thể xóa xe này vì đang có bản ghi sự cố gắn với nó. Hãy xóa các bản ghi sự cố của xe ở màn hình Quản Lý Sự Cố trước, hoặc đổi trạng thái xe sang bảo trì thay vì xóa cứng!");
        }

        busRepository.delete(bus);
    }

    /**
     * Bến nhà là bắt buộc (QĐ-23, CM-12 trong docs/development/route_pairs_decisions.md): xe chưa
     * chạy chuyến nào thì đứng ở bến nhà (LocationRule), và máy không chọn một xe mà nó không biết
     * đang ở đâu. Form đã đánh dấu ô này required; kiểm lại ở đây vì form chỉ là hàng rào phía
     * client (cùng lý do validate()). Gọi từ cuối validate() nên áp cho cả tạo lẫn sửa; đặt ở cuối
     * lớp để không xê dịch số dòng mà các bài học đang trích.
     */
    private static void requireHomeStation(Bus bus) {
        if (bus.getHomeStation() == null || bus.getHomeStation().getId() == null) {
            throw new IllegalArgumentException("Phải chọn bến nhà cho xe — nơi xe đứng khi chưa chạy chuyến nào!");
        }
    }

    /**
     * Route pairs CT7d (CM-25 cách M1): Admin ghi nhận một lần bảo trì bằng cách đặt km lần bảo trì cuối lên
     * (thường = odometer). Khi số đó TĂNG, xe vừa được bảo trì thật, nên ngày bảo trì dự kiến mà Lịch thường
     * lệ đã đặt (Bus.plannedMaintenanceDate) không còn cần: xoá đi, để km tính từ lần bảo trì thật. Số không
     * đổi hay giảm (sửa lỗi gõ) thì giữ ngày dự kiến. Đặt ở cuối lớp để không xê dịch số dòng bài học trích.
     *
     * Từ lịch 45 ngày (LD-5) xe có nhiều ngày dự kiến, và các chuyến sau mỗi ngày đã được xếp với km tính lại từ 0.
     * Nên chỉ bỏ ngày gần nhất khi bỏ được: km còn lại cộng các chuyến đã xếp tới ngày bảo trì kế tiếp vẫn dưới mốc
     * 90%. Không thì giữ — ví dụ xe vừa bảo trì hôm nay, ngày dự kiến là 14 ngày nữa, sau đó còn 4.000 km đã xếp: bỏ
     * ngày đó thì xe chạy quá hạn mà lịch không hay biết.
     */
    private void recordMaintenance(Bus bus, Double lastMaintenanceOdometer) {
        Double before = bus.getLastMaintenanceOdometer();
        bus.setLastMaintenanceOdometer(lastMaintenanceOdometer);
        if (before != null && lastMaintenanceOdometer <= before) {
            return;
        }
        java.time.LocalDate today = java.time.LocalDate.now();
        bus.dropPlannedMaintenanceThrough(today);
        java.time.LocalDate nearest = bus.getPlannedMaintenanceDate();
        if (nearest == null) {
            return;
        }
        java.time.LocalDate following = bus.allPlannedMaintenanceDays().higher(nearest);
        double scheduledKm = tripRepository.sumCommittedKmOfBus(bus, UNFINISHED_TRIP_STATUSES, null,
                following != null ? following.atStartOfDay() : null);
        if (!bus.reachesNearMaintenance(bus.getKmSinceLastMaintenance() + scheduledKm)) {
            bus.dropPlannedMaintenanceThrough(nearest);
        }
    }

    /**
     * Route pairs CT8a (CM-23 cách V4, vận hành mô phỏng): ngày bảo trì dự kiến đã qua, xe đứng ở bến nhà cả ngày
     * đó như lịch đã xếp — ghi nhận lần bảo trì đúng như Admin làm ở form xe (km lần bảo trì cuối = odometer), và
     * bỏ ngày dự kiến cả khi xe chưa chạy thêm km nào (ngày đó đã dùng). Chỉ job đêm gọi, khi bật mô phỏng. Xe có
     * nhiều ngày dự kiến (LD-5) thì chỉ bỏ tới {@code day}; các ngày sau đó còn nguyên.
     */
    @org.springframework.transaction.annotation.Transactional
    public void recordPlannedService(Bus bus, java.time.LocalDate day) {
        bus.setLastMaintenanceOdometer(bus.getOdometer() != null ? bus.getOdometer() : 0.0);
        bus.dropPlannedMaintenanceThrough(day);
        busRepository.save(bus);
    }

    /**
     * Loại xe là bắt buộc (lỗi #46): loại xe quyết định số chỗ, mà số ghế mở bán, luật #22 và dự báo đều tính từ đó;
     * xe không có loại thì luật #22 phải bỏ qua. Form đã đánh dấu required; kiểm lại ở đây cùng lý do với bến nhà.
     */
    private static void requireBusType(Bus bus) {
        if (bus.getBusType() == null || bus.getBusType().getId() == null) {
            throw new IllegalArgumentException("Phải chọn loại xe — số chỗ của xe được tính theo loại!");
        }
    }

    /** Lỗi #52: biển số không trùng xe khác, khi tạo mới hay khi đổi biển số ({@code current} = biển số đang lưu). */
    private void refusePlateOfAnotherBus(String plate, String current) {
        SameText.holderOf(plate, current, busRepository.findAll(), Bus::getLicensePlate).ifPresent(other -> {
            throw new IllegalArgumentException("Biển số '" + other.getLicensePlate() + "' đã là của xe #" + other.getId()
                    + ". Hãy kiểm tra lại biển số!");
        });
    }
}
