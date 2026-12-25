package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Station;
import giang.com.BusManagement.repository.StationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class StationService {

    private final StationRepository stationRepository;

    public List<Station> findAll() {
        return stationRepository.findAll();
    }

    public Optional<Station> findById(Long id) {
        return stationRepository.findById(id);
    }

    /**
     * TẠO MỚI một bến xe. CHỈ dùng cho việc tạo — cập nhật phải đi qua
     * {@link #updateStation(Long, Station)}.
     *
     * Trước đây một hàm save() làm cả hai việc, tức là một upsert: controller
     * bind Station bằng @ModelAttribute không có @InitBinder, nên một POST tự chế
     * tới /stations/create mang id có sẵn khiến save() thành MERGE và ghi đè bến
     * đó (lỗi #21, đã tái hiện thật). Tripwire dưới đây cùng khuôn
     * BusService.saveBus() (lỗi #16).
     */
    @Transactional
    public void createStation(Station station) {
        if (station.getId() != null) {
            throw new IllegalArgumentException(
                    "createStation() chỉ dùng để tạo bến xe mới (id phải trống). Bến #" + station.getId()
                            + " đã tồn tại — muốn sửa thì dùng chức năng Sửa bến xe.");
        }
        refuseNameOfAnotherStation(station.getStationName(), null);
        stationRepository.save(station);
    }

    /**
     * CẬP NHẬT một bến xe: nạp bản ghi theo id từ URL rồi chép hai field của form
     * — khuôn BusService.updateBus() / IncidentService.updateIncident(). Không
     * merge nguyên object form, để routeStations (form không gửi) không bị đụng.
     */
    @Transactional
    public void updateStation(Long id, Station form) {
        Station existing = stationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy bến xe với ID: " + id));
        refuseNameOfAnotherStation(form.getStationName(), existing.getStationName());
        existing.setStationName(form.getStationName());
        existing.setAddress(form.getAddress());
        stationRepository.save(existing);
    }

    @Transactional
    public void deleteById(Long id) {
        Station station = stationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy bến xe cần xóa với ID: " + id));

        // RÀNG BUỘC 3A: Chặn xóa nếu trạm đang nằm trong lộ trình của bất kỳ tuyến
        // đường nào
        if (station.getRouteStations() != null && !station.getRouteStations().isEmpty()) {
            throw new RuntimeException(
                    "Không thể xóa bến xe này vì đang thuộc lộ trình của một số tuyến đường hiện hành!");
        }

        // RÀNG BUỘC 3B (lỗi #39): chặn xóa nếu trạm đang là bến nhà của xe hay tài xế — xem refuseIfHomeStation()
        refuseIfHomeStation(station);

        stationRepository.delete(station);
    }

    // ── Lỗi #39 (sửa 2026-12-18) — đặt ở cuối lớp để không xê dịch số dòng mà Bài 02 đang trích ──

    private final giang.com.BusManagement.repository.BusRepository busRepository;
    private final giang.com.BusManagement.repository.DriverRepository driverRepository;

    /**
     * RÀNG BUỘC 3B: không xóa bến đang là bến nhà của xe hay tài xế (kể cả tài xế đã khoá). Bến nhà là ô bắt buộc
     * (QĐ-23, CM-12 trong docs/development/route_pairs_decisions.md): LocationRule đặt xe, người ở đó khi họ chưa
     * chạy chuyến nào, bảo trì dự kiến giữ xe ở đó, và trang Quản Lý Xe, Quản Lý Tài Xế in tên bến. JDBC URL đặt
     * foreign_key_checks=0 nên DB không chặn; xóa đi thì hai trang đó gãy giữa chừng (ObjectNotFoundException khi
     * in tên bến). Cùng khuôn với guard lộ trình ở trên; câu báo nêu tên để Admin biết phải đổi bến nhà của ai.
     */
    private void refuseIfHomeStation(Station station) {
        List<String> plates = busRepository.findByHomeStationId(station.getId()).stream()
                .map(giang.com.BusManagement.domain.Bus::getLicensePlate).toList();
        List<String> names = driverRepository.findByHomeStationId(station.getId()).stream()
                .map(d -> d.getUser() != null ? d.getUser().getFullName() : "Tài xế #" + d.getUserId()).toList();
        if (plates.isEmpty() && names.isEmpty()) {
            return;
        }
        List<String> holders = new java.util.ArrayList<>();
        if (!plates.isEmpty()) {
            holders.add(plates.size() + " xe (" + firstFew(plates) + ")");
        }
        if (!names.isEmpty()) {
            holders.add(names.size() + " tài xế (" + firstFew(names) + ")");
        }
        throw new RuntimeException("Không thể xóa bến xe này vì đang là bến nhà của " + String.join(" và ", holders)
                + ". Hãy đổi bến nhà của họ ở màn Quản Lý Xe, Quản Lý Tài Xế trước!");
    }

    /** Tối đa năm tên; còn nữa thì thêm "…". */
    private static String firstFew(List<String> names) {
        return names.size() <= 5 ? String.join(", ", names) : String.join(", ", names.subList(0, 5)) + ", …";
    }

    /** Lỗi #52: tên bến không trùng bến khác, khi tạo mới hay khi đổi tên ({@code current} = tên đang lưu). */
    private void refuseNameOfAnotherStation(String name, String current) {
        SameText.holderOf(name, current, stationRepository.findAll(), Station::getStationName).ifPresent(other -> {
            throw new IllegalArgumentException("Tên bến '" + other.getStationName() + "' đã có ở bến #" + other.getId()
                    + ". Hãy dùng bến đó, hoặc đặt tên khác!");
        });
    }
}
