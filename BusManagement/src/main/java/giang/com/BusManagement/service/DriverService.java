package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Driver;
import giang.com.BusManagement.domain.Role;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.domain.User;
import giang.com.BusManagement.repository.DriverRepository;
import giang.com.BusManagement.repository.IncidentRepository;
import giang.com.BusManagement.repository.TripRepository;
import giang.com.BusManagement.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Quản lý hồ sơ tài xế (CRUD).
 *
 * Driver dùng @MapsId — khóa chính của Driver CHÍNH LÀ User.id, nên không thể
 * tồn tại Driver mà không có User. Service này tạo/xóa cả cặp User+Driver như
 * một đơn vị (giống cách DataInitializer.createDriver() đang làm), vì giao diện
 * quản lý tài xế xem đây là một hồ sơ duy nhất.
 */
@Service
@RequiredArgsConstructor
public class DriverService {

    private final DriverRepository driverRepository;
    private final UserRepository userRepository;
    private final TripRepository tripRepository;
    private final IncidentRepository incidentRepository;
    /** Giữ luật "username duy nhất" dùng chung cho mọi đường tạo/sửa tài khoản (lỗi #25). */
    private final AdminService adminService;

    /**
     * Các trạng thái khiến một tài xế được coi là "còn ràng buộc công việc".
     * Dùng đúng tập trạng thái mà TripService.isDriverBusyInWindow() đã định
     * nghĩa là "bận" — không định nghĩa lại khái niệm này ở tầng khác.
     */
    private static final List<TripStatus> BUSY_STATUSES = List.of(
            TripStatus.PENDING_APPROVAL, TripStatus.ACTIVE, TripStatus.DEPARTED);

    public List<Driver> findAllWithUser() {
        return driverRepository.findAllWithUser();
    }

    public Optional<Driver> findById(Long userId) {
        return driverRepository.findById(userId);
    }

    /**
     * Tạo mới hồ sơ tài xế: tạo User (role tự gán ROLE_DRIVER) rồi tạo Driver
     * trỏ vào User đó.
     *
     * Cả hai object phải chưa có khoá — tripwire cùng khuôn BusService.saveBus()
     * (lỗi #16), áp cho đường này vì lỗi #21: controller bind User và Driver bằng
     * @ModelAttribute không có @InitBinder, nên một POST tự chế mang id của một
     * user có sẵn sẽ khiến userRepository.save() thành MERGE. Đã tái hiện thật:
     * tài khoản admin duy nhất bị đổi username/mật khẩu, hạ xuống ROLE_DRIVER và
     * gắn thêm một driver row. (Với user đã là tài xế, Hibernate tự ném
     * NonUniqueObjectException ở bước persist Driver — nhưng đó là lưới tình cờ,
     * không phải luật, nên không dựa vào nó.)
     */
    @Transactional
    public void createDriver(User user, Driver driver) {
        if (user.getId() != null || driver.getUserId() != null) {
            throw new IllegalArgumentException(
                    "createDriver() chỉ dùng để tạo tài xế mới (id phải trống). Hồ sơ #"
                            + (user.getId() != null ? user.getId() : driver.getUserId())
                            + " đã tồn tại — muốn sửa thì dùng chức năng Sửa tài xế.");
        }
        normalizeUser(user);
        adminService.requireUsernameAvailable(user.getUsername(), null);
        requireHomeStation(driver); // trước mọi lần ghi: thiếu bến nhà thì không tạo cả tài khoản
        refuseLicenceOfAnotherDriver(driver.getLicenseNumber(), null);

        user.setRole(Role.ROLE_DRIVER);
        user.setStatus(Boolean.TRUE);
        User savedUser = userRepository.save(user);

        driver.setUser(savedUser);
        if (driver.getIsActive() == null) {
            driver.setIsActive(Boolean.TRUE);
        }
        driverRepository.save(driver);
    }

    /**
     * Cập nhật hồ sơ tài xế.
     *
     * @param rawPassword mật khẩu mới; để trống thì giữ nguyên mật khẩu cũ.
     */
    @Transactional
    public void updateDriver(Long userId, User formUser, Driver formDriver, String rawPassword) {
        Driver existing = driverRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy tài xế với ID: " + userId));

        normalizeUser(formUser);
        adminService.requireUsernameAvailable(formUser.getUsername(), userId);
        refuseLicenceOfAnotherDriver(formDriver.getLicenseNumber(), existing.getLicenseNumber());

        // RÀNG BUỘC: Không cho khóa tài xế đang còn chuyến dở dang.
        // Cùng nguyên tắc với BusService.updateBus() — chặn chuyển xe sang REPAIRING
        // khi xe còn được phân công cho chuyến chưa kết thúc.
        boolean isBeingDeactivated = Boolean.TRUE.equals(existing.getIsActive())
                && !Boolean.TRUE.equals(formDriver.getIsActive());
        if (isBeingDeactivated && tripRepository.existsTripForDriverWithStatusIn(userId, BUSY_STATUSES)) {
            throw new RuntimeException(
                    "Không thể khóa tài xế này vì đang được phân công cho chuyến xe chưa kết thúc "
                            + "(chờ duyệt / đang bán vé / đang trên đường). Hãy gỡ tài xế khỏi các chuyến đó trước!");
        }

        User user = existing.getUser();
        user.setUsername(formUser.getUsername());
        user.setFullName(formUser.getFullName());
        user.setEmail(formUser.getEmail());
        user.setPhone(formUser.getPhone());
        if (rawPassword != null && !rawPassword.isBlank()) {
            user.setPassword(rawPassword);
        }

        existing.setLicenseNumber(formDriver.getLicenseNumber());
        existing.setLicenseExpiryDate(formDriver.getLicenseExpiryDate());
        existing.setExperienceYears(formDriver.getExperienceYears());
        existing.setIsActive(Boolean.TRUE.equals(formDriver.getIsActive()));
        existing.setHomeStation(requireHomeStation(formDriver));

        userRepository.save(user);
        driverRepository.save(existing);
    }

    /**
     * Xóa hồ sơ tài xế.
     *
     * Chặn xóa cứng nếu tài xế đã từng tham gia bất kỳ chuyến nào, hoặc còn bản
     * ghi sự cố trỏ tới — giữ nguyên lịch sử vận hành, đúng nguyên tắc
     * BusService.deleteBus() đang áp dụng cho xe. Trường hợp đó Admin dùng chức
     * năng khóa (isActive=false) thay thế.
     *
     * Xóa qua userRepository: User.driver khai báo cascade=ALL nên Hibernate tự
     * xóa bản ghi Driver kèm theo. Nếu chỉ xóa Driver, User (ROLE_DRIVER) sẽ trở
     * thành bản ghi mồ côi không còn giao diện nào quản lý được.
     */
    @Transactional
    public void deleteDriver(Long userId) {
        Driver driver = driverRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy tài xế cần xóa với ID: " + userId));

        if (tripRepository.existsAnyTripForDriver(userId)) {
            throw new RuntimeException(
                    "Không thể xóa tài xế này vì đã có dữ liệu lịch sử vận hành (từng được phân công cho chuyến xe). "
                            + "Hãy khóa hồ sơ (bỏ tick 'Đang hoạt động') thay vì xóa cứng!");
        }

        // RÀNG BUỘC: Chặn xóa tài xế còn bản ghi sự cố trỏ tới — cùng lý do với
        // BusService.deleteBus(): foreign_key_checks=0 nên DB không chặn, xóa sẽ để
        // lại incidents.driver_id trỏ vào hồ sơ không còn tồn tại.
        // KHÁC với xe: Incident.driver là tùy chọn, nên Admin còn một lối thoát nhẹ
        // hơn là gỡ tài xế khỏi bản ghi sự cố thay vì phải xóa cả bản ghi đó.
        if (incidentRepository.existsByDriverUserId(userId)) {
            throw new RuntimeException(
                    "Không thể xóa tài xế này vì đang có bản ghi sự cố gắn với họ. "
                            + "Hãy gỡ tài xế khỏi các bản ghi sự cố đó (chọn 'Không xác định') hoặc xóa các bản ghi đó trước, "
                            + "hoặc khóa hồ sơ (bỏ tick 'Đang hoạt động') thay vì xóa cứng!");
        }

        userRepository.delete(driver.getUser());
    }

    /**
     * Email khai báo @Column(unique = true): để chuỗi rỗng sẽ khiến tài xế thứ
     * hai không có email vi phạm ràng buộc unique. Chuẩn hóa rỗng -> null.
     */
    private void normalizeUser(User user) {
        if (user.getEmail() != null && user.getEmail().isBlank()) {
            user.setEmail(null);
        }
        if (user.getPhone() != null && user.getPhone().isBlank()) {
            user.setPhone(null);
        }
    }

    /**
     * Bến nhà là bắt buộc (QĐ-23, CM-12 trong docs/development/route_pairs_decisions.md): tài xế
     * chưa chạy chuyến nào thì đứng ở bến nhà (LocationRule), và máy không chọn một người mà nó
     * không biết đang ở đâu. Form đã đánh dấu ô này required; kiểm lại ở đây vì form chỉ là hàng rào
     * phía client. Trả về chính bến đó để lối sửa chép thẳng; đặt ở cuối lớp để không xê dịch số
     * dòng mà các bài học đang trích.
     */
    private static giang.com.BusManagement.domain.Station requireHomeStation(Driver driver) {
        if (driver.getHomeStation() == null || driver.getHomeStation().getId() == null) {
            throw new IllegalArgumentException(
                    "Phải chọn bến nhà cho tài xế — nơi tài xế đứng khi chưa chạy chuyến nào!");
        }
        return driver.getHomeStation();
    }

    /**
     * Lỗi #52: số bằng lái không trùng tài xế khác (kể cả người đã khoá — bằng vẫn là của họ), khi tạo mới hay khi đổi số
     * bằng ({@code current} = số đang lưu).
     */
    private void refuseLicenceOfAnotherDriver(String licence, String current) {
        SameText.holderOf(licence, current, driverRepository.findAllWithUser(), Driver::getLicenseNumber)
                .ifPresent(other -> {
                    throw new IllegalArgumentException("Số bằng lái '" + other.getLicenseNumber() + "' đã là của "
                            + other.getUser().getFullName() + " (#" + other.getUserId() + "). Hãy kiểm tra lại số bằng!");
                });
    }
}
