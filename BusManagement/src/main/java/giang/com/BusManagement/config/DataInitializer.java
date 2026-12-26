package giang.com.BusManagement.config;

import giang.com.BusManagement.domain.*;
import giang.com.BusManagement.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Seed dữ liệu mẫu cho môi trường demo/thử nghiệm.
 *
 * CHỈ chạy khi profile "demo" được kích hoạt (@Profile("demo")).
 * Lý do: run() gọi deleteAll() trên TOÀN BỘ bảng trước khi seed lại — nếu bean
 * này chạy ở profile mặc định (persist), mọi dữ liệu lịch sử tích lũy được sẽ
 * bị xóa sạch mỗi lần khởi động app, khiến các module phân tích/dự báo (xem
 * docs/development/THESIS_ROADMAP.md, Phase 5-7) mất nền dữ liệu mà KHÔNG hề
 * báo lỗi — chỉ âm thầm chạy trên DB rỗng.
 *
 * Chạy demo: ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
 */
@Component
@Profile("demo")
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final BusTypeRepository busTypeRepository;
    private final BusRepository busRepository;
    private final StationRepository stationRepository;
    private final RouteRepository routeRepository;
    private final UserRepository userRepository;
    private final DriverRepository driverRepository;
    private final TripRepository tripRepository;
    private final RouteStationRepository routeStationRepository;

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        // Xóa dữ liệu cũ để đảm bảo test case sạch
        tripRepository.deleteAll();
        driverRepository.deleteAll();
        userRepository.deleteAll();
        busRepository.deleteAll();
        busTypeRepository.deleteAll();
        routeStationRepository.deleteAll();
        routeRepository.deleteAll();
        stationRepository.deleteAll();

        System.out.println("🧪 [Demo Setup] Đang khởi tạo dữ liệu test...");

        // =====================================================================
        // 1. LOẠI XE
        // =====================================================================
        BusType limousine = createBusType("Limousine", 22);
        BusType giuongNam = createBusType("Giường nằm", 40);
        BusType gheNgoi = createBusType("Ghế ngồi", 50);

        // =====================================================================
        // 2. ADMIN
        // =====================================================================
        createUser("admin", "Admin Hệ Thống", Role.ROLE_ADMIN);

        // =====================================================================
        // 3. TÀI XẾ — Cùng tên người với DB thật sau đợt dọn dữ liệu thử
        //    (docs/development/data_cleanup/a4_data_cleanup.md). Giờ lái chỉ đến từ chuyến, không có giờ giả.
        // =====================================================================

        // Nhóm A: Tài xế đang hoạt động
        Driver txRanh1 = createDriver("tx_ranh1", "Adam Baker", "B2-024", 5);
        Driver txRanh2 = createDriver("tx_ranh2", "Brian Cole", "B2-002", 8);
        Driver txRanh3 = createDriver("tx_ranh3", "Charles Dean", "B2-003", 3);
        Driver txRanh4 = createDriver("tx_ranh4", "Daniel Evans", "B2-004", 6);
        Driver txRanh5 = createDriver("tx_ranh5", "Edward Foster", "B2-005", 10);
        Driver txRanh6 = createDriver("tx_ranh6", "Frank Gibson", "B2-006", 4);
        Driver txRanh7 = createDriver("tx_ranh7", "Grace Harris", "B2-007", 7);
        Driver txRanh8 = createDriver("tx_ranh8", "Henry Irving", "B2-008", 2);
        Driver txRanh9 = createDriver("tx_ranh9", "Ian Jackson", "B2-009", 7);
        Driver txRanh10 = createDriver("tx_ranh10", "Jack Kelly", "B2-010", 5);
        Driver txRanh11 = createDriver("tx_ranh11", "Kevin Lambert", "B2-011", 7);
        Driver txRanh12 = createDriver("tx_ranh12", "Liam Mason", "B2-012", 5);
        Driver txRanh13 = createDriver("tx_ranh13", "Martha Nolan", "B2-013", 7);
        Driver txRanh14 = createDriver("tx_ranh14", "Nathan Owens", "B2-014", 4);
        Driver txRanh15 = createDriver("tx_ranh15", "Oliver Parker", "B2-015", 7);
        Driver txRanh16 = createDriver("tx_ranh16", "Peter Quinn", "B2-016", 0);
        Driver txRanh17 = createDriver("tx_ranh17", "Robert Russell", "B2-017", 0);
        Driver txRanh18 = createDriver("tx_ranh18", "Samuel Turner", "B2-018", 0);
        Driver txRanh19 = createDriver("tx_ranh19", "Thomas Underwood", "B2-019", 0);
        Driver txRanh20 = createDriver("tx_ranh20", "Victoria Vance", "B2-020", 0);
        Driver txDaLai4h = createDriver("tx_4h", "William Webb", "B2-031", 5);
        Driver txDaLai6h = createDriver("tx_6h", "Aaron York", "B2-032", 5);
        Driver txDaLai7h = createDriver("tx_7h", "Benjamin Shaw", "B2-033", 5);
        Driver txDaLai1h = createDriver("tx_1h", "Calvin Price", "B2-001", 5);
        Driver txDaLai2h = createDriver("tx_2h", "David Miller", "B2-034", 5);
        Driver txDaLai3h = createDriver("tx_3h", "Erica Palmer", "B2-035", 5);
        Driver txDaLai5h = createDriver("tx_5h", "Felix Morgan", "B2-036", 5);
        Driver txDaLai8h = createDriver("tx_8h", "Gordon Hayes", "B2-037", 5);
        Driver txSatNguong = createDriver("tx_sat8h", "Harold Fisher", "B2-038", 12);
        Driver txQua8h_1 = createDriver("tx_qua8h_1", "Isaac Porter", "B2-021", 5);
        Driver txQua8h_2 = createDriver("tx_qua8h_2", "Jason Reed", "B2-022", 5);
        Driver txQua8h_3 = createDriver("tx_qua8h_3", "Alex John", "B2-023", 5);

        // Nhóm B: Tài xế bị khóa — máy tuyệt đối không gán
        Driver txBiKhoa = createDriver("tx_khoa", "Kenneth Wood", "B2-030", 10);
        txBiKhoa.setIsActive(false);
        driverRepository.save(txBiKhoa);

        // Nhóm C: Tài xế bằng lái sắp hết hạn (còn 1 ngày) — máy cảnh báo
        Driver txHetHanBL = createDriver("tx_hethan", "Leonard Stone", "B2-040", 8);
        txHetHanBL.setLicenseExpiryDate(java.time.LocalDate.now().plusDays(1));
        driverRepository.save(txHetHanBL);

        // Nhóm D: Tài xế bằng lái ĐÃ hết hạn — máy phải loại hoàn toàn
        Driver txHetHanHoanToan = createDriver("tx_expired", "Michael Grant", "B2-041", 6);
        txHetHanHoanToan.setLicenseExpiryDate(java.time.LocalDate.now().minusDays(5));
        driverRepository.save(txHetHanHoanToan);

        // Nhóm E: Tài xế mới tinh (0 kinh nghiệm)
        Driver txMoiTinh = createDriver("tx_moi", "Nora Bennett", "B2-050", 0);

        // =====================================================================
        // 4. XE KHÁCH — Tình trạng của từng xe ghi ở chú thích, không ghi vào biển số hay hãng xe
        // =====================================================================

        // Xe sẵn sàng, odo thấp → máy ưu tiên
        Bus xeSanSang1 = createBus("29A-001.01", "Thaco", limousine, BusStatus.READY, 500.0);
        Bus xeSanSang2 = createBus("29A-001.02", "Thaco", limousine, BusStatus.READY, 800.0);
        Bus xeSanSang3 = createBus("29A-001.03", "Thaco", giuongNam, BusStatus.READY, 600.0);
        Bus xeSanSang4 = createBus("29A-001.04", "Thaco", giuongNam, BusStatus.READY, 700.0);
        Bus xeSanSang5 = createBus("29A-001.05", "Thaco", gheNgoi, BusStatus.READY, 300.0);
        Bus xeSanSang6 = createBus("29A-001.06", "Thaco", gheNgoi, BusStatus.READY, 30.0);
        Bus xeSanSang7 = createBus("29A-001.07", "Thaco", gheNgoi, BusStatus.READY, 40.0);
        Bus xeSanSang8 = createBus("29A-001.08", "Thaco", gheNgoi, BusStatus.READY, 50.0);
        Bus xeSanSang9 = createBus("29A-001.09", "Thaco", gheNgoi, BusStatus.READY, 60.0);
        Bus xeSanSang10 = createBus("29A-001.10", "Thaco", limousine, BusStatus.READY, 70.0);
        Bus xeSanSang11 = createBus("29A-001.11", "Thaco", limousine, BusStatus.READY, 80.0);
        Bus xeSanSang12 = createBus("29A-001.12", "Thaco", limousine, BusStatus.READY, 90.0);
        Bus xeSanSang13 = createBus("29A-001.13", "Thaco", limousine, BusStatus.READY, 100.0);
        Bus xeSanSang14 = createBus("29A-001.14", "Thaco", giuongNam, BusStatus.READY, 110.0);
        Bus xeSanSang15 = createBus("29A-001.15", "Thaco", giuongNam, BusStatus.READY, 120.0);

        // Xe sát ngưỡng bảo trì (4995km / 5000km) → Đi thêm > 5km là quá ngưỡng
        Bus xeSatBaoTri = createBus("51B-001.16", "Thaco", limousine, BusStatus.READY, 4995.0);

        // Xe đã quá ngưỡng bảo trì (6000km / 5000km) → máy không chọn
        Bus xeQuaBaoTri = createBus("51B-001.17", "Thaco", giuongNam, BusStatus.READY, 6000.0);

        // Xe đang sửa chữa → máy phải né
        Bus xeDangSua = createBus("51B-001.18", "Thaco", giuongNam, BusStatus.REPAIRING, 1000.0);

        // Xe đang trên đường → máy không gán cho chuyến trùng giờ
        Bus xeDangChay = createBus("51B-001.19", "Thaco", giuongNam, BusStatus.TRAVELING, 2000.0);

        // Xe mới tinh (Odo 0)
        Bus xeMoiTinh = createBus("51B-001.20", "Thaco", limousine, BusStatus.READY, 0.0);

        // =====================================================================
        // 5. TRẠM & TUYẾN ĐƯỜNG
        // =====================================================================
        Station hn = createStation("Bến xe Mỹ Đình", "Hà Nội");
        Station hp = createStation("Bến xe Niệm Nghĩa", "Hải Phòng");
        Station sg = createStation("Bến xe Miền Đông", "Sài Gòn");
        Station dl = createStation("Bến xe Đà Lạt", "Đà Lạt");
        Station dn = createStation("Bến xe Đà Nẵng", "Đà Nẵng");
        Station hue = createStation("Bến xe Huế", "Huế");
        Station ct = createStation("Bến xe Cần Thơ", "Cần Thơ");
        Station vt = createStation("Bến xe Vũng Tàu", "Vũng Tàu");

        // Hướng dòng khách dịp lễ theo QĐ-8 (docs/development/forecast_decisions.md):
        // rời / về Hà Nội, TP.HCM; null = không theo chiều (hai đầu tuyến tương đương).

        // Tuyến ngắn (2h) — Limousine: Mỹ Đình -> Niệm Nghĩa
        Route tuyenHN_HP = createRoute(hn, hp, 120.0, 120, limousine, HolidayFlow.LEAVING_HUB);

        // Tuyến trung bình (6h) — Giường nằm: Miền Đông -> Đà Lạt
        Route tuyenSG_DL = createRoute(sg, dl, 300.0, 360, giuongNam, HolidayFlow.LEAVING_HUB);

        // Tuyến ngắn (2h) — Giường nằm: Đà Nẵng -> Huế
        Route tuyenDN_Hue = createRoute(dn, hue, 100.0, 120, giuongNam, null);

        // Tuyến cao tốc ngắn (1.5h): Niệm Nghĩa -> Mỹ Đình
        Route tuyenHP_HN = createRoute(hp, hn, 120.0, 90, giuongNam, HolidayFlow.TOWARD_HUB);

        // Tuyến miền Tây (3.5h) — Ghế ngồi: Cần Thơ -> Miền Đông
        Route tuyenCT_SG = createRoute(ct, sg, 180.0, 210, gheNgoi, HolidayFlow.TOWARD_HUB);

        // Tuyến siêu dài (30h) — Giường nằm: Mỹ Đình -> Miền Đông (hai đầu đều là TP lớn)
        Route tuyenHN_SG = createRoute(hn, sg, 1700.0, 1800, giuongNam, null);

        // Ba cặp hai chiều quanh Miền Đông — phạm vi của bộ sinh lịch sử (QĐ-19, QĐ-20 trong
        // docs/development/route_pairs_decisions.md). Hai chiều của một cặp cùng km, cùng thời gian,
        // cùng loại xe gợi ý; hướng dòng khách đảo nhau. Cùng thứ tự tạo với DB thật (tuyến 10–13).
        createRoute(sg, vt, 100.0, 120, limousine, HolidayFlow.LEAVING_HUB);
        createRoute(vt, sg, 100.0, 120, limousine, HolidayFlow.TOWARD_HUB);
        createRoute(dl, sg, 300.0, 360, giuongNam, HolidayFlow.TOWARD_HUB);
        createRoute(sg, ct, 180.0, 210, gheNgoi, HolidayFlow.LEAVING_HUB);

        // =====================================================================
        // 6. CÁC CHUYẾN XE — TẤT CẢ STATUS = ACTIVE
        // =====================================================================

        // ------------------------------------------------------------------
        // TRIP 1: Tăng cường tự động — Chuyến gần đầy ghế (37/40 = 92.5%)
        // → máy sẽ tự tạo chuyến tăng cường sau 10 giây (khởi hành sau 80h để qua gate
        // 72h)
        // ------------------------------------------------------------------
        createTrip(tuyenHN_HP, xeSanSang1, txRanh1, txRanh2, 40, 37, "250000", TripStatus.ACTIVE, 80);

        // ------------------------------------------------------------------
        // TRIP 2: Tăng cường tự động — Chuyến sắp đầy (21/22 = 95.5%)
        // → máy sẽ tạo thêm chuyến extra (khởi hành sau 85h)
        // ------------------------------------------------------------------
        // CT-SG: 21/22 ghế (95.5%) → cần tăng cường
        // → dùng xeMoiTinh (Limousine) + txMoiTinh + txRanh3
        createTrip(tuyenCT_SG, xeMoiTinh, txMoiTinh, txRanh3, 22, 21, "200000", TripStatus.ACTIVE, 85);

        // SG-DL #1: 29/30 ghế (96.7%) → cần tăng cường
        // → dùng xeSanSang2 (Limousine) + txRanh4 + txRanh5, khởi hành sau 90h
        createTrip(tuyenSG_DL, xeSanSang7, txRanh4, txRanh5, 30, 29, "20000", TripStatus.ACTIVE, 90);

        // ------------------------------------------------------------------
        // TRIP 3: Chuyến vừa đủ — Không cần tăng cường (20/40 = 50%)
        // → máy sẽ bỏ qua chuyến này
        // → Dùng xe và tài xế KHÁC để tránh xung đột với SG-DL #1
        // ------------------------------------------------------------------
        // SG-DL #2: 20/40 ghế (50%) → không cần tăng cường
        // → dùng xeExtraL1 (Limousine, khởi hành +8h — không trùng với SG-DL #1 ở +90h)
        createTrip(tuyenSG_DL, xeSanSang2, txRanh6, txRanh7, 40, 20, "300000", TripStatus.ACTIVE, 8);
        // SG-DL #3 (test không có phụ xe): dùng xeExtraL2, khởi hành lúc now (50% ghế)
        createTrip(tuyenSG_DL, xeSanSang3, txDaLai1h, null, 40, 20, "300000", TripStatus.ACTIVE, 0);
        // Bến nhà (QĐ-23, CT5a): mọi xe, tài xế mẫu xuất phát từ Miền Đông như DB thật. Entity đang được
        // quản lý trong transaction của run() nên đặt field là đủ, không cần save lại.
        busRepository.findAll().forEach(b -> b.setHomeStation(sg));
        driverRepository.findAll().forEach(d -> d.setHomeStation(sg));
    }

    // =====================================================================
    // CÁC HÀM TRỢ GIÚP (HELPER)
    // =====================================================================

    /**
     * Tạo Route và đồng thời seed 2 bản ghi RouteStation (stopOrder=1 cho điểm
     * đi, stopOrder=2 cho điểm đến), gắn Route vào hệ thống Station thật.
     * KHÔNG còn nhận String tự do — đây là điểm hợp nhất 2 luồng dữ liệu.
     */
    private Route createRoute(Station from, Station to, double dist, int duration, BusType type,
            HolidayFlow holidayFlow) {
        Route r = new Route();
        r.setDistanceKm(dist);
        r.setEstimatedDuration(duration);
        r.setSuitableBusType(type);
        r.setHolidayFlow(holidayFlow);
        r = routeRepository.save(r);

        linkRouteStation(r, from, 1);
        linkRouteStation(r, to, 2);

        return r;
    }

    /**
     * Helper tạo 1 bản ghi RouteStation nối Route với Station tại vị trí
     * stopOrder cho trước. Dùng @EmbeddedId RouteStationId + @MapsId nên chỉ
     * cần set route/station, id sẽ được Hibernate tự ánh xạ.
     */
    private RouteStation linkRouteStation(Route route, Station station, int stopOrder) {
        RouteStation rs = new RouteStation();

        // 1. BẮT BUỘC: Khởi tạo đối tượng khóa tổ hợp Id
        RouteStationId id = new RouteStationId();
        id.setRouteId(route.getId());
        id.setStationId(station.getId());

        // 2. Gán đối tượng khóa này vào RouteStation
        rs.setId(id);

        // 3. Thiết lập các mối quan hệ và thuộc tính khác như bình thường
        rs.setRoute(route);
        rs.setStation(station);
        rs.setStopOrder(stopOrder);

        return routeStationRepository.save(rs);
    }

    private BusType createBusType(String name, int cap) {
        BusType bt = new BusType();
        bt.setTypeName(name);
        bt.setCapacity(cap);
        return busTypeRepository.save(bt);
    }

    private User createUser(String user, String name, Role role) {
        User u = new User();
        u.setUsername(user);
        u.setPassword("123456");
        u.setFullName(name);
        u.setRole(role);
        return userRepository.save(u);
    }

    private Driver createDriver(String user, String name, String license, int exp) {
        User u = createUser(user, name, Role.ROLE_DRIVER);
        Driver d = new Driver();
        d.setUser(u);
        d.setLicenseNumber(license);
        d.setExperienceYears(exp);
        d.setTotalDrivingHours24h(0.0);
        d.setIsActive(true);
        d.setLicenseExpiryDate(java.time.LocalDate.now().plusYears(1)); // Bằng lái còn hạn 1 năm
        return driverRepository.save(d);
    }

    private Bus createBus(String plate, String brand, BusType type, BusStatus status, double odo) {
        Bus b = new Bus();
        b.setLicensePlate(plate);
        b.setBrand(brand);
        b.setBusType(type);
        b.setStatus(status);
        b.setOdometer(odo);
        b.setLastMaintenanceOdometer(0.0);
        b.setMaintenanceThreshold(5000.0);
        return busRepository.save(b);
    }

    private Station createStation(String name, String addr) {
        Station s = new Station();
        s.setStationName(name);
        s.setAddress(addr);
        return stationRepository.save(s);
    }

    private void createTrip(Route r, Bus b, Driver mainDriver, Driver assistantDriver, int total, int sold,
            String price, TripStatus status,
            int hoursFromNow) {
        Trip t = new Trip();
        t.setRoute(r);
        t.setBus(b);
        t.setDriver(mainDriver);
        t.setAssistant(assistantDriver);
        t.setTotalSeats(total);
        t.setTicketsSold(sold);
        t.setPrice(new BigDecimal(price));
        t.setStatus(status);
        if (status == TripStatus.ACTIVE) {
            // Đặt thời gian mở bán cách đây 3 ngày để vượt qua chốt chặn
            // MIN_SALE_OPEN_HOURS (48h)
            t.setSaleOpenedAt(LocalDateTime.now().minusDays(3));
        }
        LocalDateTime departure = LocalDateTime.now().plusHours(hoursFromNow);
        t.setDepartureTime(departure);
        // Dùng estimatedDuration từ Route thay vì hardcode +2h
        int durationMinutes = (r.getEstimatedDuration() != null) ? r.getEstimatedDuration() : 120;
        t.setArrivalTimeExpected(departure.plusMinutes(durationMinutes));
        t.setExtraTrip(false);
        tripRepository.save(t);
    }
}