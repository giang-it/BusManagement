package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Bus;
import giang.com.BusManagement.domain.Driver;
import giang.com.BusManagement.domain.Trip;
import lombok.Getter;
import java.util.List;
import java.util.ArrayList;

/**
 * Kết quả của quá trình AI tự động phân công tài nguyên cho chuyến tăng cường.
 */
@Getter
public class AutoAssignResult {

    private final boolean success;
    private final Bus bus;
    private final Driver driver;
    private final Driver assistant; // Phụ xe - có thể null nếu không tìm được
    private final List<Driver> coDrivers; // Danh sách tài xế phụ
    private final String failureReason;
    /**
     * Lượt đi kèm của vòng (LD-12): chuyến chạy bằng cùng xe, cùng tài xế, đưa xe về hay đưa xe tới; bản chưa lưu,
     * đã qua cổng kiểm tra. null = phân công cho đúng một chuyến.
     */
    private final Trip companion;

    private AutoAssignResult(boolean success, Bus bus, Driver driver,
            Driver assistant, List<Driver> coDrivers, String failureReason, Trip companion) {
        this.success = success;
        this.bus = bus;
        this.driver = driver;
        this.assistant = assistant;
        this.coDrivers = coDrivers != null ? coDrivers : new ArrayList<>();
        this.failureReason = failureReason;
        this.companion = companion;
    }

    public static AutoAssignResult success(Bus bus, Driver driver, Driver assistant, List<Driver> coDrivers) {
        return new AutoAssignResult(true, bus, driver, assistant, coDrivers, null, null);
    }

    /** Cả vòng bằng một xe và một tài xế (LD-12): chuyến thêm và lượt đi kèm {@code companion}; không có phụ xe, như vòng dự báo. */
    public static AutoAssignResult loop(Bus bus, Driver driver, Trip companion) {
        return new AutoAssignResult(true, bus, driver, null, null, null, companion);
    }

    public static AutoAssignResult failure(String reason) {
        return new AutoAssignResult(false, null, null, null, null, reason, null);
    }
}