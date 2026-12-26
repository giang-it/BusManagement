# 📋 TÀI LIỆU KIỂM THỬ TOÀN DIỆN
# Dự án: Bus Management System — Hệ thống Quản lý và Điều hành Xe khách Thông minh
**Phiên bản:** 1.0  
**Ngày soạn:** 18/06/2026  
**Người soạn:** Senior QA/QC Engineer  
**Nền tảng:** Spring Boot + Thymeleaf + JPA/Hibernate + Spring Security  
**Phạm vi:** Kiểm thử toàn diện dựa trên mã nguồn thực tế (phân tích từ `repomix-output.xml`)

---

## MỤC LỤC

1. [Module 1: Quản lý Xe khách (Bus Management)](#module-1)
2. [Module 2: Quản lý Bến xe (Station Management)](#module-2)
3. [Module 3: Quản lý Chuyến xe Thủ công & Máy trạng thái FSM](#module-3)
4. [Module 4: Hệ thống Tự động đề xuất Chuyến tăng cường (Rule-based Scheduler)](#module-4)
5. [Module 5: Quy trình Phê duyệt của Admin (Admin Approval Flow)](#module-5)
6. [Module 6: Tầng Bảo mật & Cấu hình (Security & Config)](#module-6)
7. [Module 7: Quản lý Sự cố (Incident Management)](#module-7)
8. [Module 8: Dự báo Nhu cầu (Demand Forecast)](#module-8)
9. [Module 9: Đề xuất Thay thế Phương tiện (Vehicle Replacement)](#module-9)
10. [Module 10: Đề xuất Tăng cường (Recommendation Engine)](#module-10)
11. [Module 11: Mô phỏng Kịch bản (What-if)](#module-11)
12. [Module 12: Đặt vé — Bán vé tại quầy và khách ảo (Phase 9)](#module-12)

---

## BẢNG QUY ƯỚC

> **Tên trong dữ liệu mẫu (từ 2026-12-26):** tài xế và xe dùng tên mới, ví dụ "Benjamin Shaw" (trước là "TX Đã lái 7h"),
> xe 51B-001.17 (trước là 51B-QUA.BT). Bảng tên cũ → tên mới: `docs/development/data_cleanup/a4_data_cleanup.md`.
> Các dòng "Đã chạy: …" giữ nguyên tên của ngày chạy.

| Ký hiệu | Ý nghĩa |
|---|---|
| `✅ Pass` | Hành vi hệ thống đúng theo kỳ vọng |
| `❌ Fail` | Hành vi không đúng, cần sửa |
| `flash[success]` | `redirectAttributes.addFlashAttribute("success", "...")` |
| `flash[error]` | `redirectAttributes.addFlashAttribute("error", "...")` |
| `flash[warning]` | `redirectAttributes.addFlashAttribute("warning", "...")` |
| `HTTP 400` | ResponseEntity.badRequest() từ REST controller |
| `@SQLRestriction` | `WHERE is_deleted = false` tự động thêm vào mọi SELECT |

---

<a name="module-1"></a>
## MODULE 1: QUẢN LÝ XE KHÁCH (Bus Management)
**Controller:** `AdminBusController` — `@RequestMapping("/admin/buses")`  
**Service:** `BusService`  
**Repository:** `BusRepository`, `TripRepository`

---

### TC_BUS_001 — Hiển thị danh sách xe khách

- **Mã TC:** TC_BUS_001
- **Tên Kịch Bản:** Hiển thị đầy đủ danh sách tất cả xe khách hiện có trong hệ thống
- **Điều kiện tiên quyết:** Database có ít nhất 3 bản ghi xe với các trạng thái khác nhau (READY, TRAVELING, REPAIRING). `DataInitializer` đã seed sẵn dữ liệu.
- **Các bước thực hiện:**
  1. Truy cập `GET /admin/buses`
- **Kết quả mong đợi:**
  - HTTP 200 OK, render template `admin/bus/bus-list`
  - Model chứa attribute `buses` = kết quả truy vấn `busRepository.findAllWithBusType()` (JOIN FETCH `busType` để tránh N+1)
  - Danh sách hiển thị đầy đủ thông tin: biển số, loại xe, thương hiệu, odometer, trạng thái
  - Không bị `LazyInitializationException` khi render cột "Loại xe"

---

### TC_BUS_002 — Tạo xe mới hợp lệ (Happy Path đầy đủ thông tin)

- **Mã TC:** TC_BUS_002
- **Tên Kịch Bản:** Admin tạo mới xe với đầy đủ thông tin hợp lệ
- **Điều kiện tiên quyết:** Tồn tại ít nhất 1 bản ghi `BusType` trong DB (ví dụ: id=1, typeName="Limousine")
- **Các bước thực hiện:**
  1. `GET /admin/buses/create` — kiểm tra form render đúng (model có `bus`, `busTypes`, `statuses`)
  2. Điền form: `licensePlate = "30A-12345"`, `brand = "Thaco"`, `busType.id = 1`, `status = READY`, `odometer = 1500.0`, `maintenanceThreshold = 5000.0`, `lastMaintenanceOdometer = 0.0`
  3. `POST /admin/buses/create`
- **Kết quả mong đợi:**
  - `busService.saveBus(bus)` được gọi thành công
  - Bản ghi được INSERT vào bảng `buses` với đúng giá trị
  - `flash[success]` = `"Thêm mới xe thành công!"`
  - Redirect về `GET /admin/buses`

---

### TC_BUS_003 — Tạo xe mới với các trường Odometer bị bỏ trống (Auto-Default)

- **Mã TC:** TC_BUS_003
- **Tên Kịch Bản:** Hệ thống tự động gán giá trị mặc định cho 3 trường Odometer khi Admin bỏ trống
- **Điều kiện tiên quyết:** Không có xe nào với biển số "30A-99999" trong DB
- **Các bước thực hiện:**
  1. `POST /admin/buses/create` với payload: `licensePlate = "30A-99999"`, `brand = "Test"`, `status = READY`
  2. **Không điền** `odometer`, `maintenanceThreshold`, `lastMaintenanceOdometer` (null)
- **Kết quả mong đợi:**
  - Trong `BusService.saveBus()`, logic kiểm tra null được kích hoạt:
    - `bus.getMaintenanceThreshold() == null` → `setMaintenanceThreshold(5000.0)` ✅
    - `bus.getLastMaintenanceOdometer() == null` → `setLastMaintenanceOdometer(0.0)` ✅
    - `bus.getOdometer() == null` → `setOdometer(0.0)` ✅
  - DB lưu: `odometer = 0.0`, `maintenance_threshold = 5000.0`, `last_maintenance_odometer = 0.0`
  - `flash[success]` = `"Thêm mới xe thành công!"`

---

### TC_BUS_004 — Tạo xe mới với giá trị Odometer do người dùng nhập (Không ghi đè)

- **Mã TC:** TC_BUS_004
- **Tên Kịch Bản:** Hệ thống KHÔNG ghi đè giá trị Odometer khi Admin đã nhập sẵn
- **Điều kiện tiên quyết:** Không có xe nào với biển số "30A-88888" trong DB
- **Các bước thực hiện:**
  1. `POST /admin/buses/create` với: `odometer = 2000.0`, `maintenanceThreshold = 8000.0`, `lastMaintenanceOdometer = 1000.0`
- **Kết quả mong đợi:**
  - Logic `if (bus.getMaintenanceThreshold() == null)` trả về false → không ghi đè
  - DB lưu đúng giá trị người dùng nhập: `odometer = 2000.0`, `maintenance_threshold = 8000.0`, `last_maintenance_odometer = 1000.0`
  - `kmSinceLastMaintenance = 2000.0 - 1000.0 = 1000.0`

---

### TC_BUS_005 — Cập nhật xe: Chặn chuyển sang REPAIRING khi xe đang có chuyến ACTIVE

- **Mã TC:** TC_BUS_005
- **Tên Kịch Bản:** Admin cố tình chuyển trạng thái xe sang `REPAIRING` nhưng xe đang có chuyến ở trạng thái `ACTIVE`
- **Điều kiện tiên quyết:**
  - Xe ID=1 (biển số "29A-001.01") đang có trạng thái `READY`
  - Có ít nhất 1 chuyến đi với `bus.id = 1` và `status = ACTIVE` trong DB
- **Các bước thực hiện:**
  1. `GET /admin/buses/edit/1` — form render đúng
  2. Thay đổi `status = REPAIRING`, giữ nguyên các trường khác
  3. `POST /admin/buses/edit/1`
- **Kết quả mong đợi:**
  - Trong `BusService.updateBus(id, form)`: `form.getStatus() == BusStatus.REPAIRING` → TRUE
  - `tripRepository.existsByBusIdAndStatusIn(1L, [PENDING_APPROVAL, ACTIVE, DEPARTED])` → TRUE
  - `throw new RuntimeException("Không thể chuyển trạng thái xe sang bảo trì vì xe đang được phân công cho chuyến xe chưa kết thúc (chờ duyệt / đang bán vé / đang trên đường). Hãy gỡ xe khỏi các chuyến đó trước: chuyến chưa xuất phát thì đổi sang xe khác ở form Sửa chuyến (lượt của vòng dự báo còn chờ duyệt thì Xóa cả vòng); chuyến đang trên đường thì bấm Hoàn thành ở Bảng Điều Hành.")`
  - Controller bắt Exception → `flash[error]` = `"Lỗi: "` + câu trên
  - Redirect về `/admin/buses`, trạng thái xe trong DB KHÔNG thay đổi
- **Ghi chú (2026-08-06, lỗi #15):** danh sách trạng thái chặn nay gồm cả `DEPARTED` — phần bù của tập trạng thái cuối, và **đúng bằng `DriverService.BUSY_STATUSES`** của guard khóa tài xế; câu thông báo cũng dùng chung cách diễn đạt với guard đó. Kịch bản `DEPARTED` được ghi riêng ở **TC_BUS_006B**.
- **Ghi chú (2026-12-21, lỗi #40):** câu báo cũ khuyên *"Hãy hoàn thành hoặc hủy các chuyến đó trước!"*. Từ Phase 9 (ĐV-3) chuyến đã có vé không hủy được, nên câu báo nay chỉ đúng lối ra: đổi xe ở form Sửa chuyến, Xóa cả vòng với lượt của vòng dự báo còn chờ duyệt, Hoàn thành chuyến đang trên đường. Luật chặn không đổi. Câu báo không được ghim bằng test tự động, vì giao diện sẽ được chuyển sang tiếng Anh.

---

### TC_BUS_006 — Cập nhật xe: Chặn chuyển sang REPAIRING khi xe đang có chuyến PENDING_APPROVAL

- **Mã TC:** TC_BUS_006
- **Tên Kịch Bản:** Admin cố tình chuyển trạng thái xe sang `REPAIRING` nhưng xe đang có chuyến `PENDING_APPROVAL`
- **Điều kiện tiên quyết:**
  - Xe ID=2 đang ở trạng thái `READY`
  - Có chuyến đi với `bus.id = 2` và `status = PENDING_APPROVAL`
- **Các bước thực hiện:**
  1. `POST /admin/buses/edit/2` với `status = REPAIRING`
- **Kết quả mong đợi:**
  - `tripRepository.existsByBusIdAndStatusIn(2L, [PENDING_APPROVAL, ACTIVE, DEPARTED])` → TRUE (match PENDING_APPROVAL)
  - Throw RuntimeException với cùng thông báo như TC_BUS_005
  - `flash[error]` xuất hiện, DB không thay đổi

---

### TC_BUS_006B — Cập nhật xe: Chặn chuyển sang REPAIRING khi xe đang có chuyến DEPARTED (lỗi #15)

- **Mã TC:** TC_BUS_006B
- **Tên Kịch Bản:** Admin đánh dấu bảo trì cho một chiếc xe **đang lăn bánh** (chuyến `DEPARTED`)
- **Điều kiện tiên quyết:**
  - Xe đang ở `TRAVELING` vì có chuyến `DEPARTED`, và **không** có chuyến `ACTIVE`/`PENDING_APPROVAL` nào
    *(đo ngày 2026-08-06: xe id 6, 14, 15 đúng điều kiện này)*
- **Các bước thực hiện:**
  1. `POST /admin/buses/edit/{id}` với `status = REPAIRING`
- **Kết quả mong đợi:**
  - `tripRepository.existsByBusIdAndStatusIn(id, [PENDING_APPROVAL, ACTIVE, DEPARTED])` → TRUE (match `DEPARTED`)
  - Throw RuntimeException với cùng thông báo như TC_BUS_005 → `flash[error]`, DB không đổi
- **Vì sao có TC này:** trước 2026-08-06 bước 1 **thành công**, rồi khi chuyến chuyển sang `COMPLETED`,
  side-effect `bus.status = READY` (`TripService:618`) **xoá dấu bảo trì không cảnh báo** và xe được mời
  chạy tiếp. Đây là kịch bản hồi quy của lỗi #15 — nếu nó lại pass ở bước 1 thì lỗi đã quay lại.

---

### TC_BUS_007 — Cập nhật xe: Cho phép chuyển sang REPAIRING khi xe KHÔNG có chuyến đang chạy

- **Mã TC:** TC_BUS_007
- **Tên Kịch Bản:** Admin chuyển xe sang `REPAIRING` thành công khi xe không có chuyến `ACTIVE` hoặc `PENDING_APPROVAL`
- **Điều kiện tiên quyết:**
  - Xe ID=5 đang ở trạng thái `READY`
  - Tất cả chuyến của xe ID=5 (nếu có) đều ở trạng thái `CANCELLED` hoặc `COMPLETED`
- **Các bước thực hiện:**
  1. `POST /admin/buses/edit/5` với `status = REPAIRING`
- **Kết quả mong đợi:**
  - `tripRepository.existsByBusIdAndStatusIn(5L, [ACTIVE, PENDING_APPROVAL])` → FALSE
  - `busRepository.save(bus)` thành công
  - `flash[success]` = `"Cập nhật thông tin xe thành công!"`
  - DB: bảng `buses`, row id=5, cột `status = 'REPAIRING'`

---

### TC_BUS_008 — Xóa xe: Chặn cứng khi xe đã từng gắn với bất kỳ chuyến nào

- **Mã TC:** TC_BUS_008
- **Tên Kịch Bản:** Admin cố xóa xe đã từng được phân công cho chuyến đi (dù chuyến đó đã COMPLETED hay CANCELLED)
- **Điều kiện tiên quyết:**
  - Xe ID=1 đã có ít nhất 1 chuyến đi trong bảng `trips` (`bus_id = 1`, bất kể trạng thái nào)
- **Các bước thực hiện:**
  1. `GET /admin/buses/delete/1`
- **Kết quả mong đợi:**
  - `tripRepository.existsByBusId(1L)` → TRUE
  - `throw new RuntimeException("Không thể xóa xe này vì xe đã có dữ liệu lịch sử vận hành hoặc phân công. Hãy đổi trạng thái sang bảo trì thay vì xóa cứng!")`
  - `flash[error]` = `"Lỗi: Không thể xóa xe này vì xe đã có dữ liệu lịch sử vận hành hoặc phân công. Hãy đổi trạng thái sang bảo trì thay vì xóa cứng!"`
  - Redirect về `/admin/buses`
  - DB: bản ghi xe ID=1 **vẫn còn tồn tại**, `DELETE` không được phát ra

---

### TC_BUS_009 — Xóa xe: Thành công khi xe chưa từng có chuyến nào

- **Mã TC:** TC_BUS_009
- **Tên Kịch Bản:** Admin xóa thành công một xe chưa từng được phân công cho bất kỳ chuyến đi nào
- **Điều kiện tiên quyết:**
  - Xe vừa được tạo, chưa có dòng nào trong bảng `trips` 
- **Các bước thực hiện:**
  1. `GET /admin/buses/delete/99`
- **Kết quả mong đợi:**
  - `tripRepository.existsByBusId(99L)` → FALSE
  - `busRepository.delete(bus)` được gọi → DELETE SQL thực thi
  - `flash[success]` = `"Xóa xe thành công!"`
  - Bản ghi xe ID=99 không còn tồn tại trong bảng `buses`

---

### TC_BUS_010 — Xóa xe: Báo lỗi khi ID không tồn tại

- **Mã TC:** TC_BUS_010
- **Tên Kịch Bản:** Admin gọi xóa với ID xe không tồn tại trong DB
- **Điều kiện tiên quyết:** Không có xe nào với ID=9999 trong DB
- **Các bước thực hiện:**
  1. `GET /admin/buses/delete/9999`
- **Kết quả mong đợi:**
  - `busRepository.findById(9999L)` → `Optional.empty()`
  - `orElseThrow()` ném `RuntimeException("Không tìm thấy xe cần xóa với ID: 9999")`
  - `flash[error]` = `"Lỗi: Không tìm thấy xe cần xóa với ID: 9999"`

---

### TC_BUS_011 — Hiển thị form sửa xe: Báo lỗi khi ID không tồn tại

- **Mã TC:** TC_BUS_011
- **Tên Kịch Bản:** Admin truy cập form sửa xe với ID không hợp lệ
- **Điều kiện tiên quyết:** Không có xe nào với ID=8888
- **Các bước thực hiện:**
  1. `GET /admin/buses/edit/8888`
- **Kết quả mong đợi:**
  - `busService.findById(8888L)` → `Optional.empty()`
  - `orElseThrow()` ném `RuntimeException("Không tìm thấy xe với ID: 8888")`
  - Controller catch Exception → `flash[error]` = `"Không tìm thấy xe với ID: 8888"`
  - Redirect về `/admin/buses` (KHÔNG render form)

---

### TC_BUS_012 — Tạo / sửa xe: bến nhà là bắt buộc (QĐ-23, CT5a)

- **Mã TC:** TC_BUS_012
- **Tên Kịch Bản:** Lưu xe mà không chọn bến nhà
- **Điều kiện tiên quyết:** Có ít nhất một bến xe; xe ID=1 có bến nhà Miền Đông (id 3)
- **Các bước thực hiện:**
  1. `GET /admin/buses/create` — ô "Bến Nhà" hiện dòng nhắc `-- Chọn bến nhà --` **đang được chọn** (không tự rơi vào bến đầu danh sách)
  2. Gửi `POST /admin/buses/create` đủ các ô khác nhưng **không** có `homeStation` (vượt qua `required` của trình duyệt bằng request tự soạn)
  3. Gửi `POST /admin/buses/edit/1` đủ các ô khác nhưng **không** có `homeStation`
- **Kết quả mong đợi:**
  - Bước 2: `flash[error]` = `"Lỗi: Phải chọn bến nhà cho xe — nơi xe đứng khi chưa chạy chuyến nào!"`; số xe không đổi
  - Bước 3: cùng thông báo; `home_station_id` của xe 1 vẫn là 3
- **Đã chạy:** 2026-11-17 trên bản sao của DB thật (`busmanagement_test`, cổng 8098) — đúng như trên. Khoá thêm bằng `BusServiceTest.create_rejectsMissingHomeStation` và `update_rejectsMissingHomeStation_andKeepsTheOldOne`

---

### TC_BUS_013 — Sửa xe: đổi bến nhà (QĐ-23, CT5a)

- **Mã TC:** TC_BUS_013
- **Tên Kịch Bản:** Đổi bến nhà của một xe
- **Điều kiện tiên quyết:** Xe ID=1 có bến nhà Miền Đông (id 3)
- **Các bước thực hiện:**
  1. `GET /admin/buses/edit/1` — ô "Bến Nhà" chọn sẵn đúng **một** bến: "Bến xe Miền Đông"
  2. Chọn "Bến xe Đà Lạt", giữ nguyên các ô khác, bấm Lưu
- **Kết quả mong đợi:**
  - `flash[success]` = `"Cập nhật thông tin xe thành công!"`; cột "Bến Nhà" ở danh sách hiện "Bến xe Đà Lạt"
  - DB: `buses.home_station_id = 4`; các cột khác không đổi
  - Ở CT5a việc chọn xe chưa đọc bến nhà. Từ CT5b (2026-11-17) nó đọc vị trí, mà vị trí rơi về bến nhà khi xe chưa chạy chuyến nào — xem `TC_AI_019`, `TC_AI_020`, `TC_APR_017`
- **Đã chạy:** 2026-11-17 trên bản sao (`busmanagement_test`): flash và DB đúng như trên. Cột "Bến Nhà" của danh sách mới được kiểm trên DB thật (20 xe hiện "Bến xe Miền Đông"), chưa kiểm sau khi đổi. Khoá thêm bằng `BusServiceTest.update_changesHomeStation`


### TC_BUS_014 — Ngày bảo trì dự kiến: hiển thị, ghi nhận bảo trì thì tự xoá (route pairs CT7d, CM-25)

- **Mã TC:** TC_BUS_014
- **Tên Kịch Bản:** Happy path + edge — ngày bảo trì do Lịch thường lệ đặt
- **Điều kiện tiên quyết:** Trên **bản sao** DB: đã bấm "Tạo lịch" (TC_TRIP_049), một xe có ngày bảo trì dự kiến
- **Các bước thực hiện:**
  1. Mở `/admin/buses`, xem cột "Cảnh Báo Bảo Dưỡng" của xe đó; mở form sửa xe
  2. Lưu form mà không đổi "Km Lần Bảo Trì Cuối"
  3. Đặt "Km Lần Bảo Trì Cuối" = Odometer rồi lưu (ghi nhận bảo trì)
- **Kết quả mong đợi:**
  - Bước 1: dòng "🔧 Bảo trì dự kiến dd/MM/yyyy"; form có khung xanh ghi ngày đó (chỉ để xem, không có ô sửa)
  - Bước 2: ngày dự kiến giữ nguyên
  - Bước 3: "Cập nhật thông tin xe thành công!", ngày dự kiến biến mất, km kể từ bảo trì = 0
  - Ngày dự kiến đã qua mà chưa ghi nhận: dòng "⚠ Quá ngày bảo trì dự kiến, chưa ghi nhận: …", và ngày đó không còn tác dụng
  - POST tạo xe tự chế mang `plannedMaintenanceDate`: xe được tạo **không** có ngày dự kiến
- **Đã chạy:** 2026-11-23 trên bản sao `busmanagement_cm25b`: xe 29A-001.14 (bảo trì 27/11) — bước 3 xoá ngày, xe 29A-001.03 giữ ngày 29/11
- **Tự động hoá:** `TripServiceMaintenancePlanTest.aMaintenanceDayBlocksTheBusForEveryone_andRecordingTheMaintenanceClearsIt`, `…aMaintenanceDayInThePast_…`, `…creatingABus_neverTakesAMaintenanceDayFromTheForm`

### TC_BUS_016 — Xe có nhiều ngày bảo trì dự kiến: hiển thị và ghi nhận từng lần (LD-5)

- **Mã TC:** TC_BUS_016
- **Tên Kịch Bản:** Happy path + edge — lịch 45 ngày đặt 2–4 ngày bảo trì cho một xe
- **Điều kiện tiên quyết:** Trên **bản sao** DB: lịch đã đủ 45 ngày (TC_TRIP_061), một xe có ít nhất hai ngày bảo trì dự kiến
- **Các bước thực hiện:**
  1. Mở `/admin/buses` và form sửa xe đó
  2. Ghi nhận bảo trì khi ngày dự kiến gần nhất còn ở phía trước và xe còn nhiều km đã xếp sau ngày đó
  3. Ghi nhận bảo trì khi km còn lại cộng các chuyến đã xếp tới ngày dự kiến kế tiếp vẫn dưới 90% mốc
- **Kết quả mong đợi:**
  - Bước 1: danh sách và form ghi **mọi** ngày, sớm trước
  - Bước 2: km kể từ bảo trì = 0, ngày dự kiến gần nhất **được giữ**, vì các chuyến sau đó được xếp dựa vào nó
  - Bước 3: ngày gần nhất biến mất, các ngày sau còn nguyên
- **Tự động hoá:** `BusMaintenanceDaysTest`, `TripServiceMaintenancePlanTest`, `SimulatedOperationsTest`

### TC_BUS_015 — Tạo / sửa xe: loại xe là bắt buộc, không chọn sẵn (lỗi #46)

- **Mã TC:** TC_BUS_015
- **Tên Kịch Bản:** Error — quên chọn loại xe
- **Các bước thực hiện:**
  1. Mở `/admin/buses/create`, điền mọi ô trừ "Cấu Hình Loại Xe", bấm Lưu
  2. Chọn "Ghế ngồi (50 Ghế)", bấm Lưu
  3. Mở form Sửa của xe đó, bấm Lưu mà không đổi gì
  4. POST tự chế tới `/admin/buses/create` và `/admin/buses/edit/{id}` không có `busType`
- **Kết quả mong đợi:**
  - Bước 1: ô đứng ở "-- Chọn loại xe --", viền đỏ, không gửi được
  - Bước 2: xe lưu đúng loại 50 chỗ
  - Bước 3: form hiện đúng loại đang lưu; dòng xe không đổi
  - Bước 4: bị từ chối, câu báo nêu loại xe; không xe nào được tạo hay đổi
- **Đã chạy:** 2026-12-23 trên bản sao DB thật
- **Tự động hoá:** `BusServiceTest.create_rejectsMissingBusType`, `…update_rejectsMissingBusType_andKeepsTheOldOne`

### TC_BUS_017 — Không cho hai xe cùng biển số; bản ghi trùng sẵn vẫn sửa được (lỗi #52)

- **Mã TC:** TC_BUS_017
- **Tên Kịch Bản:** Error + Edge — áp cho biển số xe, tên bến, số bằng lái, lộ trình tuyến
- **Các bước thực hiện (trên bản sao DB):**
  1. Tạo xe với biển số của xe #5, gõ chữ thường và thừa khoảng trắng
  2. Sửa xe #6: đổi biển số sang biển của xe #5; rồi giữ nguyên biển số và đổi hãng xe
  3. Tạo bến "bến xe  đà lạt"; rồi tạo bến "Bến xe Da Lat" (không dấu)
  4. Sửa một tài xế đang trùng số bằng với người khác: chỉ đổi số năm kinh nghiệm; rồi đổi số bằng sang số của người thứ ba
  5. Tạo tuyến Miền Đông → Đà Lạt; rồi tạo tuyến cùng hai đầu nhưng qua một bến giữa
- **Kết quả mong đợi:**
  - Bước 1, bước 2 lần đầu, bước 3 lần đầu, bước 4 lần sau, bước 5 lần đầu: bị từ chối, câu báo nêu ai đang giữ giá trị đó, không ghi gì
  - Các lần còn lại lưu được: ô bị trùng không đổi thì không hỏi; dấu tiếng Việt có nghĩa; khác bến giữa là tuyến khác
- **Đã chạy:** 2026-12-26 trên bản sao DB thật
- **Tự động hoá:** `DuplicateRefusalTest` (9 test)

### TC_BUS_018 — Màn Quản lý xe và Dashboard cùng một tình trạng bảo trì, và tỉ lệ xe có chuyến hôm nay (lỗi #53, #54)

- **Mã TC:** TC_BUS_018
- **Các bước thực hiện:**
  1. Mở `/admin/buses`, tìm xe đã chạy trên 90% ngưỡng (ví dụ 4.995 / 5.000 km) và xe đã vượt ngưỡng (6.000 / 5.000 km)
  2. Mở `/admin/analytics`, xem thẻ "Cảnh báo bảo trì" và tab Đội xe
- **Kết quả mong đợi:**
  - Xe thứ nhất "Sắp đến hạn", xe thứ hai "Quá hạn" ở **cả hai** màn; số xe từng loại bằng nhau
  - "Tỉ lệ xe có chuyến hôm nay" = số xe có chuyến hôm nay, không tính chuyến đã hủy, mỗi xe một lần / tổng số xe; hai con số ghi ngay bên cạnh
- **Câu SQL đối chiếu:**
  ```sql
  SELECT COUNT(DISTINCT t.bus_id) AS xe_co_chuyen, (SELECT COUNT(*) FROM buses) AS tong_xe
  FROM trips t
  WHERE t.is_deleted = 0 AND t.status <> 'CANCELLED' AND t.departure_time < CURDATE() + INTERVAL 1 DAY
    AND (t.departure_time >= CURDATE() OR t.arrival_time_expected > CURDATE());
  ```
- **Đã chạy:** 2026-12-26 trên bản sao DB thật: 1 quá hạn, 1 sắp đến hạn ở cả hai màn; 12 / 26 xe = 46,2%, khớp SQL
- **Tự động hoá:** `FleetStatusScreensTest` (2 test)

---

<a name="module-2"></a>
## MODULE 2: QUẢN LÝ BẾN XE (Station Management)
**Controller:** `AdminStationController` — `@RequestMapping("/admin/stations")`  
**Service:** `StationService`  
**Repository:** `StationRepository`

---

### TC_STA_001 — Hiển thị danh sách bến xe

- **Mã TC:** TC_STA_001
- **Tên Kịch Bản:** Hiển thị danh sách tất cả bến xe
- **Điều kiện tiên quyết:** `DataInitializer` đã seed 8 bến xe (Hà Nội, Hải Phòng, Sài Gòn, Đà Lạt, Đà Nẵng, Huế, Cần Thơ, Vũng Tàu)
- **Các bước thực hiện:**
  1. `GET /admin/stations`
- **Kết quả mong đợi:**
  - HTTP 200, template `admin/station/station-list`
  - Model attribute `stations` chứa đủ 8 bến xe
  - Mỗi bến xe hiển thị tên và địa chỉ

---

### TC_STA_002 — Tạo bến xe mới hợp lệ

- **Mã TC:** TC_STA_002
- **Tên Kịch Bản:** Admin tạo bến xe mới với thông tin đầy đủ
- **Điều kiện tiên quyết:** Không có bến xe nào tên "Bến xe Vũng Tàu"
- **Các bước thực hiện:**
  1. `GET /admin/stations/create` — model có attribute `station = new Station()`
  2. Điền form: `stationName = "Bến xe Vũng Tàu"`, `address = "Vũng Tàu"`
  3. `POST /admin/stations/create`
- **Kết quả mong đợi:**
  - `stationService.save(station)` gọi `stationRepository.save(station)` thành công
  - INSERT vào bảng `stations`
  - `flash[success]` = `"Thêm mới bến xe thành công!"`
  - Redirect về `/admin/stations`

---

### TC_STA_003 — Cập nhật thông tin bến xe (lỗi1)

- **Mã TC:** TC_STA_003
- **Tên Kịch Bản:** Admin sửa tên và địa chỉ của bến xe đã tồn tại
- **Điều kiện tiên quyết:** Bến xe ID=1 (Bến xe Mỹ Đình) tồn tại trong DB
- **Các bước thực hiện:**
  1. `GET /admin/stations/edit/1`
  2. Đổi `stationName = "Bến xe Mỹ Đình (Mới)"`, `address = "Nam Từ Liêm, Hà Nội"`
  3. `POST /admin/stations/edit/1`
- **Kết quả mong đợi:**
  - `station.setId(1L)` được gọi trước khi save (merge UPDATE)
  - DB: row ID=1 được cập nhật đúng giá trị mới
  - `flash[success]` = `"Cập nhật thông tin bến xe thành công!"`

---

### TC_STA_004 — Xóa bến xe: Chặn khi bến đang nằm trong lộ trình tuyến đường

- **Mã TC:** TC_STA_004
- **Tên Kịch Bản:** Admin cố xóa bến xe đang là trạm dừng của ít nhất một tuyến đường
- **Điều kiện tiên quyết:**
  - Bến xe ID=1 ("Bến xe Mỹ Đình") đang nằm trong `routeStations` của tuyến "Hà Nội → Sài Gòn"
  - `station.getRouteStations()` trả về danh sách không rỗng
- **Các bước thực hiện:**
  1. `GET /admin/stations/delete/1`
- **Kết quả mong đợi:**
  - `StationService.deleteById(1L)`: tìm thấy station → kiểm tra `station.getRouteStations() != null && !station.getRouteStations().isEmpty()` → TRUE
  - `throw new RuntimeException("Không thể xóa bến xe này vì đang thuộc lộ trình của một số tuyến đường hiện hành!")`
  - `flash[error]` = `"Lỗi: Không thể xóa bến xe này vì đang thuộc lộ trình của một số tuyến đường hiện hành!"`
  - DB: bản ghi bến xe ID=1 **vẫn còn tồn tại**

---

### TC_STA_005 — Xóa bến xe: Thành công khi bến không thuộc tuyến nào

- **Mã TC:** TC_STA_005
- **Tên Kịch Bản:** Admin xóa thành công bến xe chưa được gắn vào bất kỳ tuyến nào
- **Điều kiện tiên quyết:** Bến xe ID=50 (vừa tạo mới) có `routeStations` rỗng hoặc null
- **Các bước thực hiện:**
  1. `GET /admin/stations/delete/50`
- **Kết quả mong đợi:**
  - `station.getRouteStations().isEmpty()` → TRUE → không throw Exception
  - `stationRepository.delete(station)` được gọi
  - `flash[success]` = `"Xóa bến xe thành công!"`
  - Bản ghi bến xe ID=50 bị xóa khỏi bảng `stations`

---

### TC_STA_006 — Xóa bến xe: Báo lỗi khi ID không tồn tại

- **Mã TC:** TC_STA_006
- **Tên Kịch Bản:** Admin gọi xóa bến xe với ID không tồn tại
- **Điều kiện tiên quyết:** Không có bến xe với ID=7777
- **Các bước thực hiện:**
  1. `GET /admin/stations/delete/7777`
- **Kết quả mong đợi:**
  - `stationRepository.findById(7777L)` → `Optional.empty()`
  - `throw new RuntimeException("Không tìm thấy bến xe cần xóa với ID: 7777")`
  - `flash[error]` = `"Lỗi: Không tìm thấy bến xe cần xóa với ID: 7777"`

---

### TC_STA_007 — Xóa bến xe: Chặn khi bến đang là bến nhà của xe hay tài xế (lỗi #39)

- **Mã TC:** TC_STA_007
- **Tên Kịch Bản:** Error + lối ra — bến nhà là ô bắt buộc của xe, tài xế (QĐ-23, CM-12); DB không chặn (`foreign_key_checks=0`) nên service phải chặn
- **Điều kiện tiên quyết:** Một bến không thuộc tuyến nào
- **Các bước thực hiện:**
  1. Form Sửa một xe: chọn bến đó làm Bến Nhà, lưu. Form Sửa một tài xế: cũng vậy
  2. Danh sách bến: bấm Xóa ở bến đó
  3. Mở `/admin/buses` và `/admin/drivers`
  4. Đổi Bến Nhà của xe về bến cũ; Xóa lại
  5. Đổi Bến Nhà của tài xế về bến cũ; Xóa lại
- **Kết quả mong đợi:**
  - Hộp xác nhận: *"Hệ thống sẽ chặn xóa nếu bến xe này đang nằm trên lộ trình tuyến đường, hay đang là bến nhà của xe hoặc tài xế. Bạn có muốn tiếp tục?"*
  - Bước 2: `flash[error]` = *"Lỗi: Không thể xóa bến xe này vì đang là bến nhà của 1 xe (…) và 1 tài xế (…). Hãy đổi bến nhà của họ ở màn Quản Lý Xe, Quản Lý Tài Xế trước!"*; bến còn trong DB. Nhiều hơn năm xe hay năm tài xế thì câu báo vẫn đếm đủ, chỉ nêu năm tên kèm "…"
  - Bước 3: cả hai trang hiện đủ (trước bản sửa: thân trang bị cắt, log `ObjectNotFoundException`)
  - Bước 4: vẫn bị chặn, câu báo chỉ còn nêu tài xế
  - Bước 5: *"Xóa bến xe thành công!"*
  - Bến thuộc tuyến (TC_STA_004) vẫn nhận câu báo lộ trình như cũ, kể cả khi nó cũng là bến nhà
- **Đã chạy:** 2026-12-18 trên bản sao DB thật: bến #13 tạo ở form, xe 12 và tài xế 7 (*TX Rảnh 0h (A6)*) chọn #13 qua form Sửa — đúng từng kết quả trên; bến #3 (Miền Đông) vẫn nhận câu báo lộ trình
- **Tự động hoá:** `StationServiceDeleteTest` (5 test)

---

<a name="module-3"></a>
## MODULE 3: QUẢN LÝ CHUYẾN XE THỦ CÔNG & MÁY TRẠNG THÁI (FSM)
**Controller:** `AdminTripManagementController` — `@RequestMapping("/admin/trip-management")`  
**Service:** `TripService`  
**REST Controller:** `TripRestController` — `@RequestMapping("/api/admin/trips")`

---

### NHÓM 3.1: ENDPOINT LỌC ĐỘNG TÀI NGUYÊN RẢNHí

### TC_FSM_001 — API tài nguyên rảnh: Happy path với khung giờ hợp lệ

- **Mã TC:** TC_FSM_001
- **Tên Kịch Bản:** Gọi API lọc xe, tài xế và phụ xe rảnh với thời gian departure < arrival hợp lệ
- **Điều kiện tiên quyết:**
  - Có ít nhất 5 xe READY không bị trùng lịch trong khung giờ test
  - Có ít nhất 5 tài xế active, bằng lái còn hạn, tổng giờ lái trong ngày + duration <= 8h
- **Các bước thực hiện:**
  1. `GET /api/admin/trips/available-resources?departure=2026-09-01T08:00&arrival=2026-09-01T14:00`
- **Kết quả mong đợi:**
  - HTTP 200 OK
  - Response JSON: `{ "buses": [...], "drivers": [...], "assistants": [...] }` — **ba** khoá
  - `buses` array: chỉ chứa xe READY, trạng thái hiện tại không phải REPAIRING/TRAVELING, không bận trong window `[07:00, 15:00]` (departure-1h đến arrival+1h), chưa quá hạn/sắp quá hạn bảo trì
  - `drivers` array: chỉ chứa tài xế active, bằng lái còn hạn, tổng giờ lái hôm đó + 6h <= 8h, không bận trong window `[07:30, 14:30]` (departure-30p đến arrival+30p)
  - `assistants` array (lỗi #13): **cùng ba điều kiện trên TRỪ trần 8h** — active, bằng lái còn hạn vào ngày khởi hành, không bận trong window `[07:30, 14:30]`. Phụ xe không cầm lái nên `validateStaffForTrip()` không áp trần giờ cho vai trò này
  - **Bất biến phải đúng ở mọi lần gọi:** `assistants` ⊇ `drivers` (hiệu `drivers − assistants` luôn RỖNG). Đây là quy tắc một chiều của §8 — dropdown không được mời người validator sẽ từ chối
  - Mỗi bus DTO chứa: `id`, `licensePlate`, `typeName`, `capacity`, `brand`
  - Mỗi driver/assistant DTO chứa: `userId`, `fullName`, `licenseNumber`, `experienceYears`
  - Xe và tài xế được sắp xếp theo `kmSinceLastMaintenance` / `totalDrivingHours24h` tăng dần
- **Lưu ý khi kiểm bằng tay — dễ "đậu rỗng nghĩa":** hai danh sách chỉ LỆCH nhau khi có người thật sự có giờ lái trong ngày khởi hành. `sumDrivingHours()` cộng giờ nền mock `totalDrivingHours24h` **chỉ khi ngày khởi hành là HÔM NAY**, nên với một ngày tương lai không có chuyến nào thì mọi tài xế đọc 0h và hai danh sách **bằng nhau** — đó là kết quả ĐÚNG, không phải lỗi. Muốn thấy khoảng lệch thì chọn khởi hành hôm nay, hoặc tạo trước một chuyến thật vào ngày đích. Đo ngày 2026-09-11 trên tuyến 30h: khởi hành hôm nay → `drivers=20`/`assistants=31`; khởi hành ngày mai → `31/31`

---

### TC_FSM_002 — API tài nguyên rảnh: Arrival trước Departure → HTTP 400

- **Mã TC:** TC_FSM_002
- **Tên Kịch Bản:** Gọi API với thời gian arrival ≤ departure — hệ thống phải trả lỗi ngay
- **Điều kiện tiên quyết:** Không cần điều kiện tiên quyết đặc biệt
- **Các bước thực hiện (Case 1 — arrival trước departure):**
  1. `GET /api/admin/trips/available-resources?departure=2026-09-01T14:00&arrival=2026-09-01T08:00`
- **Các bước thực hiện (Case 2 — arrival bằng departure):**
  2. `GET /api/admin/trips/available-resources?departure=2026-09-01T08:00&arrival=2026-09-01T08:00`
- **Kết quả mong đợi (cả 2 case):**
  - Điều kiện `arrival.isBefore(departure) || arrival.isEqual(departure)` → TRUE
  - `ResponseEntity.badRequest()` → HTTP 400
  - Body: `{ "error": "Thời gian đến phải sau thời gian khởi hành" }`
  - **KHÔNG** có bất kỳ query nào đến DB được thực thi

---

### TC_FSM_003 — API tài nguyên rảnh: Xác nhận xe đang bận KHÔNG xuất hiện trong kết quả

- **Mã TC:** TC_FSM_003
- **Tên Kịch Bản:** Xe đang có chuyến ACTIVE trong khung giờ được lọc không được xuất hiện trong danh sách trả về
- **Điều kiện tiên quyết:**
  - Xe "29A-001.01" (ID=1) đang có chuyến ACTIVE từ `2026-06-23T06:00` đến `2026-06-23T10:00`
  - Các xe khác không bị trùng lịch
- **Các bước thực hiện:**
  1. `GET /api/admin/trips/available-resources?departure=2026-06-23T06:00&arrival=2026-06-23T10:00`
- **Kết quả mong đợi:**
  - `isBusBusy(busID1, windowStart=08:00, windowEnd=14:00, null)` → TRUE
  - Xe "29A-001.01" **KHÔNG** xuất hiện trong `buses` array của response
  - Các xe khác không bị trùng lịch vẫn xuất hiện bình thường
- **lưu ý:**
  - `buses` array: chỉ chứa xe READY, trạng thái hiện tại không phải REPAIRING/TRAVELING, không bận trong window `[05:00, 11:00]` (departure-1h đến arrival+1h), chưa quá hạn/sắp quá hạn bảo trì
  - `drivers` array: chỉ chứa tài xế active, bằng lái còn hạn, tổng giờ lái hôm đó + 6h <= 8h, không bận trong window `[05:30, 10:30]` (departure-30p đến arrival+30p)
  - `assistants` array: cùng điều kiện `drivers` **trừ** trần 8h (lỗi #13) — xem TC_FSM_001. Bộ lọc trùng lịch áp y nguyên cho phụ xe, nên một người đang bận ở chuyến giao khung giờ vẫn bị loại khỏi CẢ HAI danh sách

---

### TC_FSM_003a — API tài nguyên rảnh: xe được mời khi và chỉ khi bước lưu nhận nó cho tuyến đã chọn (lỗi #30)

- **Mã TC:** TC_FSM_003a
- **Tên Kịch Bản:** Một chiều — form Tạo không mời xe mà km của tuyến đẩy vào vùng cảnh báo bảo trì (≥ 90% ngưỡng)
- **Điều kiện tiên quyết:** Một ngày mọi xe rảnh; các tuyến dài 1.700 km (6), 1.800 km (8), 4.500 km (9) và một tuyến 300 km; ngưỡng 5.000 km, mốc 4.500 km
- **Các bước thực hiện:**
  1. `GET /api/admin/trips/available-resources?departure=…&arrival=…` (không `routeId`), rồi cùng khung với `routeId` = 6, 8, 9 và tuyến 300 km
  2. POST tạo chuyến tuyến 6 với một xe có trong danh sách bước 1 không `routeId` nhưng không có trong danh sách tuyến 6
  3. POST tạo chuyến tuyến 6 với một xe có trong danh sách tuyến 6
- **Kết quả mong đợi:**
  - Bước 1: danh sách có `routeId` = danh sách không `routeId` trừ đúng các xe có km từ lần bảo trì + km tuyến ≥ 4.500 (xe có ngày bảo trì dự kiến trước chuyến tính từ 0 km). Tuyến 4.500 km: không xe nào; tuyến 300 km: không bỏ xe nào
  - Bước 2: *"Lỗi: Xe … sẽ SẮP/QUÁ ngưỡng bảo trì (5000km) sau chuyến này …"*
  - Bước 3: không bị từ chối vì bảo trì
  - Form Tạo: khi danh sách xe rỗng, câu báo nói *"Không có xe nào dùng được: xe bận trong khung giờ này, hay sẽ chạm mốc bảo trì sau tuyến này."*
- **Đã chạy:** 2026-12-18 trên bản sao DB thật, khởi hành 10/01/2027 06:00: không `routeId` 17 xe; tuyến 6 bỏ xe 2, 10, 11, 12, 20, 23; tuyến 8 bỏ thêm xe 1; tuyến 9 → 0 xe; tuyến 2 → đủ 17; xe 15 (3.600 km, ngày bảo trì 19/12) vẫn được mời. Tạo tuyến 6 với xe 12 → bị từ chối như trên; với xe 1 (2.740 + 1.700 < 4.500) → *"Tạo chuyến xe thành công!"*
- **Tự động hoá:** `TripServiceMaintenancePlanTest.theCreateFormOffersABus_exactlyWhenTheGateWouldTakeItForThatRoute`

---

### NHÓM 3.2: RÀNG BUỘC TẠO CHUYẾN THỦ CÔNG

> **Ghi chú 2026-12-18 (lỗi #28):** lối Tạo nay từ chối giờ khởi hành đã qua (TC_FSM_005b). Các ngày cố định trong
> nhóm này (`2026-08-01…`) là ảnh chụp lúc viết; khi chạy lại, dùng một ngày sau hôm nay, giữ nguyên giờ và độ dài
> chuyến.

### TC_FSM_004 — Tạo chuyến thủ công: Happy path hợp lệ (chuyến ngắn < 8h)

- **Mã TC:** TC_FSM_004
- **Tên Kịch Bản:** Admin tạo chuyến đi hợp lệ, thời gian < 8h, có đủ tài xế chính
- **Điều kiện tiên quyết:**
  - Route ID=1 (Hà Nội → Hải Phòng, 2h, distanceKm=120, suitableBusType=Limousine) tồn tại
  - Xe "29A-001.01" (READY, Limousine, odometer=500, threshold=5000) không bị trùng lịch
  - Tài xế "Adam Baker" (active, bằng hạn, 0h lái hôm nay) rảnh
- **Các bước thực hiện:**
  1. `GET /admin/trip-management/trips/create`
  2. Chọn: `routeId=1`, `busId=1`, `driverId=1`, `departureTime=2026-08-01T07:00`, `arrivalTimeExpected=2026-08-01T09:00`, `totalSeats=22`, `price=250000`
  3. `POST /admin/trip-management/trips/create`
- **Kết quả mong đợi:**
  - `tripService.createManualTrip(trip)` được gọi
  - `arrivalTimeExpected.isBefore(departureTime)` → FALSE → tiếp tục
  - `validateBusForTrip`: xe READY → OK; window `[06:00, 10:00]` không trùng → OK; `needsMaintenance()=false` (500<5000) → OK; `isNearMaintenance(120)=(500+120)/5000=12.4% < 90%` → OK
  - `validateStaffForTrip`: duration=2h → `requiredDrivers=ceil(2/8)=1` → có 1 tài xế chính → OK; không trùng lịch → OK; giờ lái: `0 + min(2/1, 8) = 2h <= 8h` → OK
  - `changeStatusToActive(trip)`: `status = ACTIVE`, `saleOpenedAt = now()`
  - INSERT vào bảng `trips` với `status='ACTIVE'`, `sale_opened_at=<now>`
  - `flash[success]` = `"Tạo chuyến xe thành công!"`

---

### TC_FSM_005 — Tạo chuyến thủ công: Báo lỗi khi ArrivalTime ≤ DepartureTime

- **Mã TC:** TC_FSM_005
- **Tên Kịch Bản:** Admin nhập thời gian đến dự kiến trước hoặc bằng thời gian khởi hành
- **Điều kiện tiên quyết:** Không cần điều kiện đặc biệt
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` với `departureTime=2026-08-01T14:00`, `arrivalTimeExpected=2026-08-01T10:00`
- **Kết quả mong đợi:**
  - `trip.getArrivalTimeExpected().isBefore(trip.getDepartureTime())` → TRUE
  - `throw new IllegalArgumentException("Thời gian đến dự kiến phải sau thời gian khởi hành!")`
  - Controller catch Exception → `flash[error]` = `"Lỗi: Thời gian đến dự kiến phải sau thời gian khởi hành!"`
  - Redirect về `/admin/trip-management/trips/create`
- **Cập nhật 2026-12-18 (lỗi #28):** điều kiện nay là `!arrival.isAfter(departure)` trong
  `TripService.validateTripInput()`, nên giờ đến **bằng** giờ khởi hành cũng bị từ chối, cùng câu báo — khớp API
  `available-resources` (TC_FSM_002).

---

### TC_FSM_005a — Tạo / sửa chuyến: dữ liệu đầu vào kiểm ở service, không chỉ ở HTML (lỗi #28)

- **Mã TC:** TC_FSM_005a
- **Tên Kịch Bản:** POST tự chế bỏ qua `required`/`min` của form
- **Điều kiện tiên quyết:** Một tuyến, một xe, một tài xế rảnh; ngày khởi hành sau hôm nay
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` **không** gửi `arrivalTimeExpected`
  2. `POST …/create` với `totalSeats=-5&price=-1&ticketsSold=999`
  3. `POST …/create` hợp lệ, kèm `ticketsSold=7&saleOpenedAt=2020-01-01T00:00&forecastLoopId=999`
  4. Form Sửa một chuyến: xoá giờ đến, hay giá `-1`, hay ghế `0`, rồi Lưu
- **Kết quả mong đợi:**
  - Bước 1 → `flash[error]` *"Lỗi: Chuyến xe bắt buộc có thời gian khởi hành và thời gian đến dự kiến!"*, không
    dòng nào được ghi. Trước bản sửa: chuyến `ACTIVE` giờ đến NULL, không câu kiểm trùng lịch nào thấy nó.
  - Bước 2 → *"Lỗi: Tổng số ghế phải từ 1 trở lên (đang là -5)!"*, không dòng nào được ghi.
  - Bước 3 → *"Tạo chuyến xe thành công!"*; trong DB `tickets_sold = 0`, `forecast_loop_id` NULL, `sale_opened_at`
    = lúc lưu (controller đặt cứng các trường của chuyến mới; `changeStatusToActive()` đóng dấu).
  - Bước 4 → câu báo tương ứng, *"Chưa có thay đổi nào…"* không áp dụng ở đây: lỗi ném trước khi ghi nên chuyến
    giữ nguyên.
  - Giá `0` (chuyến miễn phí) hợp lệ.
- **Tự động:** `TripServiceTripInputTest` (service: giờ đến thiếu, giờ đến = giờ đi, ghế 0 / âm, vé > ghế, giá
  thiếu / âm, chuyến hợp lệ kể cả giá 0, form Sửa xoá giờ đến / giá âm / ghế 0).

---

### TC_FSM_005b — Tạo chuyến: chặn giờ khởi hành đã qua — chỉ ở lối Tạo (ruling 2026-12-18)

- **Mã TC:** TC_FSM_005b
- **Tên Kịch Bản:** Admin tạo chuyến có giờ khởi hành sớm hơn hiện tại
- **Điều kiện tiên quyết:** Có một chuyến `ACTIVE` đã quá giờ khởi hành (nhóm "Trễ Giờ" của Bảng điều hành)
- **Các bước thực hiện:**
  1. Mở form Tạo, bấm vào ô giờ khởi hành
  2. `POST /admin/trip-management/trips/create` hợp lệ trừ giờ khởi hành = hôm qua 08:00
  3. Form Sửa của chuyến `ACTIVE` đã quá giờ: đổi xe sang một xe rảnh, Lưu
- **Kết quả mong đợi:**
  - Bước 1 → ô giờ không cho chọn thời điểm trước phút kế tiếp (`min`; lớp không-mời).
  - Bước 2 → *"Lỗi: Giờ khởi hành 08:00 dd/MM/yyyy đã qua — chỉ tạo được chuyến khởi hành sau thời điểm hiện
    tại!"*, không dòng nào được ghi (`TripService.createTripFromForm`).
  - Bước 3 → *"Cập nhật chuyến xe thành công!"*: form Sửa **không** chặn giờ đã qua — chuyến đang bán bị trễ vẫn
    phải đổi được xe.
- **Vì sao luật không nằm trong `createManualTrip`:** lịch thường lệ cũng lưu qua đó (CM-14) và tự bỏ khung đã qua
  theo `now` chụp đầu lượt chạy; một lượt vắt qua 06:00 sẽ ném lỗi và rollback cả lượt.
- **Tự động:** `TripServiceTripInputTest.theCreateForm_refusesADepartureThatHasPassed`,
  `theClockRuleLivesOnTheCreateFormPathOnly_notInTheSharedSavePath`,
  `edit_ofATripWhoseDepartureHasPassed_isStillSaved`.

---

### TC_FSM_006 — Tạo chuyến thủ công: Chặn khi xe đang ở trạng thái REPAIRING

- **Mã TC:** TC_FSM_006
- **Tên Kịch Bản:** Admin chọn xe đang ở trạng thái `REPAIRING` để gán vào chuyến mới
- **Điều kiện tiên quyết:** Xe "51B-001.18" có `status = REPAIRING` tồn tại trong DB
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` với busId của xe REPAIRING
- **Kết quả mong đợi:**
  - `validateBusForTrip`: `bus.getStatus() == BusStatus.REPAIRING` → TRUE
  - `throw new IllegalArgumentException("Xe 51B-001.18 đang được bảo trì/sửa chữa, không thể gán vào chuyến!")`
  - `flash[error]` = `"Lỗi: Xe 51B-001.18 đang được bảo trì/sửa chữa, không thể gán vào chuyến!"`

---

### TC_FSM_007 — Tạo chuyến thủ công: Chặn khi xe mang cờ TRAVELING mà KHÔNG có chuyến nào giải thích

- **Mã TC:** TC_FSM_007
- **Tên Kịch Bản:** Admin chọn xe mang cờ `TRAVELING` nhưng không có chuyến `DEPARTED` nào đứng sau cờ đó (trạng thái xe lệch với lịch chuyến)
- **Điều kiện tiên quyết:** Xe "51B-001.19" có `status = TRAVELING` và **không** có chuyến `DEPARTED` nào (đúng xe mẫu `xeDangChay` của `DataInitializer`)
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` với busId của xe đó
- **Kết quả mong đợi:**
  - `validateBusForTrip`: cờ `TRAVELING` → hỏi `existsByBusIdAndStatusIn(busId, [DEPARTED])` → FALSE ⇒ chặn
  - `throw new IllegalArgumentException("Xe 51B-001.19 đang mang trạng thái TRAVELING nhưng không có chuyến nào đang chạy để giải thích — …")`
  - `flash[error]` chứa thông báo lỗi tương ứng; **không có dòng nào được ghi**
- **Ghi chú (lỗi #19, 2026-08-12):** *kết quả* của TC này không đổi — xe 51B-001.19 vẫn bị từ chối — nhưng **lý do và thông điệp đã đổi**. Trước đây mọi xe `TRAVELING` đều bị chặn ở lối tạo; nay cờ chỉ chặn khi **không có chuyến nào giải thích nó**. Xem TC_FSM_007a/007b cho hai ca còn lại.

---

### TC_FSM_007a — Xe TRAVELING vì một chuyến có thật, cửa sổ KHÔNG giao → CHO PHÉP

- **Mã TC:** TC_FSM_007a
- **Tên Kịch Bản:** Xếp lịch cho một chiếc xe đang chạy chuyến khác, vào khung giờ không đụng nhau
- **Điều kiện tiên quyết:** Xe đang `TRAVELING` và **có** chuyến `DEPARTED` của nó; chuyến mới nằm ở cửa sổ không giao với chuyến đó
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` với busId của xe đó, thời gian không giao
- **Kết quả mong đợi:**
  - Tạo **thành công** — cờ `TRAVELING` đã được một chuyến thật giải thích, nên quyền quyết định thuộc về luật cửa sổ thời gian
- **Vì sao TC này tồn tại:** đây chính là ca mà phương án "chặn mọi xe TRAVELING" sẽ chặn nhầm. Đo ngày 2026-08-12: 2 chuyến thật mang hình dạng này (8 và 14). Chuyến 8 đã được lái thử qua form Sửa và **lưu thành công**; chuyến 14 vốn đã không lưu được vì luật giờ lái 8h/ngày, nên siết chỉ thêm cho nó một lý do chặn nữa.

---

### TC_FSM_007b — Xe TRAVELING vì một chuyến có thật, cửa sổ GIAO → CHẶN (bằng luật cửa sổ)

- **Mã TC:** TC_FSM_007b
- **Tên Kịch Bản:** Vẫn chiếc xe đó, nhưng chuyến mới đụng giờ với chuyến đang chạy
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` với thời gian giao với chuyến `DEPARTED` của xe
- **Kết quả mong đợi:**
  - `throw new IllegalArgumentException("Xe … đang bận trong khoảng thời gian này!")` — chặn bởi **`isBusBusy`**, không phải bởi cái cờ
- **Vì sao TC này tồn tại:** đối trọng của TC_FSM_007a. Thiếu nó thì một bản sửa "bỏ hẳn nhánh TRAVELING" cũng qua được 007a mà không ai phát hiện luật cửa sổ đã hỏng.

---

### TC_FSM_008 — Tạo chuyến thủ công: Chặn khi xe bị trùng lịch (buffer 1 giờ)

- **Mã TC:** TC_FSM_008
- **Tên Kịch Bản:** Admin chọn xe đang có chuyến khác trong khoảng thời gian, kể cả buffer 1 giờ trước/sau
- **Điều kiện tiên quyết:**
  - Xe ID=3 đang có chuyến ACTIVE: `departure=10:00`, `arrival=14:00`
  - Chuyến mới cần tạo: `departure=14:30`, `arrival=16:30` (overlap với window của chuyến cũ: arrival+1h = 15:00 > 14:30)
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` với busId=3, `departure=14:30`, `arrival=16:30`
- **Kết quả mong đợi:**
  - `windowStart = 14:30 - 1h = 13:30`, `windowEnd = 16:30 + 1h = 17:30`
  - `isBusBusy(bus3, 13:30, 17:30, null)`: chuyến cũ `departure=10:00 <= 17:30 AND arrival=14:00 >= 13:30` → TRUE (overlap)
  - `throw new IllegalArgumentException("Xe ... đang bận trong khoảng thời gian này!")`
  - `flash[error]` chứa thông báo lỗi tương ứng

---

### TC_FSM_009 — Tạo chuyến thủ công: Chặn khi xe đã quá hạn bảo trì (needsMaintenance)

- **Mã TC:** TC_FSM_009
- **Tên Kịch Bản:** Admin chọn xe đã vượt ngưỡng bảo trì (odometer - lastMaintenance >= threshold)
- **Điều kiện tiên quyết:**
  - Xe "51B-001.17": `odometer=6000`, `lastMaintenanceOdometer=0`, `maintenanceThreshold=5000`
  - `kmSinceLastMaintenance = 6000 - 0 = 6000 >= 5000` → `needsMaintenance()=TRUE`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` với busId của xe "51B-001.17"
- **Kết quả mong đợi:**
  - `validateBusForTrip`: `bus.needsMaintenance()` → TRUE
  - `throw new IllegalArgumentException("Xe 51B-001.17 (Odo: 6000km) đã QUÁ HẠN bảo trì (ngưỡng: 5000km) — không thể gán vào chuyến cho đến khi được bảo trì!")`
  - `flash[error]` chứa thông báo lỗi tương ứng

---

### TC_FSM_010 — Tạo chuyến thủ công: Chặn khi xe sẽ sắp/quá hạn bảo trì sau chuyến (isNearMaintenance)

- **Mã TC:** TC_FSM_010
- **Tên Kịch Bản:** Xe sắp đến hạn bảo trì sau khi chạy thêm quãng đường của chuyến mới
- **Điều kiện tiên quyết:**
  - Xe "51B-001.16": `odometer=4995`, `lastMaintenanceOdometer=0`, `maintenanceThreshold=5000`
  - `kmSinceLastMaintenance = 4995`, `NEAR_MAINTENANCE_RATIO = 0.9`
  - Route có `distanceKm = 120`
  - `isNearMaintenance(120)`: `(4995 + 120) = 5115 >= 5000 * 0.9 = 4500` → TRUE
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` với busId của xe "51B-001.16", routeId=1 (120km)
- **Kết quả mong đợi:**
  - `validateBusForTrip`: `bus.isNearMaintenance(120)` → TRUE
  - `throw new IllegalArgumentException("Xe 51B-001.16 (Odo: 4995km) sẽ SẮP/QUÁ ngưỡng bảo trì (5000km) sau chuyến này — vui lòng chọn xe khác hoặc đưa xe đi bảo trì trước!")`
  - `flash[error]` chứa thông báo lỗi tương ứng

---

### TC_FSM_011 — Ràng buộc nhân sự: Chặn khi không có tài xế chính

- **Mã TC:** TC_FSM_011
- **Tên Kịch Bản:** Admin tạo chuyến mà không chọn tài xế chính (driverId bị thiếu/null)
- **Điều kiện tiên quyết:** Xe hợp lệ, tuyến hợp lệ
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` không có `driverId`
- **Kết quả mong đợi:**
  - `validateStaffForTrip`: `driver == null` → TRUE
  - `throw new IllegalArgumentException("Chuyến xe bắt buộc phải có tài xế chính!")`
  - `flash[error]` = `"Lỗi: Chuyến xe bắt buộc phải có tài xế chính!"`

---

### TC_FSM_012 — Ràng buộc nhân sự: Chặn khi số tài xế không đủ cho chuyến dài (> 8h)

- **Mã TC:** TC_FSM_012
- **Tên Kịch Bản:** Chuyến xe kéo dài 16h nhưng chỉ có 1 tài xế chính, thiếu tài xế phụ
- **Điều kiện tiên quyết:**
  - Route "Hà Nội → Sài Gòn" (duration=1800 phút = 30h)
  - Xe "51B-001.20" READY, tài xế chính hợp lệ, không có coDrivers
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` với route HN→SG, 1 tài xế chính, không có coDriver
  2. `departureTime=2026-08-01T07:00`, `arrivalTimeExpected=2026-08-02T13:00` (30h)
- **Kết quả mong đợi:**
  - `durationHours = 30.0`, `requiredDrivers = ceil(30/8) = 4`
  - `assignedDriversCount = 1 (chỉ driver chính)` < `requiredDrivers = 4`
  - `throw new IllegalArgumentException("Chuyến xe kéo dài 30.0h, yêu cầu ít nhất 4 tài xế lái xe, nhưng hiện tại chỉ gán 1 người!")`
  - `flash[error]` chứa thông báo lỗi tương ứng

---

### TC_FSM_013 — Ràng buộc nhân sự: Chặn khi chuyến > 8h nhưng không có phụ xe

- **Mã TC:** TC_FSM_013
- **Tên Kịch Bản:** Chuyến dài 16h có đủ tài xế chính + phụ nhưng thiếu phụ xe (assistant)
- **Điều kiện tiên quyết:**
  - Chuyến kéo dài 16h (`durationHours = 16.0`)
  - Có 2 tài xế (chính + 1 coDriver), `assistantId = null`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` với 16h route, 2 tài xế, không có assistant
- **Kết quả mong đợi:**
  - `requiredDrivers = ceil(16/8) = 2` → OK (đủ tài xế)
  - `durationHours = 16 > 8.0 && assistant == null` → TRUE
  - `throw new IllegalArgumentException("Chuyến xe kéo dài trên 8 tiếng bắt buộc phải có phụ xe!")`
  - `flash[error]` chứa thông báo lỗi tương ứng

---

### TC_FSM_014 — Ràng buộc nhân sự: Chặn khi tài xế chính trùng với tài xế phụ

- **Mã TC:** TC_FSM_014
- **Tên Kịch Bản:** Admin chọn cùng 1 người làm cả tài xế chính lẫn tài xế phụ (coDriver)
- **Điều kiện tiên quyết:** Tài xế ID=5 tồn tại trong DB
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` với `driverId=5`, `coDriverIds=[5]`
- **Kết quả mong đợi:**
  - `validateStaffForTrip`: kiểm tra coDriver.getUserId().equals(driver.getUserId()) → TRUE
  - `throw new IllegalArgumentException("Nhân sự trùng lặp: Tài xế phụ Adam Baker đang là tài xế chính của chuyến này!")`
  - `flash[error]` chứa thông báo tương ứng

---

### TC_FSM_015 — Ràng buộc nhân sự: Chặn khi phụ xe trùng với tài xế chính

- **Mã TC:** TC_FSM_015
- **Tên Kịch Bản:** Admin chọn cùng 1 người làm tài xế chính và phụ xe (assistant)
- **Điều kiện tiên quyết:** Tài xế ID=5 và tài xế ID=6 tồn tại, chuyến kéo dài > 8h
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` với `driverId=5`, `assistantId=5` (cùng người)
- **Kết quả mong đợi:**
  - `validateStaffForTrip`: `assistant.getUserId().equals(driver.getUserId())` → TRUE
  - `throw new IllegalArgumentException("Nhân sự trùng lặp: Phụ xe TX... đang là tài xế chính của chuyến này!")`

---

### TC_FSM_016 — Ràng buộc nhân sự: Chặn tài xế chính bận ở chuyến khác (30-phút buffer)

- **Mã TC:** TC_FSM_016
- **Tên Kịch Bản:** Tài xế chính đang có chuyến khác kết thúc lúc 14:00, chuyến mới bắt đầu lúc 14:15 (trong buffer 30 phút)
- **Điều kiện tiên quyết:**
  - Tài xế ID=1 có chuyến ACTIVE kết thúc lúc `14:00`
  - Chuyến mới: `departure=14:15`, `arrival=16:15`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` với driverId=1, departure=14:15, arrival=16:15
- **Kết quả mong đợi:**
  - `windowStart = 14:15 - 30min = 13:45`, `windowEnd = 16:15 + 30min = 16:45`
  - `isDriverBusyInWindow(driver1, 13:45, 16:45, null)`: chuyến cũ `arrival=14:00 > 13:45` → overlap → TRUE
  - `throw new IllegalArgumentException("Tài xế chính Adam Baker đang bận ở chuyến khác!")`

---

### TC_FSM_017 — Ràng buộc nhân sự: Chặn khi tổng giờ lái trong ngày vượt 8h

- **Mã TC:** TC_FSM_017
- **Tên Kịch Bản:** Tài xế đã lái 7h trong ngày, chuyến mới thêm 2h sẽ vượt 8h
- **Điều kiện tiên quyết:**
  - Tài xế "Benjamin Shaw" (username="tx_7h") đã có chuyến hôm nay, phần giờ lái của họ là 7h *(trước 2026-12-26 dùng giờ giả `totalDrivingHours24h = 7.0` của dữ liệu mẫu; nay dữ liệu mẫu để 0)*
  - Chuyến mới kéo dài 2h, ngày hôm nay
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` với driverId của "Benjamin Shaw", departure=TODAY+1h, arrival=TODAY+3h
- **Kết quả mong đợi:**
  - `getDrivingHoursForDate(driver, today)`: `hoursFromTrips + totalDrivingHours24h = 7.0 + 0 = 7.0`
  - `effectiveHours = min(2h/1driver, 8) = 2.0`
  - `7.0 + 2.0 = 9.0 > 8.0` → FALSE (điều kiện `<= 8.0` không thỏa)
  - `throw new IllegalArgumentException("Tài xế chính Benjamin Shaw đã được phân công lái 7.0h trong ngày ..., thêm chuyến này (2.0h) sẽ vượt 8h/ngày!")`

---

### TC_FSM_018 — Ràng buộc nhân sự: Chặn tài xế bằng lái đã hết hạn

- **Mã TC:** TC_FSM_018
- **Tên Kịch Bản:** Admin chọn tài xế có bằng lái đã hết hạn
- **Điều kiện tiên quyết:** Tài xế "Michael Grant" có `licenseExpiryDate = today - 5 ngày`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` với driverId của "Michael Grant"
- **Kết quả mong đợi:**
  - `validateStaffForTrip`: `driver.isLicenseValid(departure.toLocalDate())` → `licenseExpiryDate.isAfter(departureDate)` = FALSE (bằng đã hết hạn từ trước ngày khởi hành)
  - `throw new IllegalArgumentException("Bằng lái của tài xế chính Michael Grant hết hạn ngày <licenseExpiryDate> — không còn hiệu lực vào ngày khởi hành <departureDate>!")`
  - `flash[error]` chứa thông báo lỗi

---

### TC_FSM_018B — Ràng buộc nhân sự: Chặn PHỤ XE bằng lái đã hết hạn (theo ngày khởi hành)

- **Mã TC:** TC_FSM_018B
- **Tên Kịch Bản:** Admin gán phụ xe có bằng lái hết hạn trước ngày khởi hành
- **Điều kiện tiên quyết:** Phụ xe "Michael Grant" có `licenseExpiryDate < departureDate` (ví dụ hết hạn 2027-07-16, chuyến khởi hành 2027-08-01)
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/create` (hoặc `/update`, hoặc `/admin/trips/approve`) với `assistantId` của "Michael Grant"
- **Kết quả mong đợi:**
  - `validateStaffForTrip`: `assistant.isLicenseValid(departure.toLocalDate())` → `licenseExpiryDate.isAfter(departureDate)` = FALSE
  - `throw new IllegalArgumentException("Bằng lái của phụ xe Michael Grant hết hạn ngày <licenseExpiryDate> — không còn hiệu lực vào ngày khởi hành <departureDate>!")`
  - `flash[error]` chứa thông báo lỗi, DB không thay đổi
  - **Đã sửa (Decision A):** `validateStaffForTrip` nay kiểm tra bằng lái (theo ngày khởi hành) cho CẢ phụ xe (assistant), không chỉ tài xế chính + coDriver — đồng nhất với `findBestAvailableDriver` (đường máy tự phân công) và `getAvailableAssistantsForTrip` (dropdown thủ công), vốn đã luôn lọc theo `isLicenseValid`. Trước đó phụ xe chỉ bị kiểm `isActive` + trùng lịch, nên một POST tự tạo hoặc dropdown cũ (bằng lái hết hạn sau khi tải trang) có thể lọt qua.

---

### TC_FSM_019 — Ràng buộc nhân sự: Chặn tài xế bị khóa (isActive=false)

- **Mã TC:** TC_FSM_019
- **Tên Kịch Bản:** Admin chọn tài xế bị vô hiệu hóa (`isActive = false`)
- **Điều kiện tiên quyết:** Tài xế "Kenneth Wood" có `isActive = false`
- **Các bước thực hiện:**
  1. Trong dropdown form tạo chuyến, select tài xế "Kenneth Wood"
  2. `POST /admin/trip-management/trips/create`
- **Kết quả mong đợi:**
  - `validateStaffForTrip`: tài xế được load từ DB, `driver.getIsActive() = false`
  - `!Boolean.TRUE.equals(driver.getIsActive())` → TRUE → `throw new IllegalArgumentException("Tài xế chính Kenneth Wood đã bị khóa (ngừng hoạt động)!")`
  - `flash[error]` chứa thông báo lỗi tương ứng, DB không thay đổi
  - **Đã sửa:** `validateStaffForTrip` nay kiểm tra `isActive` cho cả tài xế chính, tài xế phụ (coDriver), và phụ xe (assistant) — đồng nhất với `findBestAvailableDriver` (đường máy tự phân công) và `getAvailableDriversForTrip`/`getAvailableAssistantsForTrip` (dropdown thủ công), vốn đã luôn lọc theo `isActive`.

---

### NHÓM 3.3: MÁY TRẠNG THÁI FSM (TripStatus)

### TC_FSM_020 — FSM: Chuyển trạng thái hợp lệ PENDING_APPROVAL → ACTIVE

- **Mã TC:** TC_FSM_020
- **Tên Kịch Bản:** Admin chuyển chuyến từ `PENDING_APPROVAL` sang `ACTIVE` (bước hợp lệ)
- **Điều kiện tiên quyết:** Chuyến ID=10 đang ở trạng thái `PENDING_APPROVAL`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/update` với `tripId=10`, `status=ACTIVE`
- **Kết quả mong đợi:**
  - `canTransition(PENDING_APPROVAL, ACTIVE)` → TRUE (whitelist match)
  - `changeStatusToActive(trip)` được gọi → `status=ACTIVE`, `saleOpenedAt = now()`
  - DB: `trips.status = 'ACTIVE'`, `sale_opened_at` được set
  - `flash[success]` = `"Cập nhật chuyến xe thành công!"`

---

### TC_FSM_021 — FSM: Chuyển trạng thái hợp lệ PENDING_APPROVAL → CANCELLED

- **Mã TC:** TC_FSM_021
- **Tên Kịch Bản:** Admin hủy chuyến đang ở `PENDING_APPROVAL`
- **Điều kiện tiên quyết:** Chuyến ID=11 ở trạng thái `PENDING_APPROVAL`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/cancel/11`
- **Kết quả mong đợi:**
  - `canTransition(PENDING_APPROVAL, CANCELLED)` → TRUE
  - `trip.setStatus(CANCELLED)` (không qua `changeStatusToActive`)
  - DB: `status = 'CANCELLED'`
  - `flash[success]` = `"Hủy chuyến thành công!"`

---

### TC_FSM_022 — FSM: Chuyển trạng thái hợp lệ ACTIVE → DEPARTED và đồng bộ BusStatus

- **Mã TC:** TC_FSM_022
- **Tên Kịch Bản:** Chuyển chuyến từ `ACTIVE` sang `DEPARTED` — xe phải tự động chuyển sang `TRAVELING`
- **Điều kiện tiên quyết:**
  - Chuyến ID=1 ở trạng thái `ACTIVE`, được gắn xe ID=1 (đang `READY`)
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/update` với `tripId=1`, `status=DEPARTED`
- **Kết quả mong đợi:**
  - `canTransition(ACTIVE, DEPARTED)` → TRUE
  - `trip.setStatus(DEPARTED)`
  - **Đồng bộ BusStatus:** `newStatus == TripStatus.DEPARTED` → `trip.getBus().setStatus(BusStatus.TRAVELING)` → `busRepository.save(bus)`
  - DB kiểm tra 2 bảng:
    - `trips`: `status = 'DEPARTED'`
    - `buses` (row id=1): `status = 'TRAVELING'`
  - `flash[success]` = `"Cập nhật chuyến xe thành công!"`

---

### TC_FSM_023 — FSM: Chuyển trạng thái hợp lệ DEPARTED → COMPLETED và đồng bộ BusStatus

- **Mã TC:** TC_FSM_023
- **Tên Kịch Bản:** Chuyển chuyến từ `DEPARTED` sang `COMPLETED` — xe phải tự động chuyển về `READY`
- **Điều kiện tiên quyết:**
  - Chuyến ID=2 ở trạng thái `DEPARTED`, được gắn xe ID=2 (đang `TRAVELING`)
- **Các bước thực hiện:**
  1. `POST /admin/dispatch/status` với `tripId=2`, `newStatus=COMPLETED`
- **⚠️ Bước này ĐÃ ĐỔI (2026-08-11, lỗi #18).** Trước đây TC này đi qua
  `POST /admin/trip-management/trips/update`, nhưng form Sửa nay **từ chối mọi thao tác** trên chuyến
  `DEPARTED`, nên lối đó không còn. **Bảng Điều Hành là lối duy nhất còn phơi ra transition** — đúng
  chủ ý: một cửa cho đổi trạng thái (đã siết bằng allow-list `BOARD_ACTIONS` ở lỗi #10), một cửa cho
  sửa thông tin (chỉ mở trước khi xe lăn bánh). Đã kiểm 2026-08-11: bảng hiện **đủ 5/5** chuyến
  `DEPARTED` vì `findDispatchBoardTrips` **không có cận dưới thời gian**, nên không chuyến nào bị kẹt.
  **Kết quả mong đợi bên dưới KHÔNG đổi** — vẫn cùng một `updateTripStatus()`, cùng side-effect.
- **Kết quả mong đợi:**
  - `canTransition(DEPARTED, COMPLETED)` → TRUE
  - `trip.setStatus(COMPLETED)`
  - **Đồng bộ BusStatus:** `newStatus == TripStatus.COMPLETED` → `trip.getBus().setStatus(BusStatus.READY)` → `busRepository.save(bus)`
  - DB kiểm tra:
    - `trips`: `status = 'COMPLETED'`
    - `buses` (row id=2): `status = 'READY'` ← **quan trọng nhất**
  - Xe sẵn sàng được tái sử dụng cho chuyến tiếp theo
- **Ghi chú (lỗi #29, 2026-12-18):** `READY` chỉ khi xe **không còn** chuyến `DEPARTED` nào khác; còn thì xe giữ
  `TRAVELING` (odometer vẫn cộng) — xem TC_FSM_023a.

---

### TC_FSM_023a — Xe chưa về từ chuyến trước thì chưa Xuất phát chuyến sau; ghi bù chuyến sớm giữ xe `TRAVELING` (lỗi #29, ruling V3)

- **Mã TC:** TC_FSM_023a
- **Tên Kịch Bản:** Error + không-mời + regression — một xe, một chuyến trên đường
- **Điều kiện tiên quyết:** Xe X có hai chuyến `ACTIVE` không giao giờ: P (sớm) và Q (muộn). Chạy trên **bản sao**
- **Các bước thực hiện:**
  1. Bảng điều hành: Xuất phát P
  2. Xem Bảng điều hành; Xuất phát Q (bấm, hoặc POST tay `/admin/dispatch/status`)
  3. Form Sửa của Q: chọn trạng thái `DEPARTED`, Lưu
  4. Hoàn thành P; xem lại Bảng điều hành; Xuất phát Q
  5. Biến thể ghi bù: P và Q đều `ACTIVE`, Xuất phát Q trước, rồi Xuất phát và Hoàn thành P
- **Kết quả mong đợi:**
  - Bước 2: dòng của Q (và mọi chuyến sau của xe X trong cửa sổ) **không** có nút "Xuất phát" mà có nhãn "Xe chưa về";
    di chuột thấy lý do. POST tay → *"Không thể đổi trạng thái: Xe X vẫn đang chạy chuyến #P (xuất phát …): hãy Hoàn
    thành chuyến đó trước rồi mới cho xe chạy chuyến này."*; Q vẫn `ACTIVE`
  - Bước 3: cùng câu báo + *"Chưa có thay đổi nào được lưu."*; dòng chuyến Q không đổi (kiểm trước bước 1)
  - Bước 4: xe X `READY` (không còn chuyến nào đang chạy), Q có lại nút "Xuất phát" và xuất phát được
  - Bước 5: P xuất phát được (P khởi hành **trước** Q — ghi bù như job đêm làm); Hoàn thành P → xe X **giữ**
    `TRAVELING` vì Q còn đang chạy, odometer cộng km của P
  - Cuối mọi bước: câu bất biến *"chuyến `DEPARTED` mà xe không `TRAVELING`"* = 0 dòng
- **Đã chạy:** 2026-12-18 tối, bản sao DB thật lúc 16:33, cổng 8098, job đêm tắt: xe 14 (#51813 18:00 → #51815 06:00
  hôm sau) cho bước 1, 2, 4; xe 12 (#3340 quá hạn từ 22/09 → #51806 12:00 18/12, #51841 20/12) cho bước 2, 3 — hai
  nhãn "Xe chưa về", POST tay và form Sửa đều bị từ chối, MD5 của dòng #51806 không đổi
- **Tự động hoá:** `TripServiceStatusTransitionTest.departingWhileTheBusIsStillOnAnEarlierTrip_isRefusedAndChangesNothing`
  (chuyến sau và chuyến cùng giờ), `…afterTheEarlierTripIsCompleted_theLaterTripDeparts` (đối trọng),
  `…recordingAnEarlierTrip_whileALaterOneIsOnTheRoad_keepsTheBusTravelling` (bước 5),
  `…departRefusalReasons_marksOnlyTripsWhoseBusIsStillOnAnEarlierTrip` (dữ liệu cho nhãn)

---

### TC_FSM_023b — Xuất phát, Hoàn thành không sớm hơn 30 phút (lỗi #51)

- **Mã TC:** TC_FSM_023b
- **Tên Kịch Bản:** Error + không-mời + job đêm
- **Điều kiện tiên quyết:** Chạy trên **bản sao**; một chuyến `ACTIVE` còn vài giờ nữa mới đi, một chuyến còn dưới 30 phút
- **Các bước thực hiện:**
  1. Mở Bảng điều hành, xem dòng của hai chuyến
  2. POST tay `/admin/dispatch/status` với `newStatus=DEPARTED` cho chuyến thứ nhất
  3. Mở form Sửa của chuyến thứ nhất; POST tay form đó với `status=DEPARTED` và một giá vé khác
  4. Xuất phát chuyến thứ hai; xem lại dòng của nó; POST tay `newStatus=COMPLETED` ngay
  5. Khi còn dưới 30 phút nữa là tới giờ đến dự kiến, bấm Hoàn thành
  6. Bấm "Chạy ngay" ở khung Job đêm
- **Kết quả mong đợi:**
  - Bước 1: chuyến thứ nhất ghi "Xuất phát từ HH:mm dd/MM" (giờ đi trừ 30 phút), không có nút; chuyến thứ hai có nút Xuất phát
  - Bước 2: *"Không thể đổi trạng thái: Chưa tới giờ: …"*, chuyến vẫn `ACTIVE`, xe vẫn `READY`
  - Bước 3: ô trạng thái không có "Đã khởi hành", có câu nêu lý do; POST bị từ chối, giá vé **không** đổi
  - Bước 4: dòng ghi "Hoàn thành từ …"; POST bị từ chối, xe vẫn `TRAVELING`, odometer không đổi
  - Bước 5: chuyến `COMPLETED`, xe `READY`, odometer cộng đúng km của tuyến
  - Bước 6: mọi chuyến đã tới nơi được đóng như trước
- **Đã chạy:** 2026-12-26 trên bản sao DB thật (#51951, #51952, #51957, #51939)
- **Tự động hoá:** `TripTimingRuleTest`, `TripTimingScreensTest`, `TripServiceStatusTransitionTest`,
  `SimulatedOperationsTest.theNightlyClosing_isNotHeldBackByTheTimingRule_becauseItUsesItsOwnClock`

---

### TC_FSM_024 — FSM: Chuyển trạng thái ACTIVE → CANCELLED hợp lệ

- **Mã TC:** TC_FSM_024
- **Tên Kịch Bản:** Admin hủy chuyến đang ở `ACTIVE`
- **Điều kiện tiên quyết:** Chuyến ID=3 ở trạng thái `ACTIVE`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/cancel/3`
- **Kết quả mong đợi:**
  - `canTransition(ACTIVE, CANCELLED)` → TRUE
  - `trip.setStatus(CANCELLED)`, không đồng bộ BusStatus (chỉ DEPARTED mới trigger)
  - DB: `status = 'CANCELLED'`

---

### TC_FSM_025 — FSM: Chặn chuyển trạng thái COMPLETED → CANCELLED (Terminal State)

- **Mã TC:** TC_FSM_025
- **Tên Kịch Bản:** Admin cố hủy chuyến đã `COMPLETED` — FSM phải từ chối
- **Điều kiện tiên quyết:** Chuyến ID=5 ở trạng thái `COMPLETED`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/cancel/5`
- **Kết quả mong đợi:**
  - `canTransition(COMPLETED, CANCELLED)` → `switch(COMPLETED)` → `default -> false` → FALSE
  - `throw new IllegalStateException("Lỗi luồng vận hành: Không thể chuyển trạng thái chuyến xe từ [COMPLETED] sang [CANCELLED].")`
  - Controller catch `IllegalStateException` → `flash[error]` = `"Không thể hủy: Lỗi luồng vận hành: Không thể chuyển trạng thái chuyến xe từ [COMPLETED] sang [CANCELLED]."`
  - DB: trạng thái chuyến ID=5 KHÔNG thay đổi

---

### TC_FSM_026 — FSM: Chặn chuyển trạng thái COMPLETED → ACTIVE (Invalid Backward Transition)

- **Mã TC:** TC_FSM_026
- **Tên Kịch Bản:** Admin cố kích hoạt lại chuyến đã `COMPLETED`
- **Điều kiện tiên quyết:** Chuyến ID=6 ở trạng thái `COMPLETED`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/update` với `tripId=6`, `status=ACTIVE`
- **Kết quả mong đợi:**
  - `updateTripStatus(6, ACTIVE)` được gọi
  - `canTransition(COMPLETED, ACTIVE)` → FALSE
  - `throw new IllegalStateException("Lỗi luồng vận hành: Không thể chuyển trạng thái chuyến xe từ [COMPLETED] sang [ACTIVE].")`
  - Controller catch `IllegalStateException` → `flash[error]` = `"Không thể đổi trạng thái: Lỗi luồng vận hành: ..."`
  - Redirect về form edit, DB không thay đổi

---

### TC_FSM_027 — FSM: Chặn chuyển CANCELLED → ACTIVE (Terminal State)

- **Mã TC:** TC_FSM_027
- **Tên Kịch Bản:** Admin cố kích hoạt lại chuyến đã `CANCELLED`
- **Điều kiện tiên quyết:** Chuyến ID=7 ở trạng thái `CANCELLED`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/update` với `tripId=7`, `status=ACTIVE`
- **Kết quả mong đợi:**
  - `canTransition(CANCELLED, ACTIVE)` → `switch(CANCELLED)` → `default -> false` → FALSE
  - `throw new IllegalStateException(...)` với thông báo tương ứng
  - DB không thay đổi

---

### TC_FSM_028 — FSM: Chặn chuyển DEPARTED → ACTIVE (Invalid)

- **Mã TC:** TC_FSM_028
- **Tên Kịch Bản:** Admin cố chuyển ngược chuyến từ `DEPARTED` về `ACTIVE`
- **Điều kiện tiên quyết:** Chuyến ID=8 ở trạng thái `DEPARTED`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/update` với `tripId=8`, `status=ACTIVE`
- **Kết quả mong đợi:**
  - `canTransition(DEPARTED, ACTIVE)` → `switch(DEPARTED) → to==COMPLETED` chỉ TRUE với COMPLETED → FALSE
  - Ném `IllegalStateException`, DB không thay đổi

---

### TC_FSM_029 — FSM: Giữ nguyên trạng thái (Self-Transition)

- **Mã TC:** TC_FSM_029
- **Tên Kịch Bản:** Cập nhật chuyến mà không thay đổi trạng thái — FSM cho phép
- **Điều kiện tiên quyết:** Chuyến ID=1 ở trạng thái `ACTIVE`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/update` với `status=ACTIVE` (giữ nguyên)
- **Kết quả mong đợi:**
  - Trong controller: `existingTrip.getStatus() != newStatus` → FALSE → `updateTripStatus` KHÔNG được gọi
  - Chỉ `updateManualTrip` chạy → lưu thông tin chuyến bình thường
  - DB: trạng thái vẫn là `ACTIVE`

---

### TC_TRIP_040 — Sửa chuyến: Chặn MỌI thao tác sửa khi chuyến đã HOÀN THÀNH (lỗi #18)

- **Mã TC:** TC_TRIP_040
- **Tên Kịch Bản:** Admin sửa một chuyến đã `COMPLETED`
- **Điều kiện tiên quyết:** Chuyến ở `COMPLETED` *(đo 2026-08-11: **1.392** chuyến)*
- **Các bước thực hiện:**
  1. `GET /admin/trip-management/trips/edit/{id}`
  2. `POST /admin/trip-management/trips/update` với `busId` khác, **kèm một field cố tình sai** (ví dụ `price`)
- **Kết quả mong đợi:**
  - Bước 1 → **302**, `flash[error]` = `"Chuyến #{id} đã hoàn thành (COMPLETED). Dữ liệu lịch sử và
    báo cáo tài chính phải được giữ nguyên, không thể sửa."` — **soi gương câu của `deleteTrip()`**
  - Bước 2 → cùng câu đó, redirect về `/admin/trip-management/trips`
  - **DB: KHÔNG field nào bị ghi** — `editRefusalReason()` chặn trước mọi setter; `price` gửi sai
    không landing
  - Odometer của **cả hai** xe không đổi
- **Vì sao có TC này:** trước 2026-08-11, `deleteTrip()` **cấm xoá** chuyến `COMPLETED` kèm câu giải
  thích, trong khi **sửa mọi trường** của chính chuyến đó thì trót lọt và báo thành công — cấm cái ồn
  ào, thả cái im lặng. Tái hiện trên chuyến thật **2764**: đổi xe 23 → 10 báo thành công, `trips.bus_id`
  đổi thật, nhưng **180 km của tuyến vẫn nằm trên xe 23** ⇒ hai bản ghi nói ngược nhau, không gì phát
  hiện được. Đây là test hồi quy của lỗi #18.

---

### TC_TRIP_041 — Sửa chuyến: Chặn MỌI thao tác sửa khi chuyến ĐANG TRÊN ĐƯỜNG (lỗi #18, thay TC_FSM_030/031/032)

- **Mã TC:** TC_TRIP_041
- **Tên Kịch Bản:** Admin sửa một chuyến đang `DEPARTED`
- **Điều kiện tiên quyết:** Chuyến ở `DEPARTED` *(đo 2026-08-11: 5 chuyến)*
- **Các bước thực hiện:**
  1. Xem danh sách chuyến → **nút Sửa phải KHÔNG render**
  2. `GET /admin/trip-management/trips/edit/{id}` (gõ URL tay)
  3. `POST /admin/trip-management/trips/update` đổi `busId`, kèm `price` cố tình sai
- **Kết quả mong đợi:**
  - Bước 1: `0` link `trips/edit/{id}` trên trang danh sách
  - Bước 2 → **302** + `flash[error]` = `"Chuyến #{id} đang trên đường (DEPARTED). Không thể sửa chuyến
    đang vận hành — thông tin chuyến phải khớp với hành trình thực tế. Dùng Bảng Điều Hành để đánh dấu
    hoàn thành."`
  - Bước 3 → cùng câu đó; **DB không đổi field nào**, `Bus.status` của cả hai xe giữ nguyên
- **Ba lớp, chỉ lớp thứ ba là lớp chặn thật:** bước 1 và 2 là lớp **không-mời** (không cản được POST
  tự chế); bước 3 là lớp **chặn**. Cả ba đều phải xanh — chúng không thay thế cho nhau.
- **TC này THAY THẾ TC_FSM_030/031/032** (viết 2026-08-11 cho lỗi #14, khi luật còn là "chỉ khoá ô
  xe"). Chủ dự án chọn (a-đủ) cho #18 nên luật mới **mạnh hơn hẳn**: khoá cả chuyến chứ không chỉ một
  ô. Đặc biệt **TC_FSM_031 bị đảo ngược** — nó khẳng định "sửa chuyến `DEPARTED` mà giữ nguyên xe thì
  vẫn lưu được", đúng là hành vi mà (a-đủ) **cố ý bỏ đi**.
- **Kẽ mà bản sửa #14 không với tới, nay đã đóng:** đổi **`route`** của chuyến `DEPARTED` làm đổi số
  km cộng vào odometer lúc `COMPLETED` (`TripService:621-627` đọc `route.distanceKm` tại thời điểm
  hoàn thành, không phải lúc gán).

---

### TC_TRIP_042 — ĐỐI TRỌNG: chuyến CHƯA lăn bánh và chuyến ĐÃ HUỶ vẫn phải sửa được

- **Mã TC:** TC_TRIP_042
- **Tên Kịch Bản:** Bản sửa #18 không được đi quá tay thành "khoá mọi chuyến"
- **Điều kiện tiên quyết:** Có chuyến ở `PENDING_APPROVAL`, `ACTIVE` và `CANCELLED`
- **Các bước thực hiện:**
  1. `GET` form Sửa của từng trạng thái trên
  2. `POST /admin/trip-management/trips/update` trên một chuyến `ACTIVE`
- **Kết quả mong đợi:**
  - Bước 1 → **200**, form mở bình thường; nút Sửa **vẫn render** trên danh sách
  - Bước 2 → `flash[success]` = `"Cập nhật chuyến xe thành công!"`, DB ghi bình thường
- **Vì sao có TC này:** `CANCELLED` **cố ý** vẫn sửa được, vì `deleteTrip()` cũng cho **xoá**
  `CANCELLED` (*"đã kết thúc vòng đời"*) — code phải khớp chính sách **từng dòng**, không khớp đại
  khái. Thiếu TC này, một bản sửa quá tay (khoá luôn `CANCELLED`, hoặc khoá `ACTIVE`) sẽ không bị bắt.
- **Ranh giới nghiệp vụ đang được ghim:** chuyến sửa được **cho tới khi xuất phát**; sau khi xuất phát
  nó là **bản ghi**, không còn là kế hoạch.

---

### TC_TRIP_043 — Danh sách chuyến: chuyến chưa kết thúc luôn hiện, chuyến đã kết thúc chỉ trong cửa sổ ngày (QĐ-12, 2026-10-21)

- **Mã TC:** TC_TRIP_043
- **Tên Kịch Bản:** Trang danh sách không còn nạp cả lịch sử (~21 nghìn chuyến mô phỏng từ 2023)
- **Điều kiện tiên quyết:** Có chuyến `DEPARTED` khởi hành từ hơn 30 ngày trước, và chuyến `COMPLETED`
  khởi hành 10 ngày, 40 ngày và 100 ngày trước
- **Các bước thực hiện:**
  1. `GET /admin/trip-management/trips`
  2. `GET /admin/trip-management/trips/filter?status=&days=90`
  3. `GET /admin/trip-management/trips/filter?status=COMPLETED&days=7`
  4. `GET /admin/trip-management/trips/filter?status=DEPARTED&days=999`
- **Kết quả mong đợi:**
  - Bước 1: chuyến `DEPARTED` cũ **có**; `COMPLETED` 10 ngày trước **có**; 40 và 100 ngày trước
    **không**. Dòng ghi chú hiện *"…chỉ hiện nếu khởi hành trong 30 ngày gần nhất…"*; ô chọn ở
    "Đã kết thúc: 30 ngày gần nhất". Mới nhất lên đầu.
  - Bước 2: thêm chuyến 40 ngày trước; chuyến 100 ngày trước vẫn **không**.
  - Bước 3: chỉ chuyến `COMPLETED` trong 7 ngày gần nhất — lọc trạng thái **không** nạp lại lịch sử.
  - Bước 4: `days` lạ → dùng mặc định 30; mọi chuyến `DEPARTED` hiện bất kể ngày.
- **Từ 2026-12-25 (LD-10):** chuyến **đang mở bán** mặc định chỉ hiện 7 ngày tới — xem TC_TRIP_060. Chuyến chờ duyệt và đang chạy vẫn luôn hiện.
- **Tự động:** `TripServiceTripListTest` (5 test, đã thử làm hỏng biên `>=` và vế "chưa kết thúc" → đỏ).
- **Đo trên bản sao sinh lại (2026-10-21):** mặc định 462 chuyến / 1,76 MB; COMPLETED 90 ngày 1.274
  chuyến / 4,7 MB (trang nạp toàn bộ sẽ khoảng 80 MB).

---

### TC_TRIP_054 — Form Sửa chỉ mời người bước lưu nhận, và vẫn hiện kíp đang gán (🟣#3 trong `project_report.md`)

- **Mã TC:** TC_TRIP_054
- **Tên Kịch Bản:** Ô Tài xế chính, Tài xế phụ, Phụ xe của form Sửa dùng danh sách đã lọc của màn Duyệt tay
- **Điều kiện tiên quyết:** Có tài xế bị khoá, tài xế hết hạn bằng trước ngày khởi hành, tài xế bận ở chuyến giao
  giờ, và tài xế đã lái 6 giờ trong ngày (chuyến đang xét dài 4 giờ)
- **Các bước thực hiện:**
  1. `GET /admin/trip-management/trips/edit/{id}` của một chuyến `ACTIVE`
  2. Mở form Sửa của một chuyến `CANCELLED` mà tài xế chính nay bị khoá, phụ xe nay hết bằng
- **Kết quả mong đợi:**
  - Bước 1: người bị khoá, hết bằng, bận **không** có ở ô nào. Người đã lái 6 giờ **không** có ở ô Tài xế chính
    và Tài xế phụ (6 + 4 > 8) nhưng **có** ở ô Phụ xe (phụ xe không cầm lái — lỗi #13). Mọi người được mời đều
    được `validateStaffForTrip` nhận ở đúng vai đó.
  - Bước 2: người đang giữ vai vẫn hiện ở ô của **chính vai đó** (để ô chọn hiện đúng lựa chọn hiện tại, giống ô
    Xe), không hiện ở vai khác. Bấm Lưu thì bước lưu từ chối như trước.
- **Tự động:** `AdminTripManagementEditFormPeopleTest` (3 test, gọi thẳng `showEditTripForm` trong Spring
  context).

---

### NHÓM 3.4: XÓA MỀM CHUYẾN XE (Soft-Delete)

### TC_DEL_001 — Soft Delete: Chặn xóa chuyến đang ở trạng thái DEPARTED

- **Mã TC:** TC_DEL_001
- **Tên Kịch Bản:** Admin cố xóa chuyến đang `DEPARTED` (xe đang trên đường)
- **Điều kiện tiên quyết:** Chuyến ID=20 ở trạng thái `DEPARTED`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/delete/20`
- **Kết quả mong đợi:**
  - `switch(DEPARTED)` → `throw new IllegalStateException("Chuyến #20 đang trên đường (DEPARTED). Không thể xóa chuyến đang vận hành — sẽ phá vỡ hành trình thực tế và dữ liệu GPS.")`
  - Controller catch `IllegalStateException` → `flash[error]` = `"⛔ Không thể xóa: Chuyến #20 đang trên đường (DEPARTED). ..."`
  - DB: `is_deleted = false` KHÔNG thay đổi, bản ghi vẫn còn

---

### TC_DEL_002 — Soft Delete: Chặn xóa chuyến đã COMPLETED

- **Mã TC:** TC_DEL_002
- **Tên Kịch Bản:** Admin cố xóa chuyến đã `COMPLETED`
- **Điều kiện tiên quyết:** Chuyến ID=21 ở trạng thái `COMPLETED`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/delete/21`
- **Kết quả mong đợi:**
  - `switch(COMPLETED)` → `throw new IllegalStateException("Chuyến #21 đã hoàn thành (COMPLETED). Dữ liệu lịch sử và báo cáo tài chính phải được giữ nguyên, không thể xóa.")`
  - `flash[error]` = `"⛔ Không thể xóa: Chuyến #21 đã hoàn thành (COMPLETED). ..."`

---

### TC_DEL_003 — Soft Delete: Chặn xóa chuyến ACTIVE đã có vé bán

- **Mã TC:** TC_DEL_003
- **Tên Kịch Bản:** Admin cố xóa chuyến `ACTIVE` đã bán được vé
- **Điều kiện tiên quyết:** Chuyến ID=22: `status=ACTIVE`, `ticketsSold=5`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/delete/22`
- **Kết quả mong đợi:**
  - `switch(ACTIVE)` → `trip.getTicketsSold() = 5 > 0` → TRUE
  - `throw new IllegalStateException("Chuyến #22 đang ACTIVE và đã có 5 vé bán ra. Vui lòng dùng chức năng 'Hủy chuyến' thay vì xóa để hệ thống xử lý hoàn vé và thông báo cho hành khách.")`
  - `flash[error]` chứa thông báo hướng dẫn dùng tính năng "Hủy chuyến"

---

### TC_DEL_004 — Soft Delete: Cho phép xóa chuyến ACTIVE chưa bán vé

- **Mã TC:** TC_DEL_004
- **Tên Kịch Bản:** Admin xóa thành công chuyến `ACTIVE` chưa có vé bán
- **Điều kiện tiên quyết:** Chuyến ID=23: `status=ACTIVE`, `ticketsSold=0`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/delete/23`
- **Kết quả mong đợi:**
  - `switch(ACTIVE)` → `ticketsSold = 0` → KHÔNG throw exception
  - `tripRepository.delete(trip)` được gọi
  - **@SQLDelete kích hoạt:** SQL thực thi là `UPDATE trips SET is_deleted = true WHERE id = 23` (KHÔNG phải DELETE)
  - DB: `trips.is_deleted = true` cho row id=23
  - `flash[success]` = `"✅ Đã xóa chuyến xe #23 thành công."`
  - **Kiểm tra @SQLRestriction:** `GET /admin/trip-management/trips` → chuyến #23 KHÔNG xuất hiện trong danh sách (Hibernate tự thêm `WHERE is_deleted = false`)

---

### TC_DEL_005 — Soft Delete: Cho phép xóa chuyến PENDING_APPROVAL

- **Mã TC:** TC_DEL_005
- **Tên Kịch Bản:** Admin xóa mềm chuyến đang ở `PENDING_APPROVAL` (bản nháp máy/Admin)
- **Điều kiện tiên quyết:** Chuyến ID=24: `status=PENDING_APPROVAL`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/delete/24`
- **Kết quả mong đợi:**
  - `switch(PENDING_APPROVAL)` → `case PENDING_APPROVAL, CANCELLED -> { /* proceed */ }`
  - `tripRepository.delete(trip)` → `UPDATE trips SET is_deleted = true WHERE id = 24`
  - `flash[success]` = `"✅ Đã xóa chuyến xe #24 thành công."`
  - Chuyến #24 không xuất hiện trong bất kỳ SELECT nào (do `@SQLRestriction`)

---

### TC_DEL_006 — Soft Delete: Cho phép xóa chuyến CANCELLED

- **Mã TC:** TC_DEL_006
- **Tên Kịch Bản:** Admin dọn dẹp chuyến đã `CANCELLED`
- **Điều kiện tiên quyết:** Chuyến ID=25: `status=CANCELLED`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/delete/25`
- **Kết quả mong đợi:**
  - `switch(CANCELLED)` → cho phép xóa mềm
  - `UPDATE trips SET is_deleted = true WHERE id = 25` thực thi thành công
  - `flash[success]` hiển thị thành công

---

### TC_DEL_007 — Soft Delete: Báo lỗi khi Trip ID không tồn tại

- **Mã TC:** TC_DEL_007
- **Tên Kịch Bản:** Admin gọi xóa với Trip ID không tồn tại trong DB
- **Điều kiện tiên quyết:** Không có chuyến nào với ID=9999
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/delete/9999`
- **Kết quả mong đợi:**
  - `tripRepository.findById(9999L)` → `Optional.empty()`
  - `throw new EntityNotFoundException("Không tìm thấy chuyến xe #9999")`
  - Controller catch `EntityNotFoundException` → `flash[error]` = `"❌ Không tìm thấy chuyến xe #9999"`

---

### TC_DEL_008 — Cập nhật chuyến: Chặn khi totalSeats < ticketsSold

- **Mã TC:** TC_DEL_008
- **Tên Kịch Bản:** Admin cố cập nhật số ghế xuống thấp hơn số vé đã bán
- **Điều kiện tiên quyết:** Chuyến ID=1: `ticketsSold=37`, `totalSeats=40`
- **Các bước thực hiện:**
  1. `POST /admin/trip-management/trips/update` với `totalSeats=30` (< 37 vé đã bán)
- **Kết quả mong đợi:**
  - `updateManualTrip`: `existingTrip.getTotalSeats() = 30 < existingTrip.getTicketsSold() = 37` → TRUE
  - `throw new IllegalArgumentException("Tổng số ghế (30) không được nhỏ hơn số vé đã bán (37)!")`
  - `flash[error]` chứa thông báo tương ứng

---

### TC_TRIP_060 — Danh sách chuyến: chuyến đang mở bán hiện 7 ngày tới, chọn được 30 ngày hay tất cả (LD-10)

- **Mã TC:** TC_TRIP_060
- **Tên Kịch Bản:** Lịch 45 ngày có khoảng 800 chuyến sắp tới; danh sách không để chúng đẩy chuyến hôm nay xuống cuối
- **Điều kiện tiên quyết:** Lịch thường lệ đã đủ 45 ngày; có ít nhất một chuyến chờ duyệt khởi hành sau hơn 7 ngày
- **Các bước thực hiện:**
  1. `GET /admin/trip-management/trips`
  2. Chọn "Sắp chạy: 30 ngày tới", rồi "Sắp chạy: tất cả"; bấm liên kết "hiện tất cả" ở dòng ghi chú
  3. `GET /admin/trip-management/trips/filter?status=&ahead=999`
- **Kết quả mong đợi:**
  - Bước 1: không có chuyến `ACTIVE` nào khởi hành sau hôm nay + 7 ngày; dòng ghi chú nêu số chuyến đang ẩn và ngày cuối được hiện; chuyến chờ duyệt xa hơn 7 ngày **vẫn có**
  - Bước 2: số chuyến tăng dần; ở "tất cả" không còn dòng "Đang ẩn". Cửa sổ ngày của chuyến đã kết thúc giữ nguyên lựa chọn
  - Bước 3: `ahead` lạ → dùng mặc định 7

---

### TC_TRIP_044 — Giờ lái trong ngày của tài xế phụ trên chuyến có HAI tài xế phụ (lỗi #36)

- **Mã TC:** TC_TRIP_044
- **Tên Kịch Bản:** Luật ≤ 8 giờ lái/ngày chia đều giờ cho mọi người lái, kể cả khi chuyến có hai tài xế phụ
- **Điều kiện tiên quyết:** bản sao của DB thật. Chuyến Q `ACTIVE` ngày 22/11, 06:00–12:00 (6 giờ), tạo qua form: tài xế chính #10, tài xế phụ #6 và #7. Ba người lái, nên mỗi người đã lái **2 giờ** ngày đó. Không ai trong ba người có chuyến nào khác ngày 22/11
- **Các bước thực hiện:**
  1. `GET /api/admin/trips/available-resources?departure=2026-11-22T13:00:00&arrival=2026-11-22T19:00:00` (6 giờ) — đọc danh sách `drivers`
  2. Như bước 1 với `arrival=2026-11-22T19:30:00` (6,5 giờ)
  3. Tạo chuyến 22/11 13:00–19:30, tài xế chính #7
  4. Tạo chuyến 22/11 13:00–19:00, tài xế chính #6
- **Kết quả mong đợi:**
  - Bước 1: #6, #7, #10 **có** trong danh sách (2 + 6 = 8 ≤ 8)
  - Bước 2: cả ba **không** có (2 + 6,5 = 8,5 > 8)
  - Bước 3: ⛔ *"Tài xế chính … đã được phân công lái 2.0h trong ngày 2026-11-22, thêm chuyến này (6.5h) sẽ vượt 8h/ngày!"*
  - Bước 4: `"Tạo chuyến xe thành công!"`
- **Đã chạy:** 2026-11-17 trên bản sao (`busmanagement_test`, cổng 8098), cả hai bản code, cùng dữ liệu.
  - **Code sửa:** đúng như trên.
  - **Code đã commit `d973419` (trước bản sửa):**
    - bước 1 chỉ mời #7;
    - bước 2 **mời #7**;
    - bước 3 báo *"3.0h"*;
    - bước 4 bị **từ chối nhầm** (*"3.0h … (6.0h) sẽ vượt 8h/ngày"*).
- **Tự động hoá:** `TripServiceAvailabilityContextTest.drivingHours_ofEveryDriverOnATripWithTwoCoDrivers_isTheTripSharedByThree`

---

### TC_TRIP_045 — Lịch thường lệ: tạo 7 ngày cho 3 cặp tuyến, xe và kíp đứng đúng bến (route pairs CT6)

- **Mã TC:** TC_TRIP_045
- **Tên Kịch Bản:** Admin bấm "Tạo lịch" ở `/admin/timetable`; mọi khung 06/12/18 của 6 tuyến có chuyến, mỗi xe chạy đúng vòng
- **Điều kiện tiên quyết:** DB thật hay bản sao, chưa có chuyến chính nào từ 20/11 tới 26/11. 5 chuyến demo `DEPARTED` đã đóng (CM-22)
- **Các bước thực hiện:**
  1. `GET /admin/timetable` — đọc bảng "Cặp tuyến có lịch"
  2. `POST /admin/timetable/generate` với `from=2026-11-20`, `days=7`
  3. Đọc kết quả trên trang, rồi chạy phép kiểm SQL độc lập (vị trí lúc khởi hành tính từ chuyến gần nhất tới nơi, chồng giờ ±1 giờ / ±30 phút, giờ lái theo ngày, km bảo trì, số ghế, giá)
- **Kết quả mong đợi:**
  - Bước 1: 3 cặp (#2 ↔ #12, #5 ↔ #13, #10 ↔ #11), giờ 06:00 · 12:00 · 18:00, giá 300.000 / 180.000 / 100.000đ, không tuyến nào bị loại
  - Bước 2: flash *"Đã xếp lịch 20/11/2026 → 26/11/2026: 125 chuyến mở bán, 1 chuyến chờ phân công xe."*; bảng "Đã có lịch" 18 / 18 cho mỗi ngày 20–26/11
  - Bước 3: mọi phép kiểm 0 vi phạm. Chuyến mở bán: `ACTIVE`, có `sale_opened_at`, số ghế = sức chứa xe. Mỗi cặp chạy đúng loại xe gợi ý: Vũng Tàu 2 Limousine/ngày, Cần Thơ 2 Ghế ngồi, Đà Lạt 4 Giường nằm
- **Đã chạy:** 2026-11-19, trên bản sao `busmanagement_ct6` (cổng 8098) rồi trên DB thật (cổng 8099, có sao lưu `busmanagement_2026-11-19_truoc-CT6.sql`): đúng như trên ở cả hai, 19,6 s và 21,2 s. Ví dụ ngày 21/11: Vũng Tàu, 29A-001.10 và 11A-111.11 thay nhau chạy cả 6 chuyến; Đà Lạt, 29A-001.14 đi 06:00, về 18:00
- **Tự động hoá:** `RegularTimetableServiceTest.aDayOfThePair_formsTheBusLoopsByItself_andTheFarEndStartsWithAPendingTrip`, `…maintenanceCountsTheKmAlreadyPlanned_notOnlyTheTripAtHand`, `…aBusOnTheRoadToday_isScheduledForTomorrow_butAnUnexplainedTravelingFlagIsNot`

---

### TC_TRIP_061 — Lịch thường lệ 45 ngày: job đêm lấp đủ, đêm sau chỉ thêm một ngày (LD-1, LD-5)

- **Mã TC:** TC_TRIP_061
- **Tên Kịch Bản:** Happy path — lên lịch và bán vé trước 45 ngày, mỗi xe có nhiều ngày bảo trì
- **Điều kiện tiên quyết:** **Bản sao** DB thật, `dispatch.nightly.simulate-operations=true`, lịch đang có 7 ngày
- **Các bước thực hiện:**
  1. Bấm "Chạy ngay" ở `/admin/analytics/recommendation`; mở `/admin/timetable`
  2. Đêm sau, chạy lại
  3. Chạy phép kiểm SQL độc lập trên mọi chuyến sắp tới: trùng xe, trùng người, chuỗi vị trí, km giữa hai lần bảo trì, chuyến chạm ngày bảo trì, giờ lái trong ngày
- **Kết quả mong đợi:**
  - Bước 1: mọi ngày từ hôm nay tới D+45 đủ 18 / 18 khung; thẻ "Ngày bảo trì dự kiến" có nhiều dòng cho cùng một xe. Lần đầu mất vài phút, vì job xếp bù từng ngày và mở vòng tăng cường của ngày đó trước khi sang ngày kế (LD-11)
  - Bước 2: chỉ thêm 18 chuyến của ngày D+45 mới
  - Bước 3: 0 vi phạm
- **Tự động hoá:** `RegularTimetableServiceTest`, `TripServiceMaintenancePlanTest` (ba test về nhiều ngày), `BusMaintenanceDaysTest`; xếp bù từng ngày: `NightlyDispatchServiceTest`, `ForecastLoopServiceTest`

---

### TC_TRIP_046 — Lịch thường lệ: bấm lại không tạo trùng; chuyến tạo tay và chuyến đã hủy giữ khung (CM-18)

- **Mã TC:** TC_TRIP_046
- **Tên Kịch Bản:** Bấm "Tạo lịch" lần hai cho cùng các ngày
- **Điều kiện tiên quyết:** đã làm TC_TRIP_045
- **Các bước thực hiện:**
  1. `POST /admin/timetable/generate` với `from=2026-11-20`, `days=7` lần nữa
- **Kết quả mong đợi:**
  - *"… 0 chuyến mở bán, 0 chuyến chờ phân công xe."*; *"126 khung đã có chuyến"*; số chuyến trong DB không đổi
  - Một chuyến chính Admin tạo tay lúc 06:15 giữ khung 06:00; một chuyến đã hủy giữ khung của nó; chuyến tăng cường 12:30 **không** giữ khung 12:00
- **Đã chạy:** 2026-11-19 trên bản sao: 0 / 0, bỏ qua 126 khung, 2,4 s. Phần chuyến tạo tay / đã hủy / tăng cường khoá bằng test
- **Tự động hoá:** `RegularTimetableServiceTest.pressingTheButtonAgain_createsNothing`, `…aManualTrip_orACancelledOne_keepsItsSlot_butAnExtraTripDoesNot`

---

### TC_TRIP_062 — Luật 2 ngày nghỉ mỗi tháng: ô chọn không mời, bấm lưu bị từ chối (LD-13, lỗi #49)

- **Mã TC:** TC_TRIP_062
- **Điều kiện tiên quyết:** Một người đã có việc mọi ngày của một tháng sắp tới trừ đúng 2 ngày (bảng "Ngày nghỉ" ở `/admin/analytics`, tab Tài xế, ghi 2 ngày cho tháng đó)
- **Các bước và kết quả mong đợi:**
  1. Form Tạo hoặc Sửa một chuyến vào **ngày nghỉ** của người đó → ô chọn tài xế và phụ xe không có tên họ
  2. Gửi thẳng yêu cầu lưu với id của họ → "Lỗi: …không còn đủ 2 ngày nghỉ trong tháng…", không chuyến nào được lưu; vai phụ xe cũng vậy
  3. Chuyến thứ hai vào **ngày họ đã có việc**, không trùng giờ, chưa quá 8 giờ lái → lưu được
  4. Sửa giá một chuyến của người đang **thiếu** ngày nghỉ, giữ người và ngày → lưu được; dời chuyến đó sang ngày khác → bị từ chối
  5. `/admin/analytics/driver-recommendation?date=<ngày nghỉ của họ>` → không có tên họ; ô "Cần giữ ngày nghỉ" đếm thêm một
- **Tự động hoá:** `RestDayRuleTest`, `TripServiceRestDayTest`

---

### TC_TRIP_063 — Nút "Chia lại ngày nghỉ" (LD-13)

- **Mã TC:** TC_TRIP_063
- **Điều kiện tiên quyết:** `/admin/timetable`, thẻ "Ngày nghỉ của kíp" báo có người thiếu ngày nghỉ trong một tháng của lịch
- **Các bước và kết quả mong đợi:**
  1. Bấm "Chia lại ngày nghỉ" → câu báo nêu bao nhiêu người thiếu, bao nhiêu chuyến đổi người; ai không giúp được thì được nêu tên
  2. So trước và sau: xe, giờ, giá, số vé, trạng thái không đổi; chuyến trong 72 giờ tới, chuyến tăng cường và chuyến chờ duyệt giữ nguyên người
  3. Người nhận việc cũng còn đủ 2 ngày nghỉ
  4. Bấm lần nữa → "Mọi người đã đủ ngày nghỉ, không cần đổi ai."
  5. Bấm trong lúc đang xếp lịch → bị từ chối, không đổi gì
- **Tự động hoá:** `RestDayServiceTest`, `RegularTimetableServiceTest.aWholeMonthIsStaffed_andTheRestDaysRotate`

---

### TC_TRIP_056 — Form Sửa: đổi xe thì số ghế theo xe mới (lỗi #47)

- **Mã TC:** TC_TRIP_056
- **Tên Kịch Bản:** Happy path + Edge — đổi sang xe lớn hơn, nhỏ hơn, và xe không đủ chỗ cho vé đã bán
- **Điều kiện tiên quyết:** Một chuyến `ACTIVE` xe 22 chỗ, 22 ghế, đã bán vài vé; một chuyến đã bán trên 22 vé
- **Các bước thực hiện:**
  1. Mở form Sửa chuyến thứ nhất, đổi sang xe 50 chỗ, rồi chọn lại xe cũ, rồi lại xe 50 chỗ; Lưu
  2. Đổi sang một xe 50 chỗ khác nhưng gõ số ghế 22; Lưu; mở lại và Lưu lần nữa
  3. Mở form Sửa chuyến thứ hai, xem danh sách xe
- **Kết quả mong đợi:**
  - Bước 1: ô số ghế lần lượt là 50, 22, 50; lưu 50 ghế, không có lời nhắc
  - Bước 2: lưu được, kèm nhắc *"Xe … có 50 chỗ nhưng chuyến chỉ mở bán 22 ghế…"*; lần lưu sau không đổi xe nên không nhắc
  - Bước 3: không có xe 22 chỗ nào
- **Đã chạy:** 2026-12-23 trên bản sao DB thật (#51942, #51935, #51909)
- **Tự động hoá:** `TripServiceSeatCapacityTest.changingToABiggerBus_withoutChangingTheSeats_isSavedWithAWarning`, `…noSeatWarning_whenTheSeatsFillTheNewBus_orTheBusIsUnchanged_orItsCapacityIsUnknown`, `…theBusList_leavesOutBusesSmallerThanTheTicketsSold_butKeepsAnExactFit`

### TC_TRIP_057 — Đổi xe lượt đi: hộp nhắc lượt về, "Đổi ngay" / "Để sau"

- **Mã TC:** TC_TRIP_057
- **Tên Kịch Bản:** Happy path + Edge — xe mới chạy được lượt về; xe mới không chạy được; để sau rồi đổi tiếp
- **Điều kiện tiên quyết:** Chuyến đi và chuyến về `ACTIVE` cùng xe A; xe B, C chạy được cả hai; xe D có ngày bảo trì dự kiến đúng ngày chuyến về
- **Các bước thực hiện:**
  1. Sửa chuyến đi: xe A → B, Lưu; bấm "Để sau"; tải lại trang
  2. Sửa chuyến đi: xe B → C (50 chỗ), Lưu; bấm "Đổi ngay"
  3. Ở một cặp chuyến khác: đổi chuyến đi sang xe D, Lưu; bấm "Chọn xe khác", chọn một xe chạy được, Lưu; bấm "Đổi ngay"
  4. Gửi lại POST "Đổi ngay" của bước 2; gửi một mã hỏng
- **Kết quả mong đợi:**
  - Bước 1: hộp nêu chuyến về, xe A, "Đổi sang xe B?". "Để sau": hộp đóng, chuyến về không đổi, mang nhãn "⚠ Xe không ở bến đi" cả sau khi tải lại
  - Bước 2: hộp vẫn tìm ra chuyến về còn ghi xe A, báo số ghế 22 → 50. "Đổi ngay": chuyến về xe C, 50 ghế, kíp, giờ, giá giữ nguyên; hết nhãn
  - Bước 3: hộp không có nút "Đổi ngay", nêu lý do bảo trì; "Chọn xe khác" mở form Sửa của **chuyến đi**; chọn lại xong thì đổi được
  - Bước 4: cả hai bị từ chối "Chưa đổi được: …", không chuyến nào đổi
- **Đã chạy:** 2026-12-23 trên bản sao DB thật bằng trình duyệt (#51917/#51924, #51923/#51930)
- **Tự động hoá:** `TripFollowUpServiceTest` — `anotherBusOnTheWayOut_…`, `theBusIsReplacedTwice_…`, `aBusThatCannotRunTheReturn_…`, `aMaintenanceDayBetweenTheTwoTrips_…`, `theKilometresOfBothTripsCount_…`, `aBusTooSmallForTheTicketsSold_…`, `aBusOrPersonExpectedAtTheFarStationAfterwards_…`, `aStaleOrBrokenClick_changesNothing`

### TC_TRIP_058 — Đổi người: người mới nhận đúng vai ở chuyến sau của người cũ

- **Mã TC:** TC_TRIP_058
- **Tên Kịch Bản:** Happy path + Edge — tài xế về bằng xe khác; hai người đổi vai; bỏ một người
- **Điều kiện tiên quyết:** Chuyến Miền Đông → Đà Lạt `ACTIVE`; xe về chiều cùng ngày với kíp khác, tài xế P về sáng hôm sau bằng xe khác
- **Các bước thực hiện:**
  1. Sửa chuyến lên: tài xế P → X, Lưu; bấm "Đổi ngay"
  2. Ở một chuyến khác: đổi chỗ tài xế chính và phụ xe cho nhau, Lưu
  3. Ở một chuyến khác: bỏ trống Phụ xe, Lưu
- **Kết quả mong đợi:**
  - Bước 1: hộp chỉ vào chuyến về **của P** (xe khác), không phải chuyến về của xe. Đổi xong X ở đúng vai của P trên chuyến đó, xe và người khác giữ nguyên
  - Bước 2: không có hộp nào
  - Bước 3: hộp nói không có ai thay, nút "Sửa chuyến #…" mở chuyến đang thiếu người
- **Đã chạy:** 2026-12-23 trên bản sao DB thật bằng trình duyệt (bước 1: #51909/#51931; bước 2: #51943). Bước 3 chỉ có test tự động
- **Tự động hoá:** `TripFollowUpServiceTest` — `anotherDriver_…`, `theDriverReturnsOnAnotherBus_…`, `bothPeopleReplaced_…`, `thePersonIsReplacedTwice_…`, `aBusyPerson_isRefused_…`, `nothingIsAsked_…`

### TC_TRIP_059 — Danh sách chuyến: nhãn "⚠ không ở bến đi"

- **Mã TC:** TC_TRIP_059
- **Tên Kịch Bản:** Edge — nhãn khớp luật vị trí, im lặng khi không biết
- **Điều kiện tiên quyết:** Chuyến đi và chuyến về cùng xe, cùng kíp; một chuyến dùng xe chưa có bến nhà và chưa chạy lần nào
- **Các bước thực hiện:** Hủy chuyến đi; mở danh sách chuyến, không lọc rồi lọc `ACTIVE`
- **Kết quả mong đợi:**
  - Chuyến về mang nhãn ở cột Phương Tiện và cột Tài Xế Chính; rê chuột thấy đang ở bến nào. Hai cách xem cho cùng nhãn
  - Xe không rõ đang ở đâu thì không có nhãn; chuyến đã qua ngày không có nhãn
- **Tự động hoá:** `TripFollowUpServiceTest.theLabels_agreeWithTheLocationRule_andStaySilentWhenTheLocationIsUnknown`

### TC_TRIP_055 — Lịch thường lệ: bấm "Tạo lịch" hai lần liền, hay bấm lúc job đêm đang xếp lịch — mỗi khung đúng một chuyến chính (lỗi #42)

- **Mã TC:** TC_TRIP_055
- **Tên Kịch Bản:** Hai lần xếp lịch chạy chồng nhau
- **Điều kiện tiên quyết:** **Bản sao** DB thật, app tắt job đêm (`-Ddispatch.nightly.enabled=false`); các ngày được chọn
  chưa có chuyến chính
- **Các bước thực hiện:**
  1. Gửi hai `POST /admin/timetable/generate` cùng `from`, `days`, cách nhau khoảng 0,3 giây (lần đầu chạy mất cỡ nửa phút)
  2. Trên trình duyệt: bấm "Tạo lịch" một lần, nhìn nút
- **Kết quả mong đợi:**
  - Request đầu: kết quả lần xếp như TC_TRIP_045
  - Request thứ hai: `flash[error]` "Lỗi: Đang có một lần xếp lịch khác…", không tạo chuyến nào
  - SQL: mỗi khung (tuyến, ngày, giờ) có **đúng một** chuyến chính (`is_extra_trip = 0`); không xe, không tài xế nào có
    hai chuyến cùng giờ đi
  - Bước 2: nút bị khoá và đổi chữ thành "Đang xếp lịch…" cho tới khi trang kết quả hiện
  - Job đêm (bước lịch) gặp lúc nút đang chạy thì **chờ**, không bị từ chối; xong thì bỏ qua các khung đã có chuyến
- **Trước bản sửa:** đo trên bản sao ngày 2026-12-18, hai request cách 0,3 giây: cả 36 khung có hai chuyến chính, cùng
  xe, cùng tài xế, cùng giờ
- **Tự động hoá:** `RegularTimetableLockTest` (giữ lần xếp thứ nhất giữa lúc tạo chuyến: nút bị từ chối, job chờ, cuối
  cùng mỗi khung một chuyến chính). `NightlyDispatchServiceTest` khoá việc job đi qua `generateWaiting`

---

### TC_TRIP_047 — Lịch thường lệ: bến xa chưa có xe → chuyến chờ duyệt chưa có xe, Admin chọn tay (CM-17)

- **Mã TC:** TC_TRIP_047
- **Tên Kịch Bản:** Khung Vũng Tàu → Miền Đông 06:00 ngày đầu, khi chưa xe nào đứng ở Vũng Tàu
- **Điều kiện tiên quyết:** như TC_TRIP_045, trước bước 2
- **Các bước thực hiện:**
  1. Làm TC_TRIP_045 bước 2
  2. `GET /admin/trips/pending`, rồi `GET /admin/trips/approve/{id}` của chuyến đó
  3. `POST /admin/trips/approve` với một Limousine đang ở Miền Đông và một tài xế trong danh sách
- **Kết quả mong đợi:**
  - Bước 1: chuyến `PENDING_APPROVAL` không xe, không tài xế, 22 ghế tạm; trang kết quả ghi lý do *"Không có xe nào sẵn sàng / … / đang ở bến xuất phát …"* và có nút "Xem & phân công"
  - Bước 2: hàng chờ có nhãn *"📅 Chuyến thường lệ"*; màn Duyệt ghi *"Phê duyệt chuyến thường lệ"*, mời mọi xe hợp lệ, xe ở Miền Đông kèm *"⚠ đang ở Bến xe Miền Đông"*
  - Bước 3: *"✅ Chuyến xe #… đã được phân công và kích hoạt thành công!"*; chuyến `ACTIVE`, 22 ghế theo xe được chọn (#26)
- **Đã chạy:** 2026-11-19 trên bản sao: #51360, duyệt bằng 29A-001.12 → `ACTIVE`, 22 ghế. Trên DB thật, #51360 (cùng khung) **để chờ duyệt** cho chủ dự án tự chọn xe
- **Tự động hoá:** `RegularTimetableServiceTest.aDayOfThePair_formsTheBusLoopsByItself_andTheFarEndStartsWithAPendingTrip` (phần chuyến chờ duyệt)

---

### TC_TRIP_048 — Lịch thường lệ: đầu vào sai và cặp tuyến không hợp lệ (CM-6, CM-21)

- **Mã TC:** TC_TRIP_048
- **Tên Kịch Bản:** Ngày bắt đầu ở quá khứ, số ngày ngoài 1…14, tuyến thiếu chiều ngược
- **Điều kiện tiên quyết:** —
- **Các bước thực hiện:**
  1. `POST /admin/timetable/generate` với `from` = hôm qua
  2. Như trên với `days=0`, rồi `days=15`
  3. Cấu hình `backfill.route-ids` chỉ có một chiều của một cặp, mở `/admin/timetable`
- **Kết quả mong đợi:**
  - Bước 1: *"Lỗi: Ngày bắt đầu … đã qua — lịch chỉ tạo cho hôm nay trở đi."*, không chuyến nào được tạo
  - Bước 2: *"Lỗi: Số ngày phải từ 1 đến 14."*
  - Bước 3: khung cảnh báo *"Tuyến trong cấu hình nhưng không xếp được lịch"* ghi rõ lý do; tuyến đó không có chuyến
- **Đã chạy:** chưa chạy tay; khoá bằng test
- **Tự động hoá:** `RegularTimetableServiceTest.theInputIsChecked_andPastSlotsOfTodayAreSkipped`, `…aRouteWithoutItsReverse_orWithTwoOfThem_isNotScheduled_andThePageSaysWhy`, `RouteServiceReverseRouteTest` (3 test)


### TC_TRIP_049 — Lịch thường lệ đặt ngày bảo trì ở bến nhà (route pairs CT7d, CM-25 cách M1)

- **Mã TC:** TC_TRIP_049
- **Tên Kịch Bản:** Happy path — xe sắp chạm mốc 90% theo lịch được nghỉ một ngày, hôm sau chạy lại
- **Điều kiện tiên quyết:** **Bản sao** DB thật, lịch 20–26/11 đã có (xe giường nằm 29A-001.14 đã cam kết 4.200 km, km thật 230)
- **Các bước thực hiện:**
  1. `/admin/timetable`, "Tạo lịch" từ 27/11, 7 ngày
  2. Xem bảng "ngày bảo trì vừa xếp", thẻ "Ngày bảo trì dự kiến", cột "🔧 bảo trì" của bảng "Đã có lịch"
  3. Mở `/admin/analytics/pair-plan?date=` ngày bảo trì
- **Kết quả mong đợi:**
  - Chỉ xe **đúng loại** của tuyến, **đang ở bến nhà**, mà chỉ luật km chặn mới được đặt ngày; ngày đó xe không chạy chuyến nào; từ hôm sau xe được lấy lại trước (km tính từ 0)
  - Xe sát / quá hạn theo km thật (51B-001.16, 51B-001.17) **không** được đặt ngày
  - Trang kế hoạch cặp tuyến ghi "Bảo trì ở bến nhà ngày này: …"
  - Phép kiểm độc lập (`check_maint.py`): 0 chuyến đẩy km ≥ 90% (có tính lại từ 0 sau ngày bảo trì), 0 chuyến chạm ngày bảo trì
- **Đã chạy:** 2026-11-23 trên bản sao `busmanagement_cm25b`: 125 mở bán + 1 chờ phân công (code trước CT7d: 121 + 5); 3 ngày bảo trì — 29A-001.14 ngày 27/11 (4.430 km tính cả lịch), .03 ngày 29/11 (3.900), .04 ngày 30/11 (4.000); cặp Đà Lạt 29/42 chuyến giường nằm (trước: 9/42). 2026-11-25 **trên DB thật** (chủ dự án, sau sao lưu `busmanagement_2026-11-24_truoc-lich-27-11.sql`): cùng kết quả từng số — 125 + 1, cùng 3 ngày, Đà Lạt 29 giường nằm / 12 Limousine / 1 chờ, 0 chuyến chạm ngày bảo trì; trang xe, form xe, Lịch thường lệ, Kế hoạch cặp tuyến hiện đúng 3 ngày
- **Tự động hoá:** `TripServiceMaintenancePlanTest.theTimetablePlansAMaintenanceDayAtHome_andTheBusRunsAgainTheDayAfter`, `…aBusAlreadyInTheWarningZoneNow_isNotPlannedByTheTimetable`, `RegularTimetableServiceTest.maintenanceCountsTheKmAlreadyPlanned_notOnlyTheTripAtHand`

### TC_TRIP_050 — Ngày bảo trì chặn phân công tay; máy chỉ cho xe rời bến nhà khi về được (CT7d)

- **Mã TC:** TC_TRIP_050
- **Tên Kịch Bản:** Error/Edge — R1 ở cổng kiểm tra, R4 ở máy
- **Điều kiện tiên quyết:** Sau TC_TRIP_049 trên bản sao; một chuyến chờ phân công trong ngày bảo trì của một xe
- **Các bước thực hiện:**
  1. Mở màn Duyệt của chuyến đó, xem ô chọn xe
  2. Gửi POST `/admin/trips/approve` với đúng xe đang bảo trì
- **Kết quả mong đợi:**
  - Bước 1: ô chọn **không** mời xe đang bảo trì hôm đó
  - Bước 2: *"⛔ Vi phạm ràng buộc: Xe … có lịch bảo trì dự kiến ngày dd/MM/yyyy ở bến nhà (do Lịch thường lệ xếp) — không xếp chuyến nào chạm vào ngày đó. …"*; chuyến vẫn chờ duyệt
  - Chuyến khởi hành SAU ngày bảo trì được nhận dù km thật + km tuyến ≥ 90% (km tính từ 0)
  - Máy (lịch, màn Đề xuất, job 10 giây) không cho một xe rời bến nhà nếu đi rồi về chạm 90%; người chọn thì vẫn chỉ xét chuyến đang lưu
- **Đã chạy:** 2026-11-23 trên bản sao: chuyến #51493 (Đà Lạt → Miền Đông 12:00 27/11) với xe 29A-001.14 → bị từ chối đúng câu trên. Xe kẹt ở bến xa: 5 với code trước CT7d → 1 (29A-001.15, kẹt từ lịch 20–26/11 tạo trước CT7d). 2026-11-25 trên DB thật, ý "người chọn chỉ xét chuyến đang lưu": chủ dự án duyệt #51493 bằng 29A-001.15 — cổng cho qua (km thật 220 + 300), dù tính cả lịch là 4.720 km ≥ 4.500 nên máy không chọn xe này; sau đó 0 xe kẹt
- **Tự động hoá:** `TripServiceMaintenancePlanTest.aMaintenanceDayBlocksTheBusForEveryone_…`, `…theMachineSendsABusAwayFromHome_onlyIfItCanComeBackBelowTheMark`, `…theRecommendationContext_countsTheKmAlreadyCommitted`, `…committedKm_fromTheContext_equalsTheDatabaseSum_beforeAndAfterAPlannedDay`

---

### TC_TRIP_051 — Vận hành mô phỏng: khung đã chạy xong được đóng với số khách mô phỏng, chuyến chính trước, qua FSM (CT8a, CM-23 V4)

- **Mã TC:** TC_TRIP_051
- **Tên Kịch Bản:** Happy path — job đêm đóng một khung mà mọi chuyến đã tới nơi
- **Điều kiện tiên quyết:** Tuyến thuộc lịch thường lệ. Khung 06:00 hôm qua có chuyến chính 22 ghế và một chuyến tăng cường 06:30 40 ghế, cả hai `ACTIVE`, đã qua giờ tới. `dispatch.nightly.simulate-operations=true`
- **Các bước thực hiện:**
  1. Bấm "Chạy ngay" ở `/admin/analytics/recommendation`, hoặc khởi động app và chờ lần chạy bù
- **Kết quả mong đợi:**
  - Số khách của khung = `HistorySimulation.demand`, cùng hạt giống 20261021 với lịch sử. Chạy lại cho cùng ngày thì ra cùng số
  - Chuyến chính nhận min(khách, 22); phần còn lại sang chuyến tăng cường, tối đa 40. Không chuyến nào thấp hơn số vé đã gõ tay; khách của chuyến đã `COMPLETED` trong khung được trừ trước
  - Cả hai đi `ACTIVE → DEPARTED → COMPLETED` qua `updateTripStatus`: xe `READY`, odometer cộng quãng đường tuyến
  - Khung "Job đêm" ghi số chuyến đã đóng và số vé mô phỏng
- **Đã chạy:** 2026-11-25, bản sao `busmanagement_ct8`: lần khởi động đầu đóng 89 chuyến 20–24/11 với 2.489 vé mô phỏng; phép kiểm chuỗi vị trí và `check_maint.py` 0 vi phạm. DB thật, khi chủ dự án khởi động lại app: chuyến 20–25/11 nay có 93 hoàn thành, 14 mở bán, 1 hủy
- **Tự động hoá:** `SimulatedOperationsTest.aFinishedSlot_isClosedWithTheSimulatedDemand_mainTripFirst_throughTheStateMachine` (đã thay ở P9-4, xem dưới)
- **Sửa ở Phase 9 P9-4 (2026-12-02):** bước đóng khung **thôi rót** số khách mô phỏng. Khách ảo đã đặt dần trong 7 ngày mở bán (TC_BK_008), nên mỗi chuyến giữ đúng số vé đã đặt (khách ảo + quầy), chỉ đi hết FSM; hai gạch đầu dòng đầu của "Kết quả mong đợi" chỉ còn đúng cho lịch sử trước P9-4. Ca mới: TC_BK_010; test tự động nay là `SimulatedOperationsTest.aFinishedSlot_isClosedWithExactlyTheTicketsBooked_throughTheStateMachine`

---

### TC_TRIP_052 — Vận hành mô phỏng không đụng tới khung chưa xong, tuyến khác, giờ ngoài khung; chuyến chờ duyệt quá giờ bị hủy (CT8a)

- **Mã TC:** TC_TRIP_052
- **Tên Kịch Bản:** Error/Edge — những gì job đêm phải để yên
- **Điều kiện tiên quyết:**
  - (a) khung 18:00 hôm qua có một chuyến chưa tới nơi (giờ đến sau lúc chạy);
  - (b) một chuyến hôm qua trên tuyến ngoài lịch thường lệ;
  - (c) một chuyến hôm qua khởi hành 09:15, giờ 9 không phải giờ khung 06/12/18;
  - (d) một chuyến `PENDING_APPROVAL` đã qua giờ khởi hành.
- **Các bước thực hiện:**
  1. Chạy job (nút "Chạy ngay")
- **Kết quả mong đợi:**
  - (a) chuyến giữ `ACTIVE`; khung được đếm là "chờ lần sau" — không đóng nửa khung
  - (b), (c) giữ `ACTIVE`
  - (d) → `CANCELLED` qua FSM; khung "Job đêm" ghi số chuyến chờ duyệt đã hủy
- **Tự động hoá:** `SimulatedOperationsTest.unfinishedSlots_otherRoutes_andOffSlotHours_areLeftAlone_whilePastPendingTripsAreCancelled`

---

### TC_TRIP_053 — Ngày bảo trì dự kiến đã qua: ghi nhận đúng chỗ giữa các chuyến của xe (CT8a, CT7d)

- **Mã TC:** TC_TRIP_053
- **Tên Kịch Bản:** Happy path — xe đã đứng ở bến nhà cả ngày bảo trì như lịch xếp
- **Điều kiện tiên quyết:** Xe có odometer 1.000 km, km lần bảo trì cuối 1.000, ngày bảo trì dự kiến = hôm kia. Hai chuyến của xe trước ngày đó (100 km mỗi chuyến) và một chuyến sau, cả ba đã tới nơi
- **Các bước thực hiện:**
  1. Chạy job
- **Kết quả mong đợi:**
  - Các bước của job xếp theo giờ: hai chuyến trước → odometer 1.200; ghi nhận bảo trì ở 1.200 (`BusService.recordPlannedService`); chuyến sau → odometer 1.300
  - Km kể từ bảo trì = 100 (chỉ chuyến sau ngày bảo trì); ngày dự kiến bị bỏ
  - Khung "Job đêm" ghi "ghi nhận bảo trì" kèm biển số
- **Tự động hoá:** `SimulatedOperationsTest.aPastPlannedMaintenanceDay_isRecordedBetweenTheBusTripsInTimeOrder`

---

<a name="module-4"></a>
## MODULE 4: HỆ THỐNG TỰ ĐỘNG ĐỀ XUẤT CHUYẾN TĂNG CƯỜNG (Rule-based Scheduler)
*(Mã `TC_AI_*` giữ nguyên để không gãy tham chiếu; "AI" trong mã là tên cũ, phần này là luật viết sẵn.)*  
**Service:** `TripService` — `@Scheduled(fixedRate = 10_000)`  
**Method chính:** `scanAndSuggestExtraTrips()`, `isHotTrip()`, `createExtraTrip()`, `autoAssignResources()`

> **Từ route pairs CT8c (2026-11-25, QĐ-24 mục 6), job xét theo KHUNG** (tuyến × ngày × giờ; 06:30 thuộc khung 06:00):
> - tỉ lệ = tổng vé ÷ tổng ghế của mọi chuyến `ACTIVE` trong khung (`Trip.exceedsReinforcementThreshold`);
> - các cổng thời gian hỏi **chuyến chính** của khung;
> - chuyến gốc luôn là chuyến chính;
> - khung đang có chuyến tăng cường chờ duyệt thì không tạo thêm.
>
> Nhóm 4.1 (TC_AI_001–006) vẫn đúng như viết với khung chỉ có một chuyến, vì khi đó tỉ lệ của khung là tỉ lệ của chuyến đó; `isHotTrip` nay nhận thêm danh sách chuyến của khung. Nhóm 4.2 đã viết lại theo khung, và có thêm TC_AI_021 (không nối chuỗi).

---

### NHÓM 4.1: CÁC CỔNG CHẶN isHotTrip()

### TC_AI_001 — isHotTrip: Chặn khi tỷ lệ lấp đầy ≤ 90%

- **Mã TC:** TC_AI_001
- **Tên Kịch Bản:** Chuyến ACTIVE có tỷ lệ lấp đầy đúng bằng 90% — không phải "hot"
- **Điều kiện tiên quyết:** Chuyến: `ticketsSold=9`, `totalSeats=10` → `occupancyRate = 0.9` (= 90%, không > 90%)
- **Các bước thực hiện:**
  1. Chạy `scanAndSuggestExtraTrips()` (thủ công hoặc chờ 10 giây)
- **Kết quả mong đợi:**
  - `isHotTrip(trip)`: `trip.getOccupancyRate() <= 0.9` → TRUE (0.9 <= 0.9)
  - `return false` ngay ở gate đầu tiên
  - **Không** tạo chuyến tăng cường
  - **Log:** Không có dòng log nào với "HOT"

---

### TC_AI_002 — isHotTrip: Kích hoạt khi tỷ lệ lấp đầy > 90%

- **Mã TC:** TC_AI_002
- **Tên Kịch Bản:** Chuyến ACTIVE có tỷ lệ lấp đầy 92.5% (37/40) — cần kiểm tra tiếp các gate
- **Điều kiện tiên quyết:** Chuyến TRIP1 từ `DataInitializer`: `ticketsSold=37`, `totalSeats=40`, `departureTime = now() + 80h`, `saleOpenedAt = now() - 50h`
- **Các bước thực hiện:**
  1. Chờ 10 giây cho cron job chạy
- **Kết quả mong đợi:**
  - Gate 1: `0.925 > 0.9` → TRUE, tiếp tục
  - Gate 3: `departureTime.isAfter(now)` → TRUE, tiếp tục
  - Gate 4: `hoursUntilDeparture = 80 >= 72` → TRUE, tiếp tục
  - Gate 5: `occupancyRate = 0.925 < 0.95` → kiểm tra hoursOnSale: `50h >= 48h` → TRUE, tiếp tục
  - `isHotTrip` → `return true` ✅
  - Log: `"🔥 [Job 10 giây] Chuyến #1 HOT: 92.5% ghế, còn 80 giờ, đã mở bán 50 giờ."`

---

### TC_AI_003 — isHotTrip: Gate 3 — Chặn khi chuyến đã khởi hành (departureTime trong quá khứ)

- **Mã TC:** TC_AI_003
- **Tên Kịch Bản:** Chuyến hot về tỷ lệ (95%) nhưng đã khởi hành
- **Điều kiện tiên quyết:** Chuyến: `occupancyRate = 0.96`, `departureTime = now() - 2h` (đã qua)
- **Các bước thực hiện:**
  1. Chạy `scanAndSuggestExtraTrips()`
- **Kết quả mong đợi:**
  - Gate 1: `0.96 > 0.9` → TRUE
  - Gate 3: `trip.getDepartureTime().isAfter(now)` → FALSE (đã khởi hành)
  - `return false`
  - Log: `"⏩ [Job 10 giây] Chuyến #X: đã khởi hành, bỏ qua."`
  - Không tạo chuyến tăng cường

---

### TC_AI_004 — isHotTrip: Gate 4 — Chặn khi còn ít hơn 72 giờ trước khi khởi hành

- **Mã TC:** TC_AI_004
- **Tên Kịch Bản:** Chuyến hot (95%) nhưng chỉ còn 48 giờ trước khi khởi hành (< 72h)
- **Điều kiện tiên quyết:** `departureTime = now() + 48h`, `occupancyRate = 0.96`
- **Các bước thực hiện:**
  1. Chạy `scanAndSuggestExtraTrips()`
- **Kết quả mong đợi:**
  - Gate 4: `hoursUntilDeparture = 48 < MIN_HOURS_BEFORE_DEPARTURE = 72` → TRUE (chặn)
  - `return false`
  - Log: `"⏩ [Job 10 giây] Chuyến #X: còn 48.0 giờ đến khởi hành (< 72 giờ yêu cầu). Không đủ thời gian mở vé mới."`

---

### TC_AI_005 — isHotTrip: Gate 5 — Chặn khi mới mở bán chưa đủ 48h (90-95% occupancy)

- **Mã TC:** TC_AI_005
- **Tên Kịch Bản:** Chuyến đạt 92% nhưng mới mở bán 24h — có thể là spike ảo
- **Điều kiện tiên quyết:**
  - `occupancyRate = 0.92` (< 0.95 → không bypass gate 5)
  - `departureTime = now() + 100h`
  - `saleOpenedAt = now() - 24h` → `hoursOnSale = 24`
- **Các bước thực hiện:**
  1. Chạy `scanAndSuggestExtraTrips()`
- **Kết quả mong đợi:**
  - Gate 5: `occupancyRate = 0.92 < INSTANT_HOT_THRESHOLD = 0.95` → cần kiểm tra hoursOnSale
  - `hoursOnSale = 24 < MIN_SALE_OPEN_HOURS = 48` → TRUE (chặn)
  - `return false`
  - Log: `"⏩ [Job 10 giây] Chuyến #X: chỉ mới mở bán 24 giờ (< 48 giờ yêu cầu). Có thể là spike ảo."`

---

### TC_AI_006 — isHotTrip: Gate 5 — BYPASS khi occupancy >= 95% dù mới mở bán

- **Mã TC:** TC_AI_006
- **Tên Kịch Bản:** Chuyến đạt 95.5% (21/22) — bypass gate 48h, tạo đề xuất ngay lập tức
- **Điều kiện tiên quyết:**
  - TRIP2 từ `DataInitializer`: `ticketsSold=21`, `totalSeats=22` → `occupancyRate = 0.9545`
  - `departureTime = now() + 85h`
  - `saleOpenedAt = now() - 2h` → `hoursOnSale = 2` (rất mới)
- **Các bước thực hiện:**
  1. Chạy `scanAndSuggestExtraTrips()`
- **Kết quả mong đợi:**
  - Gate 5: `occupancyRate = 0.9545 >= INSTANT_HOT_THRESHOLD = 0.95` → `if` điều kiện (`< 0.95`) = FALSE → **bỏ qua kiểm tra hoursOnSale**
  - `isHotTrip` → `return true`
  - Log: `"🔥 [Job 10 giây] Chuyến #2 HOT: 95.5% ghế, còn 85 giờ, đã mở bán 2 giờ."`
  - `createExtraTrip(trip)` được gọi ngay lập tức

---

### NHÓM 4.2: CHỐNG TRÙNG LẮP ĐỀ XUẤT (hasPendingExtra, theo khung — CT8c)

### TC_AI_007 — Chống trùng lắp: khung đã có chuyến tăng cường PENDING_APPROVAL thì không tạo thêm

- **Mã TC:** TC_AI_007
- **Tên Kịch Bản:** Khung HOT đã có một chuyến tăng cường chờ duyệt — do job 10 giây hay do vòng dự báo của job đêm tạo — không tạo thêm
- **Điều kiện tiên quyết:**
  - Khung 08:00 có chuyến chính HOT (37/40, qua đủ các cổng)
  - Trong khung đó (08:00–08:59) có một chuyến tăng cường `PENDING_APPROVAL`, gốc là chuyến nào cũng được
- **Các bước thực hiện:**
  1. Chạy `scanAndSuggestExtraTrips()` nhiều lần
- **Kết quả mong đợi:**
  - `hasPendingExtra(main)`: `tripRepository.existsPendingExtraInSlot(route, PENDING_APPROVAL, 08:00, 09:00)` → TRUE
  - `createExtraTrip(...)` **KHÔNG** được gọi; không có chuyến tăng cường mới được INSERT
  - Chuyến chờ duyệt không góp ghế vào tỉ lệ của khung (job chỉ đọc chuyến `ACTIVE`)
- **Tự động hoá:** `TripServiceScannerSlotTest.aPendingExtraInTheSlot_fromAnyone_blocksANewOne`

---

### TC_AI_008 — Chuyến tăng cường đã duyệt (ACTIVE) không chặn nữa mà góp ghế vào khung

- **Mã TC:** TC_AI_008
- **Tên Kịch Bản:** Khung đã có thêm ghế từ một chuyến tăng cường đã duyệt — chuyến chính đầy một mình chưa đủ để tạo thêm
- **Điều kiện tiên quyết:** Chuyến chính 37/40 (tự nó > 90%). Một chuyến tăng cường cùng khung `ACTIVE`, 22 ghế, 0 vé — ví dụ một vòng dự báo đã được duyệt
- **Các bước thực hiện:**
  1. Chạy `scanAndSuggestExtraTrips()`
- **Kết quả mong đợi:**
  - Khung 37 / 62 = 60% → không tạo chuyến nào
  - Trước CT8c, `existsByOriginalTripAndStatusIn(..., ACTIVE)` chặn vì đã có chuyến tăng cường `ACTIVE`. Nay chuyến đó không chặn: ghế của nó được tính. Khi khung nóng trở lại thì job tạo thêm (TC_AI_021)
- **Tự động hoá:** `TripServiceScannerSlotTest.theSeatsOfApprovedExtrasInTheSlot_count_soAFullMainTripAloneIsNotEnough`

---

### TC_AI_009 — Chống trùng lắp: CHO PHÉP tạo lại khi chuyến tăng cường cũ đã CANCELLED

- **Mã TC:** TC_AI_009
- **Tên Kịch Bản:** Chuyến tăng cường cũ đã bị hủy hay bị từ chối (CANCELLED) — máy được phép đề xuất lại
- **Điều kiện tiên quyết:**
  - Chuyến chính ID=1 vẫn đang HOT
  - Chuyến tăng cường cũ của khung đó ở `status=CANCELLED`
  - Khung không có chuyến tăng cường nào khác đang chờ duyệt
- **Các bước thực hiện:**
  1. Chạy `scanAndSuggestExtraTrips()`
- **Kết quả mong đợi:**
  - `hasPendingExtra(main)` → FALSE: chỉ `PENDING_APPROVAL` chặn. Chuyến `CANCELLED` không chặn và cũng không góp ghế
  - `createExtraTrip(main)` được gọi → tạo chuyến tăng cường MỚI
  - DB: INSERT chuyến mới với `original_trip_id=1`, `status=PENDING_APPROVAL`
  - Khác với vòng dự báo: khung có vòng dự báo mà Admin đã từ chối thì **job đêm** không đề xuất lại (TC_RC_018), còn job 10 giây vẫn đề xuất theo vé thật

---

### TC_AI_021 — Không nối chuỗi: chuyến gốc luôn là chuyến chính của khung (CT8c, P5)

- **Mã TC:** TC_AI_021
- **Tên Kịch Bản:** Error/Edge — khung vẫn HOT sau khi đã có một chuyến tăng cường đã duyệt và bán gần hết
- **Điều kiện tiên quyết:** Chuyến chính 08:00 bán 37/40; chuyến tăng cường 08:30 `ACTIVE` bán 21/22, gốc là chuyến chính
- **Các bước thực hiện:**
  1. Chạy `scanAndSuggestExtraTrips()`
  2. Chạy lại
- **Kết quả mong đợi:**
  - Bước 1: khung (37 + 21) / 62 = 93,5% → tạo **một** chuyến tăng cường, `original_trip_id` = chuyến chính, khởi hành **08:30** (chuyến chính + 30 phút), không phải 09:00
  - Trước CT8c, chuyến tăng cường 21/22 = 95,5% được xét riêng và trở thành gốc của một chuyến 09:00. Đó là chuyện nối chuỗi +30 phút (P5)
  - Bước 2: chuyến mới đang chờ duyệt → không tạo thêm (TC_AI_007)
- **Tự động hoá:** `TripServiceScannerSlotTest.aStillHotSlot_getsItsNextExtraFromTheMainTrip_notAChainedOne`

---
### TC_AI_022 — Vòng giữ xe: máy không giao xe hay kíp đang chờ ở bến xa cho chuyến khác (CT9, QĐ-26, P6)

- **Mã TC:** TC_AI_022
- **Tên Kịch Bản:** Error/Edge — kíp lái ở lại cùng xe mà không cần luật khoá mới
- **Điều kiện tiên quyết:** Một vòng giữ đã lưu: chuyến thêm đi 18:00 hôm nay (xe A, tài xế X) và chuyến thêm về 12:00 hôm sau (cùng xe, cùng tài xế), cả hai chờ duyệt
- **Các bước thực hiện:**
  1. Cho bộ chọn của máy (đi DB như job 10 giây) chọn xe và tài xế cho một chuyến bến xa → bến nhà lúc 06:00 hôm sau, tức trong khoảng chờ
  2. Đối chứng: làm lại bước 1 khi chưa có chuyến về
- **Kết quả mong đợi:**
  - Bước 1: không chọn xe A, không chọn tài xế X. Chuyến chèn vào phải kết thúc ở bến xa, nơi lượt kế tiếp của họ (12:00) bắt đầu — luật vị trí hai phía (CT5b)
  - Bước 2: chọn chính xe A và tài xế X — tức điều chặn ở bước 1 là luật vị trí, không phải cửa sổ bận
  - Admin chọn tay vẫn được (CM-5 cách B, "mềm cho người")
- **Tự động hoá:** `RecommendationHoldTest.theHeldBusAndCrew_cannotBeGivenAnotherTripWhileTheyWait`

---
//////////////////////////////////////
### NHÓM 4.3: THUẬT TOÁN TỰ ĐỘNG PHÂN CÔNG TÀI NGUYÊN (autoAssignResources)

### TC_AI_023 — Job 10 giây chọn xe cho cả vòng đi và về (LD-12, lỗi #48)

- **Mã TC:** TC_AI_023
- **Tên Kịch Bản:** Xe ở bến nhà, chuyến kế tiếp cũng đi từ bến nhà: vẫn chạy thêm được vì có lượt về
- **Điều kiện tiên quyết:** Cặp tuyến 2 giờ mỗi lượt. Khung 06:00 của chiều đi (còn 5 ngày) bán 40/40. Xe và tài xế đã có chuyến 18:00 cùng ngày đi từ bến nhà
- **Các bước thực hiện:**
  1. Chờ job 10 giây (hoặc gọi `scanAndSuggestExtraTrips()`), mở Chuyến chờ phê duyệt
  2. Chờ thêm 10 giây
- **Kết quả mong đợi:**
  - Hai lượt "Vòng theo vé bán #id": 06:30 đi, 12:00 về, cùng xe, cùng tài xế, số ghế theo xe
  - Lượt về có gốc và giá của chuyến chính khung 12:00; `forecast_loop_id` của cả hai = id chuyến thêm, `loop_by_scan = 1`
  - Bước 2: không tạo thêm
- **Biến thể:** khung đầy đi từ bến xa → xe được đưa tới trước bằng khung 12:00; xe đang đứng sẵn ở bến xa → chỉ một lượt; chuyến kế tiếp của xe đi lúc 12:00 (không kịp về) → đề xuất không có xe; cả vòng vượt mốc 90% km bảo trì → không chọn xe đó; tuyến trên 8 giờ → một lượt, hai tài xế, như trước; nhiều khung đầy cùng lúc → không trùng xe
- **Tự động hoá:** `TripServiceScanLoopTest`

---

### TC_AI_024 — Vòng của job 10 giây: duyệt, từ chối, quá hạn đều theo cả vòng (LD-12)

- **Mã TC:** TC_AI_024
- **Điều kiện tiên quyết:** Một vòng "theo vé bán" đang chờ duyệt (TC_AI_023)
- **Các bước và kết quả mong đợi:**
  1. Xác nhận một lượt → cả hai lượt `ACTIVE`; khung hết "nóng" nên job không đề xuất nữa
  2. Hoặc từ chối một lượt → cả hai `CANCELLED`; khung vẫn đầy nên job đề xuất vòng mới (như TC_AI_009)
  3. Hoặc mở form Sửa một lượt → tuyến, giờ, xe, kíp, trạng thái bị khoá; câu nhắc bảo xác nhận trước rồi đổi
  4. Hoặc để tới khi lượt đầu qua giờ → job đêm hủy **cả hai** lượt
  5. Chạy job đêm khi vòng còn chờ → vòng không bị rút; bị từ chối thì khung **không** bị khoá với dự báo
- **Tự động hoá:** `TripServiceScanLoopTest`, `SimulatedOperationsTest.anExpiredScanLoop_isCancelledWhole_whileAForecastLoopKeepsItsFutureLeg`, `ForecastLoopServiceTest.aScanLoop_isNotManagedByTheForecast_andItsRejectionDoesNotLockTheSlot`

---

### TC_AI_010 — autoAssignResources: Gán xe tốt nhất (ít km nhất, đúng loại, không bận)

- **Mã TC:** TC_AI_010
- **Tên Kịch Bản:** Máy chọn xe Limousine có km kể từ bảo trì cuối thấp nhất
- **Điều kiện tiên quyết:**
  - Route "HN→HP" yêu cầu `suitableBusType = Limousine`
  - Các xe Limousine READY: "29A-001.01" (500km), "29A-001.02" (800km), "29A-001.10" (70km)
  - Không xe nào bị trùng lịch trong khung giờ test
  - Không xe nào quá hạn bảo trì
- **Các bước thực hiện:**
  1. Gọi `autoAssignResources(extraTrip)` (gián tiếp qua `createExtraTrip`)
- **Kết quả mong đợi:**
  - `findBestAvailableBus`: lọc xe READY đúng loại Limousine → 3 xe đủ điều kiện
  - Sắp xếp theo `kmSinceLastMaintenance` tăng dần → xe "29A-001.10" (70km) được chọn
  - Log: `"✅ [Job 10 giây] Phân công thành công: Xe 29A-001.10 | Tài xế chính: ... | ..."`
- **Cập nhật 2026-09-24 (mục #26 — máy coi loại xe là GỢI Ý):** `findBestAvailableBus` không còn lọc theo loại; nó xếp xe **đúng loại trước**, rồi theo km. Kết quả của ca trên không đổi (còn xe Limousine thì Limousine ít km nhất được chọn). **Nhánh mới phải kiểm thêm:** cho mọi xe Limousine đi bảo trì/bận → máy chọn xe loại khác ít km nhất (không phải `null`), và chuyến tăng cường mở bán **đúng sức chứa xe đó** (vd Ghế ngồi → 50 ghế, không chép số ghế chuyến gốc). Tự động hoá: `TripServiceBusTypePreferenceTest` (`theAiPicksThePreferredType…`, `theAiFallsBackToAnotherType…`). Đã kiểm trên clone: mọi Limousine `REPAIRING`, chuyến 3493 (tuyến 1, 26/26 vé) → scanner tạo chuyến 3494 trên xe 9 (Ghế ngồi) **50 ghế**; xác nhận 1-click → `ACTIVE`.

---

### TC_AI_011 — findBestAvailableBus: Loại xe quá hạn bảo trì

- **Mã TC:** TC_AI_011
- **Tên Kịch Bản:** Máy không chọn xe đã quá hạn bảo trì dù xe đó có km thấp nhất
- **Điều kiện tiên quyết:**
  - Xe "51B-001.17": `kmSinceLastMaintenance = 6000 >= 5000` → `needsMaintenance() = true`
- **Các bước thực hiện:**
  1. Gọi `autoAssignResources()` khi xe "51B-001.17" là xe `READY` rảnh **duy nhất** *(trước 2026-09-24 chỉ cần là xe duy nhất đúng loại; nay máy lấy cả xe loại khác — mục #26)*
- **Kết quả mong đợi:**
  - `.filter(bus -> !bus.needsMaintenance())` → xe "51B-001.17" bị loại
  - `findBestAvailableBus` trả về `null`
  - `autoAssignResources` trả về `AutoAssignResult.failure("Không có xe nào sẵn sàng / không bận / chưa tới ngưỡng bảo trì trong khung giờ này")`
  - Log: `"⚠️ [Job 10 giây] Không tự phân công được: Không có xe nào sẵn sàng... → Admin xử lý thủ công."`
  - Chuyến tăng cường vẫn được lưu vào DB nhưng `bus = null`, `driver = null`

---

### TC_AI_012 — findBestAvailableBus: Loại xe sắp quá hạn bảo trì (isNearMaintenance)

- **Mã TC:** TC_AI_012
- **Tên Kịch Bản:** Máy không chọn xe sẽ đạt >= 90% ngưỡng bảo trì sau chuyến này
- **Điều kiện tiên quyết:**
  - Xe "51B-001.16": `kmSinceLastMaintenance = 4995`, `maintenanceThreshold = 5000`
  - Route có `distanceKm = 120`
  - `isNearMaintenance(0)`: `4995 >= 5000 * 0.9 = 4500` → TRUE (đã ở vùng cảnh báo dù chưa tính chuyến mới)
- **Các bước thực hiện:**
  1. Gọi `autoAssignResources()` — `findBestAvailableBus` dùng `isNearMaintenance(0)` (tripDistance=0 vì route chưa biết lúc filter)
- **Kết quả mong đợi:**
  - `.filter(bus -> !bus.isNearMaintenance(0))`: `4995 >= 4500` → TRUE → lọc ra xe "51B-001.16"
  - Xe "51B-001.16" không được chọn bởi máy

---

### TC_AI_013 — findBestAvailableDriver: Ưu tiên tài xế bằng lái còn hạn > 7 ngày

- **Mã TC:** TC_AI_013
- **Tên Kịch Bản:** Máy ưu tiên tài xế bằng lái còn hạn trên 7 ngày, chọn người ít giờ lái nhất
- **Điều kiện tiên quyết:**
  - Nhóm tài xế rảnh: "Adam Baker … Victoria Vance" tất cả `licenseExpiryDate = now() + 1 năm` (> 7 ngày)
  - "Leonard Stone" (`licenseExpiryDate = now() + 1 ngày` < 7 ngày)
  - Tất cả không bận, tổng giờ 0h
- **Các bước thực hiện:**
  1. Gọi `autoAssignResources()` cho chuyến 2h
- **Kết quả mong đợi:**
  - Filter ưu tiên 1: chọn từ nhóm bằng hạn > 7 ngày → "Adam Baker" được chọn (ít giờ lái nhất = 0h)
  - "Leonard Stone" không được chọn ở bước ưu tiên 1

---

### TC_AI_014 — findBestAvailableDriver: Fallback khi tất cả bằng lái < 7 ngày còn hạn

- **Mã TC:** TC_AI_014
- **Tên Kịch Bản:** Tất cả tài xế hợp lệ có bằng lái còn < 7 ngày — máy chọn fallback và ghi log cảnh báo
- **Điều kiện tiên quyết:**
  - Chỉ còn "Leonard Stone" (`licenseExpiryDate = now() + 1 ngày`, còn hiệu lực) là duy nhất rảnh
  - Không có tài xế nào khác rảnh
- **Các bước thực hiện:**
  1. Gọi `autoAssignResources()` khi chỉ còn tài xế bằng sắp hết hạn
- **Kết quả mong đợi:**
  - Ưu tiên 1 (bằng hạn > 7 ngày): không tìm được → `best = null`
  - Fallback: `availableDrivers.stream().min(...)` → "Leonard Stone" được chọn
  - Log: `"⚠️ [Phân công tự động] Tài xế/Phụ xe Leonard Stone được chọn nhưng bằng lái SẮP HẾT HẠN (vào <date>)!"`
  - Chuyến tăng cường vẫn được tạo với tài xế fallback này

---

### TC_AI_015 — findBestAvailableDriver: Loại tài xế bằng lái đã hết hạn hoàn toàn

- **Mã TC:** TC_AI_015
- **Tên Kịch Bản:** Máy hoàn toàn không chọn tài xế có bằng lái đã hết hạn
- **Điều kiện tiên quyết:** Chỉ còn "Michael Grant" (`licenseExpiryDate = now() - 5 ngày`) là rảnh
- **Các bước thực hiện:**
  1. Gọi `autoAssignResources()`
- **Kết quả mong đợi:**
  - `.filter(d -> d.isLicenseValid(departure.toLocalDate()))`: `licenseExpiryDate.isAfter(departureDate) = false` → bị lọc ra
  - `availableDrivers` rỗng
  - `findBestAvailableDriver` trả về `null`
  - `autoAssignResources` failure: `"Không có tài xế chính hợp lệ (cần bằng còn hạn, rảnh, và đủ định mức ngày)"`

---

### TC_AI_016 — autoAssignResources: Phân công đủ tài xế cho chuyến dài > 8h

- **Mã TC:** TC_AI_016
- **Tên Kịch Bản:** Máy tìm đủ tài xế chính + tài xế phụ + phụ xe cho chuyến 16h
- **Điều kiện tiên quyết:**
  - Chuyến tăng cường kéo dài 16h (`tripDurationHours = 16`)
  - Có đủ tài xế rảnh (ít nhất 3 người: 1 chính + 1 coDriver + 1 assistant)
  - `requiredDrivers = ceil(16/8) = 2`
- **Các bước thực hiện:**
  1. `autoAssignResources(extraTrip)` với `tripDurationHours = 16`
- **Kết quả mong đợi:**
  - Xe được chọn 1 chiếc
  - Tài xế chính được chọn, thêm vào `assignedStaff`
  - coDriver vòng lặp i=1: 1 tài xế phụ được chọn (khác tài xế chính)
  - `tripDurationHours = 16 > 8.0` → phụ xe bắt buộc → 1 assistant được chọn (khác tài xế chính và coDriver)
  - `AutoAssignResult.success(bus, driver, assistant, coDrivers)`
  - Mỗi tài xế trong chuyến chỉ lái `16/2 = 8h` → không vượt giới hạn

---

### TC_AI_017 — createExtraTrip: Thời gian chuyến tăng cường được tính đúng

- **Mã TC:** TC_AI_017
- **Tên Kịch Bản:** Thời gian khởi hành chuyến tăng cường phải là chuyến gốc + 30 phút, thời gian đến dựa trên `route.estimatedDuration`
- **Điều kiện tiên quyết:** Chuyến gốc TRIP1: `departureTime = 2026-08-01T08:00`, Route "HN→HP" `estimatedDuration = 120 phút`
- **Các bước thực hiện:**
  1. `createExtraTrip(trip1)` được gọi
- **Kết quả mong đợi:**
  - `extraDeparture = trip.getDepartureTime().plusMinutes(30) = 2026-08-01T08:30`
  - `routeDurationMinutes = 120`
  - `extraArrival = 2026-08-01T08:30 + 120min = 2026-08-01T10:30`
  - DB: chuyến tăng cường có `departure_time = 2026-08-01T08:30`, `arrival_time_expected = 2026-08-01T10:30`
  - `is_extra_trip = true`, `original_trip_id = 1`, `status = 'PENDING_APPROVAL'`

---

### TC_AI_018 — Cron Job: Kiểm tra @Transactional ngăn LazyInitializationException

- **Mã TC:** TC_AI_018
- **Tên Kịch Bản:** Cron job truy cập `trip.getRoute()` (lazy) không bị LazyInitializationException do @Transactional
- **Điều kiện tiên quyết:** Chuyến TRIP1 có lazy-loaded `route` association
- **Các bước thực hiện:**
  1. Chờ 10 giây cho `scanAndSuggestExtraTrips()` chạy
- **Kết quả mong đợi:**
  - `@Transactional` trên `scanAndSuggestExtraTrips()` giữ Hibernate Session mở
  - `tripRepository.findByStatusWithRoute(ACTIVE)` dùng `JOIN FETCH t.route` → route được load eagerly
  - `trip.getRoute().getEstimatedDuration()` trong `createExtraTrip()` không throw `LazyInitializationException`
  - Không có stack trace lỗi trong console

---

### TC_AI_019 — Vị trí: máy chỉ giao xe và kíp đang ở bến xuất phát (QĐ-23, CT5b)

- **Mã TC:** TC_AI_019
- **Tên Kịch Bản:** Job 10 giây tạo chuyến tăng cường từ Miền Đông và giao xe, người đang đứng ở Miền Đông
- **Điều kiện tiên quyết:** bản sao của DB thật. Xe 29A-001.01 + tài xế #2 có hai chuyến `ACTIVE` ngày 21/11: tuyến 10 (Miền Đông → Vũng Tàu) 06:00–08:00 và tuyến 11 (Vũng Tàu → Miền Đông) 12:00–14:00, tạo qua form. Các xe Limousine khác đang ở Miền Đông; 11A-111.11 ít km nhất (0 km)
- **Các bước thực hiện:**
  1. Đặt chuyến tuyến 10 thành 21/22 vé (≥ 95%, bỏ qua cổng 48 giờ)
  2. Chờ job 10 giây
- **Kết quả mong đợi:**
  - Chuyến tăng cường 06:30 `PENDING_APPROVAL`, xe **11A-111.11** (đúng loại, ít km nhất, đang ở Miền Đông); tài xế và phụ xe đều đang ở Miền Đông
  - Xe 29A-001.01 không được chọn (bận ±1 giờ)
- **Đã chạy:** 2026-11-17 trên bản sao (`busmanagement_test`, cổng 8098): chuyến #51359, xe 11A-111.11, tài xế #3, phụ xe #5 — đúng như trên. Khoá thêm bằng `TripServiceLocationTest.theMachinePicksOnlyABusStandingAtTheStart_notTheLeastWornOne` và `…_inEveryRole`

---

### TC_AI_020 — Vị trí: không ai ở bến xuất phát thì chuyến tăng cường không có xe; xe vừa tới thì được giao (QĐ-23, CT5b)

- **Mã TC:** TC_AI_020
- **Tên Kịch Bản:** Chuyến tăng cường xuất phát ở Vũng Tàu, nơi lúc đầu chỉ có xe đang bận
- **Điều kiện tiên quyết:** như TC_AI_019, **trước** bước 1 của nó (chưa có chuyến tăng cường nào)
- **Các bước thực hiện:**
  1. Đặt chuyến tuyến 11 (12:00) thành 21/22 vé, chờ job
  2. Làm TC_AI_019 (chuyến tăng cường 06:30 đưa 11A-111.11 và kíp lên Vũng Tàu lúc 08:30)
  3. Từ chối chuyến tăng cường 12:30 của bước 1 (`POST /admin/trips/reject/{id}`), chờ job tạo lại
  4. Xác nhận 1-click chuyến mới (`POST /admin/trips/confirm`)
- **Kết quả mong đợi:**
  - Bước 1: chuyến tăng cường 12:30 `PENDING_APPROVAL` **không có xe, không có tài xế** — ở Vũng Tàu chỉ có 29A-001.01, mà xe đó bận chuyến 12:00
  - Bước 3: chuyến tăng cường mới 12:30 có xe **11A-111.11** và đúng kíp vừa lên Vũng Tàu
  - Bước 4: `"✅ Chuyến tăng cường #… đã được kích hoạt thành công!"`, chuyến `ACTIVE`, 22 ghế — validator nhận chuyến do máy xếp
- **Đã chạy:** 2026-11-17 trên bản sao: #51358 không xe → từ chối → #51360 xe 11A-111.11, tài xế #5, phụ xe #3 → `ACTIVE`. Khoá thêm bằng `TripServiceLocationTest.aBusWhoseLocationIsUnknown_isNeverPicked_andNoBusAtTheStartMeansNoPick` và `aReservedCardMovesTheBusWithinTheContext`

---

<a name="module-5"></a>
## MODULE 5: QUY TRÌNH PHÊ DUYỆT CỦA ADMIN (Admin Approval Flow)
**Controller:** `AdminTripController` — `@RequestMapping("/admin/trips")`  
**Service:** `TripService.confirmAutoAssignedTrip()`, `TripService.approveTrip()`, `TripService.rejectTrip()`

---

### TC_APR_001 — Xem danh sách chuyến chờ duyệt (Pending Trips)

- **Mã TC:** TC_APR_001
- **Tên Kịch Bản:** Hiển thị đúng danh sách chuyến `PENDING_APPROVAL` với thông tin máy phân công
- **Điều kiện tiên quyết:** Có ít nhất 2 chuyến `PENDING_APPROVAL`: 1 đã được máy phân công (bus + driver != null), 1 chưa được phân công
- **Các bước thực hiện:**
  1. `GET /admin/trips/pending`
- **Kết quả mong đợi:**
  - HTTP 200, template `admin/pending-trips`
  - `pendingTrips = tripService.getPendingTrips()` → query `findByStatusWithDetails(PENDING_APPROVAL)`
  - `autoAssignedCount` = số chuyến có cả `bus != null && driver != null`
  - `needsManualCount` = tổng - autoAssignedCount
  - Danh sách đầy đủ thông tin (route, bus, driver, assistant) do JOIN FETCH
  - Dòng dưới tiêu đề nêu đủ ba nguồn của hàng chờ: job 10 giây (khung đã bán quá 90% ghế), job đêm (dự báo), chuyến thường lệ chưa xếp được xe hay kíp lái

---

### TC_APR_002 — Xem form phê duyệt: Chế độ AUTO (máy đã phân công đủ)

- **Mã TC:** TC_APR_002
- **Tên Kịch Bản:** Khi máy đã phân công đủ xe + tài xế, form chỉ hiển thị nút xác nhận 1-click
- **Điều kiện tiên quyết:** Chuyến ID=30 ở `PENDING_APPROVAL`, có `bus != null && driver != null`
- **Các bước thực hiện:**
  1. `GET /admin/trips/approve/30`
- **Kết quả mong đợi:**
  - `isAutoAssigned = (bus != null && driver != null)` = TRUE
  - Model không load `availableBuses` và `availableDrivers` (chế độ auto, không cần dropdown)
  - Template `admin/approve-form` hiển thị thông tin phân công của máy và nút "Xác nhận 1 click"

---

### TC_APR_003 — Xem form phê duyệt: Chế độ MANUAL (máy không phân công được)

- **Mã TC:** TC_APR_003
- **Tên Kịch Bản:** Khi máy không phân công được (bus = null), form hiển thị dropdown để Admin tự chọn
- **Điều kiện tiên quyết:** Chuyến ID=31 ở `PENDING_APPROVAL`, `bus = null`, `driver = null`
- **Các bước thực hiện:**
  1. `GET /admin/trips/approve/31`
- **Kết quả mong đợi:**
  - `isAutoAssigned = false`
  - `availableBuses = tripService.getAvailableBusesForTrip(31)` → danh sách xe rảnh, hợp lệ
  - `availableDrivers = tripService.getAvailableDriversForTrip(31)` → danh sách tài xế rảnh, hợp lệ
  - Template hiển thị form dropdown cho Admin chọn thủ công

---

### TC_APR_004 — Xác nhận 1-click (confirmAutoAssigned): Happy Path

- **Mã TC:** TC_APR_004
- **Tên Kịch Bản:** Admin xác nhận chuyến tăng cường máy đã phân công đủ — hệ thống tái thẩm định và kích hoạt
- **Điều kiện tiên quyết:**
  - Chuyến ID=30: `PENDING_APPROVAL`, `bus = 29A-001.10` (READY, không bận), `driver = Adam Baker` (rảnh, bằng hạn, 0h)
  - Tài nguyên vẫn còn rảnh (chưa bị chiếm bởi chuyến khác)
- **Các bước thực hiện:**
  1. `POST /admin/trips/confirm?tripId=30`
- **Kết quả mong đợi:**
  - `confirmAutoAssignedTrip(30)`:
    - `trip.getBus() != null` → OK
    - `trip.getDriver() != null` → OK
    - `validateBusForTrip(bus, trip, 30)` → xe hợp lệ → return null
    - `validateStaffForTrip(trip, 30)` → nhân sự hợp lệ
    - `changeStatusToActive(trip)` → `status = ACTIVE`, `saleOpenedAt = now()`
  - `flash[success]` = `"✅ Chuyến tăng cường #30 đã được kích hoạt thành công!"`
  - DB: `trips.status = 'ACTIVE'`
  - Redirect về `/admin/trips/pending`
  - Log: `"✅ Admin xác nhận chuyến #30 | Xe: 29A-001.10 | Tài xế chính: Adam Baker | ..."`

---

### TC_APR_005 — Xác nhận 1-click: Chặn khi xe đã bị chiếm dụng trong thời gian chờ duyệt

- **Mã TC:** TC_APR_005
- **Tên Kịch Bản:** Tài nguyên máy phân công đã bị chiếm bởi chuyến thủ công tạo sau — tái thẩm định phát hiện conflict
- **Điều kiện tiên quyết:**
  - Chuyến ID=30 (máy phân công): `bus=29A-001.10`, `departure=10:00`, `arrival=14:00`
  - Trong khi chờ Admin duyệt, Admin tạo thủ công chuyến khác dùng xe "29A-001.10" cùng khung giờ → xe bị bận
- **Các bước thực hiện:**
  1. `POST /admin/trips/confirm?tripId=30`
- **Kết quả mong đợi:**
  - `validateBusForTrip(bus, trip, 30)` (excludeTripId=30):
    - `isBusBusy(bus, 09:00, 15:00, 30)`: tìm thấy chuyến thủ công mới trùng giờ → TRUE
    - `throw new IllegalArgumentException("Xe 29A-001.10 đang bận trong khoảng thời gian này!")`
  - Controller catch Exception → `flash[error]` = `"Lỗi xác nhận: Xe 29A-001.10 đang bận trong khoảng thời gian này!"`
  - Redirect về `/admin/trips/approve/30` (form phê duyệt để Admin chọn lại)
  - Chuyến #30 vẫn ở trạng thái `PENDING_APPROVAL`

---

### TC_APR_006 — Xác nhận 1-click: Báo lỗi khi trip chưa có bus (chưa phân công)

- **Mã TC:** TC_APR_006
- **Tên Kịch Bản:** Admin gọi endpoint confirm cho chuyến mà máy không phân công được xe
- **Điều kiện tiên quyết:** Chuyến ID=31: `bus = null`
- **Các bước thực hiện:**
  1. `POST /admin/trips/confirm?tripId=31`
- **Kết quả mong đợi:**
  - `trip.getBus() == null` → TRUE
  - `throw new IllegalStateException("Chuyến chưa được phân công xe. Vui lòng dùng form phân công thủ công.")`
  - `flash[error]` = `"Lỗi xác nhận: Chuyến chưa được phân công xe. Vui lòng dùng form phân công thủ công."`

---

### TC_APR_007 — Phê duyệt thủ công (approveTrip): Happy Path

- **Mã TC:** TC_APR_007
- **Tên Kịch Bản:** Admin chọn xe + tài xế từ dropdown và kích hoạt chuyến thành công
- **Điều kiện tiên quyết:**
  - Chuyến ID=31: `PENDING_APPROVAL`, `bus = null`, `driver = null`
  - Xe "29A-001.11" (READY, không bận, không quá hạn bảo trì)
  - Tài xế "Edward Foster" (active, bằng hạn, 0h)
- **Các bước thực hiện:**
  1. `POST /admin/trips/approve` với `tripId=31`, `busId=<id xe 29A-001.11>`, `driverId=<id TX A5>`, `assistantId=null`, `coDriverIds=null`
- **Kết quả mong đợi:**
  - `approveTrip(31, busId, driverId, null, null)`:
    - Tìm bus, driver thành công
    - `validateBusForTrip` → OK
    - `validateStaffForTrip` → OK
    - `changeStatusToActive(trip)` → `status = ACTIVE`, `saleOpenedAt = now()`
  - `flash[success]` = `"✅ Chuyến xe #31 đã được phân công và kích hoạt thành công!"`
  - DB: chuyến ID=31 có `bus_id = busId`, `driver_id = driverId`, `status = 'ACTIVE'`
  - Redirect về `/admin/trips/pending`

---

### TC_APR_008 — Phê duyệt thủ công: Báo lỗi khi vi phạm ràng buộc xe

- **Mã TC:** TC_APR_008
- **Tên Kịch Bản:** Admin chọn xe REPAIRING từ dropdown — hệ thống chặn dù dropdown đã lọc trước
- **Điều kiện tiên quyết:** Chuyến ID=31 chưa được phân công; xe "51B-001.18" (REPAIRING) bị chọn
- **Các bước thực hiện:**
  1. `POST /admin/trips/approve` với `busId` của xe REPAIRING
- **Kết quả mong đợi:**
  - `validateBusForTrip` ném `IllegalArgumentException`
  - Controller catch `IllegalArgumentException` → `flash[error]` = `"⛔ Vi phạm ràng buộc: Xe 51B-001.18 đang được bảo trì/sửa chữa, không thể gán vào chuyến!"`
  - Redirect về `/admin/trips/approve/31` (giữ ở form để Admin chọn lại)

---

### TC_APR_009 — Từ chối chuyến tăng cường (rejectTrip): Happy Path

- **Mã TC:** TC_APR_009
- **Tên Kịch Bản:** Admin từ chối chuyến tăng cường máy đề xuất không cần thiết
- **Điều kiện tiên quyết:** Chuyến ID=30 ở `PENDING_APPROVAL`
- **Các bước thực hiện:**
  1. `POST /admin/trips/reject/30`
- **Kết quả mong đợi:**
  - `rejectTrip(30)` gọi `updateTripStatus(30, CANCELLED)`
  - `canTransition(PENDING_APPROVAL, CANCELLED)` → TRUE
  - `trip.setStatus(CANCELLED)`
  - DB: `trips.status = 'CANCELLED'` cho row id=30
  - `flash[success]` = `"Đã từ chối chuyến tăng cường #30."`
  - Log: `"❌ Admin từ chối chuyến tăng cường #30"`

---

### TC_APR_010 — Từ chối chuyến: chặn khi chuyến đã `ACTIVE` (lỗi #41)

- **Mã TC:** TC_APR_010
- **Tên Kịch Bản:** Admin "từ chối" một chuyến đã mở bán qua endpoint reject (tab cũ, nút Back, hay request tự gõ)
- **Điều kiện tiên quyết:** Một vòng dự báo **đã duyệt**: hai lượt A (đi) và B (về) đều `ACTIVE`. Trên bản sao DB
  thật: bấm "Xác nhận" một vòng đang chờ ở Hàng chờ duyệt
- **Các bước thực hiện:**
  1. `POST /admin/trips/reject/{A}`
  2. Lặp lại với một chuyến `ACTIVE` không thuộc vòng nào
- **Kết quả mong đợi:**
  - `rejectTrip()` gọi `requirePendingApproval(trip, "từ chối")` trước `updateTripStatus()`: `IllegalStateException`
  - Redirect về `/admin/trips/pending`, `flash[error]` = "Lỗi: …" nêu trạng thái thật (`ACTIVE`) và chỉ sang Bảng
    Điều Hành
  - DB **không đổi**: A và B vẫn `ACTIVE`, cùng xe, cùng kíp; không có `flash[success]` "Cả vòng dự báo cũng được hủy"
  - **Trước bản sửa (2026-12-22):** A thành `CANCELLED`, B vẫn `ACTIVE` (vì `cancelLoopPartners` chỉ hủy lượt còn chờ
    duyệt), câu báo lại nói cả vòng đã hủy. Lý do: FSM cho `ACTIVE → CANCELLED`, nên riêng FSM không chặn
- **Đối trọng:** TC_APR_009 và TC_APR_019 (từ chối chuyến, vòng còn chờ duyệt) vẫn phải qua. Chuyến đã mở bán dừng
  bằng nút Hủy (TC_APR_024)
- **Ghi chú:** không chạm được từ giao diện mới tải: Hàng chờ chỉ liệt kê `PENDING_APPROVAL`, form duyệt không mở
  cho chuyến khác (TC_APR_012)
- **Tự động hoá:** `TripServiceStatusTransitionTest.rejectTrip_onActiveTrip_isRefusedAndChangesNothing`,
  `…rejectTrip_onPendingTrip_stillCancels`, `ForecastLoopServiceTest.rejectingALegOfAnApprovedLoop_isRefused_andTheWholeLoopKeepsRunning`

---
---

### TC_APR_011 — Phê duyệt chuyến KHÔNG ở `PENDING_APPROVAL` bị từ chối (lỗi #20)

- **Mã TC:** TC_APR_011
- **Tên Kịch Bản:** Cả hai lối phê duyệt chỉ nhận chuyến đang chờ duyệt; mọi trạng thái khác bị từ chối và DB không đổi
- **Điều kiện tiên quyết:** Có chuyến ở `CANCELLED`, `COMPLETED` và `DEPARTED` (đã tái hiện thật trên chuyến 2749 `CANCELLED`, 2764 `COMPLETED`, 13 `DEPARTED`)
- **Các bước thực hiện:**
  1. `POST /admin/trips/approve` với `tripId` của chuyến `CANCELLED`, kèm `busId`/`driverId` hợp lệ
  2. Lặp lại với chuyến `COMPLETED`
  3. Lặp lại với chuyến `DEPARTED`, **cố tình truyền một `busId` KHÁC** với xe hiện tại
  4. `POST /admin/trips/confirm` với `tripId` của chuyến `CANCELLED`
- **Kết quả mong đợi:**
  - `requirePendingApproval(trip)` ném `IllegalStateException` **trước** `setBus()`/`setDriver()`
  - Controller bắt riêng `IllegalStateException` → `flash[error]` bắt đầu bằng `⛔` và nêu đúng trạng thái thật, redirect về `/admin/trips/pending` (KHÔNG quay lại `/approve/{id}`, vì form đó nay cũng từ chối mở)
  - DB **không đổi**: `trips.status` giữ nguyên, và ở bước 3 `trips.bus_id` vẫn là xe cũ — `busId` gài cố ý không được ghi
  - **Trước bản sửa:** cả 4 bước đều báo "thành công" và trạng thái bị lật sang `ACTIVE`
- **Ghi chú:** không chạm được từ UI (hàng chờ chỉ liệt kê `PENDING_APPROVAL`) — cùng hạng với TC của lỗi #10

---

### TC_APR_012 — Form phê duyệt không MỞ cho chuyến không còn chờ duyệt (lỗi #20, lớp không-mời)

- **Mã TC:** TC_APR_012
- **Tên Kịch Bản:** `GET /admin/trips/approve/{id}` chỉ mở cho `PENDING_APPROVAL`
- **Điều kiện tiên quyết:** Có chuyến ở mỗi trạng thái
- **Các bước thực hiện:**
  1. `GET /admin/trips/approve/{id}` lần lượt với chuyến `CANCELLED`, `COMPLETED`, `DEPARTED`, `ACTIVE`
  2. `GET /admin/trips/approve/{id}` với chuyến `PENDING_APPROVAL`
- **Kết quả mong đợi:**
  - Bước 1: **302** về `/admin/trips/pending`, `flash[error]` nêu trạng thái thật của chuyến
  - Bước 2: **200**, template `admin/approve-form` render bình thường
- **Vì sao TC này tồn tại:** đây là lớp KHÔNG-MỜI, không phải lớp chặn. Nếu bỏ nó mà vẫn giữ guard ở service thì form sẽ mời một thao tác chắc chắn bị từ chối — đúng anti-pattern đã khiến #19 bị revert ngày 2026-08-11

---

### TC_APR_013 — ĐỐI TRỌNG: luồng duyệt thật vẫn chạy (lỗi #20)

- **Mã TC:** TC_APR_013
- **Tên Kịch Bản:** Guard của #20 không được biến thành "cấm duyệt tất"
- **Điều kiện tiên quyết:** Một chuyến `PENDING_APPROVAL` đã có xe + tài xế hợp lệ
- **Các bước thực hiện:**
  1. `POST /admin/trips/approve` với `tripId`, `busId`, `driverId` của chuyến đó
  2. (Trên một chuyến `PENDING_APPROVAL` khác) `POST /admin/trips/confirm`
- **Kết quả mong đợi:**
  - Cả hai: `flash[success]`, `trips.status = 'ACTIVE'`, và `sale_opened_at` được đóng dấu (tác dụng phụ khi VÀO `ACTIVE`)
  - Đây là ca **bắt buộc** phải chạy cùng TC_APR_011/012: thiếu nó thì một bản sửa "chặn hết" cũng qua được toàn bộ các TC kia

---

### TC_APR_014 — Loại xe của tuyến là GỢI Ý: dropdown xe mời mọi loại, đúng loại xếp đầu (Group C(a))

- **Mã TC:** TC_APR_014
- **Tên Kịch Bản:** `Route.suitableBusType` không lọc cứng dropdown xe; xe khác loại đủ chỗ được nhận
- **Điều kiện tiên quyết:** Tuyến quy định loại Limousine (22 chỗ); có xe `READY` rảnh thuộc cả Limousine lẫn Ghế ngồi (50) / Giường nằm (40); một chuyến `PENDING_APPROVAL` **chưa có xe** (MANUAL MODE) trên tuyến đó, `totalSeats ≤ 22`
- **Các bước thực hiện:**
  1. `GET /admin/trips/approve/{id}` — đọc dropdown "Chọn xe"
  2. `GET /admin/trip-management/trips/edit/{id}` của một chuyến `ACTIVE` trên cùng tuyến — đọc dropdown xe
  3. Form Tạo chuyến: chọn tuyến đó + giờ khởi hành — đọc dropdown xe do JS dựng từ `/api/admin/trips/available-resources`
  4. `POST /admin/trips/approve` với một xe **khác loại** nhưng đủ chỗ
- **Kết quả mong đợi:**
  - Bước 1–3: dropdown có **cả** xe khác loại; mọi xe Limousine đứng **trước** và có nhãn `★ đúng loại tuyến` (trong mỗi nhóm vẫn xếp theo km từ bảo trì tăng dần); mỗi option hiện sức chứa; màn Duyệt/Sửa có dòng gợi ý "Tuyến gợi ý loại Limousine…"
  - Bước 4: `flash[success]`, chuyến `ACTIVE` với xe khác loại — validator không kiểm loại xe
  - Đối trọng: chọn một xe có sức chứa **nhỏ hơn** `totalSeats` vẫn bị từ chối bởi luật #22 (câu "chỉ có N chỗ")
- **Tự động hoá:** `TripServiceBusTypePreferenceTest` (3 test). Đã kiểm trên clone ngày 2026-09-23: chuyến 3492 (tuyến 1 Limousine) được mời 6 Limousine ★ rồi 5 xe khác loại, khớp từng xe với SQL; duyệt chuyến 8 bằng xe 5 (Ghế ngồi) → `ACTIVE`
- **Ghi chú:** ~~Máy tự phân công (`findBestAvailableBus`) **cố ý** vẫn lọc cứng theo loại — TC_AI_010 giữ nguyên~~ Từ 2026-09-24 (mục #26) máy dùng cùng thứ tự ưu tiên này — xem cập nhật ở TC_AI_010. Ở màn Duyệt, chuyến mở bán đúng sức chứa xe được chọn (TC_APR_016)

### TC_APR_015 — MANUAL MODE: nút "Từ chối" TỪ CHỐI chuyến, không kích hoạt nó (lỗi #27)

- **Mã TC:** TC_APR_015
- **Tên Kịch Bản:** Nút Từ chối ở form phân công thủ công gửi tới `/admin/trips/reject/{id}`, có hộp xác nhận, kể cả khi đã chọn xe + tài xế
- **Điều kiện tiên quyết:** Một chuyến `PENDING_APPROVAL` **chưa có xe** (MANUAL MODE); có ít nhất một xe và một tài xế trong dropdown
- **Các bước thực hiện:**
  1. `GET /admin/trips/approve/{id}`, chọn một xe và một tài xế chính (để các ô `required` đều hợp lệ)
  2. Bấm "❌ Từ chối" → hộp xác nhận hiện ra → bấm OK
- **Kết quả mong đợi:**
  - Có hộp xác nhận *"Xác nhận từ chối chuyến này?"* (bấm Cancel thì không gửi gì)
  - `flash[success]` *"Đã từ chối chuyến tăng cường #{id}."*; chuyến `CANCELLED`, `bus_id` vẫn NULL, `sale_opened_at` vẫn NULL
  - **Sai nếu:** flash *"đã được phân công và kích hoạt thành công"* / chuyến `ACTIVE` — đó chính là lỗi #27 (form Từ chối từng bị lồng trong form Phân công; trình duyệt bỏ form lồng nên nút thành nút submit của form Phân công)
  - Đối trọng: nút "🚀 Phân công & Kích hoạt" trên cùng trang vẫn kích hoạt chuyến (TC_APR_007)
- **Tự động hoá:** chưa — hành vi nằm ở tầng parse HTML của trình duyệt, không ở Java. Đã kiểm 2026-09-24 trên clone: DOM do Edge headless parse có **2** form; nút Từ chối → `/admin/trips/reject/8` kèm `onsubmit`; nút Phân công → `/admin/trips/approve` đủ `busId`/`driverId`/`tripId`; hai request tương ứng lần lượt cho `CANCELLED` và `ACTIVE`


### TC_APR_016 — MANUAL MODE: số ghế theo xe được chọn, không theo số tạm chép từ chuyến gốc (mục #26)

- **Mã TC:** TC_APR_016
- **Tên Kịch Bản:** Duyệt thủ công một chuyến tăng cường có số ghế tạm lớn hơn sức chứa xe đúng loại tuyến
- **Điều kiện tiên quyết:** Chuyến `PENDING_APPROVAL` chưa có xe (máy không gán được), `totalSeats = 26` (chép từ chuyến gốc), `ticketsSold = 0`; tuyến gợi ý Limousine (22 chỗ); có xe Limousine rảnh
- **Các bước thực hiện:**
  1. `GET /admin/trips/pending` và `GET /admin/trips/approve/{id}` — đọc dòng "Số ghế"
  2. Chọn xe Limousine đứng đầu (★) + một tài xế → "🚀 Phân công & Kích hoạt"
  3. Lặp lại trên một chuyến khác với xe Ghế ngồi (50 chỗ)
- **Kết quả mong đợi:**
  - Bước 1: danh sách chờ hiện *"Số ghế: theo xe khi phân công"*; màn Duyệt hiện *"theo sức chứa xe được chọn"* (không hiện 26 như số thật)
  - Bước 2: `flash[success]`, chuyến `ACTIVE`, `totalSeats = 22` — **trước bản sửa:** ⛔ *"Chuyến mở bán 26 ghế nhưng xe … chỉ có 22 chỗ"* (lỗi #26)
  - Bước 3: `totalSeats = 50` (bằng sức chứa, không phải "giữ số cũ nếu vừa")
  - Đối trọng: xe chưa gán loại → giữ nguyên số ghế; xe có sức chứa < số vé đã bán → ⛔ *"… chỉ có N chỗ nhưng chuyến đã bán M vé"*, chuyến vẫn `PENDING_APPROVAL`
- **Tự động hoá:** `TripServiceSeatCapacityTest` (3 test `manualApproval_*`). Đã kiểm trên clone 2026-09-24: chuyến 8 (26 ghế tạm) duyệt bằng xe 20 (Limousine) → `ACTIVE`, **22** ghế
---

### TC_APR_017 — MANUAL MODE: vị trí là GỢI Ý — dropdown mời đủ, đúng bến lên đầu, có ghi chú (QĐ-23, CM-5 cách B, CT5b)

- **Mã TC:** TC_APR_017
- **Tên Kịch Bản:** Duyệt thủ công một chuyến tăng cường xuất phát ở bến không có xe rảnh
- **Điều kiện tiên quyết:** chuyến tăng cường 12:30 Vũng Tàu → Miền Đông không xe của TC_AI_020 bước 1
- **Các bước thực hiện:**
  1. `GET /admin/trips/approve/{id}` — đọc ba ô chọn xe, tài xế, phụ xe
  2. Làm TC_AI_019 (một xe và kíp lên Vũng Tàu lúc 08:30), rồi mở lại trang
- **Kết quả mong đợi:**
  - Bước 1: vẫn mời **mọi** xe và người hợp lệ (10 xe, 30 người trên bản sao); ai cũng có ghi chú *"⚠ đang ở Bến xe Miền Đông"* (hay bến khác); xe đang bận không được mời
  - Bước 2: 11A-111.11 và hai người vừa lên Vũng Tàu **đứng đầu**, không ghi chú; những người khác vẫn được mời, kèm ghi chú
  - Lưu bằng một xe ở bến khác vẫn qua — validator không kiểm vị trí (`TripServiceLocationTest.theValidatorDoesNotBlockByLocation`)
- **Đã chạy:** 2026-11-17 trên bản sao: bước 1 — 10 xe / 30 người, 10 / 30 ghi chú; bước 2 — 11A-111.11 đầu, 9 / 28 ghi chú. Form Sửa (chuyến 2535) và API form Tạo (6 tuyến) đối chiếu với vị trí tính bằng SQL trên DB thật: 0 chỗ lệch. Khoá thêm bằng `TripServiceLocationTest.theDropdownsOfferEveryValidChoice_standingFirst_withANoteForTheOthers` và `theCreateFormListsKeepEveryChoice_andPutTheStartStationFirst`


---

### TC_APR_018 — Vòng dự báo: Xác nhận một lượt là kích hoạt cả vòng (CT8b, CM-27)

- **Mã TC:** TC_APR_018
- **Tên Kịch Bản:** Happy path — Admin xác nhận chuyến thêm của một vòng do job đêm tạo
- **Điều kiện tiên quyết:** Hàng chờ duyệt có một vòng dự báo: hai lượt `PENDING_APPROVAL`, cùng xe và cùng tài xế, nhãn "🔁 Vòng dự báo #id · chuyến thêm" và "· lượt đi kèm"
- **Các bước thực hiện:**
  1. `GET /admin/trips/pending`, xem hai lượt
  2. Bấm "✅ Xác nhận" ở một lượt (`POST /admin/trips/confirm`)
- **Kết quả mong đợi:**
  - Bước 1: mỗi lượt có nhãn vòng, dòng nhắc *"Xác nhận hay từ chối một lượt là xác nhận / hủy cả vòng (cùng xe, cùng tài xế)."* và nút "Từ chối cả vòng"
  - Bước 2: cả hai lượt `ACTIVE`, trong cùng một transaction; lượt nào cũng qua cổng xe và kíp của nó. Thông báo: *"✅ Chuyến tăng cường #… đã được kích hoạt thành công! Cả vòng dự báo cũng được kích hoạt: #…, #…."*
  - Một lượt trượt cổng → không lượt nào đổi
- **Đã chạy:** 2026-11-25 trên bản sao `busmanagement_ct8`: xác nhận vòng #51612 → #51612 và #51613 cùng `ACTIVE`
- **Tự động hoá:** `ForecastLoopServiceTest.confirmingOneLeg_activatesTheWholeLoop_andTheManualApprovalPathRefusesALoopLeg`

---

### TC_APR_019 — Vòng dự báo: Từ chối một lượt là hủy cả vòng (CT8b, CM-27)

- **Mã TC:** TC_APR_019
- **Tên Kịch Bản:** Happy path — nửa vòng không chạy được, nên từ chối áp cho cả vòng
- **Điều kiện tiên quyết:** Một vòng dự báo chờ duyệt như TC_APR_018
- **Các bước thực hiện:**
  1. Bấm "Từ chối cả vòng" ở một lượt (`POST /admin/trips/reject/{id}`), đồng ý hộp xác nhận
- **Kết quả mong đợi:**
  - Cả hai lượt `CANCELLED` qua FSM, xe và tài xế được trả lại
  - Thông báo: *"Đã từ chối chuyến tăng cường #…. Cả vòng dự báo cũng được hủy: #…, #…."*
  - Job đêm không đề xuất lại khung đó (TC_RC_018)
- **Đã chạy:** 2026-11-25 trên bản sao `busmanagement_ct8`: từ chối vòng #51616 → #51616 và #51617 cùng `CANCELLED`
- **Tự động hoá:** `ForecastLoopServiceTest.rejectingOneLeg_cancelsTheWholeLoop`

---

### TC_APR_020 — Vòng dự báo: đường duyệt tay (đổi xe, tài xế) không nhận lượt của vòng (CT8b, CM-27)

- **Mã TC:** TC_APR_020
- **Tên Kịch Bản:** Error/Edge — đổi xe một lượt là vỡ vòng
- **Điều kiện tiên quyết:** Một vòng dự báo chờ duyệt
- **Các bước thực hiện:**
  1. `GET /admin/trips/approve/{id}` của một lượt — đọc phụ đề
  2. Gửi POST `/admin/trips/approve` cho lượt đó với một xe khác
- **Kết quả mong đợi:**
  - Bước 1: phụ đề *"Lượt của một vòng do job đêm tạo từ dự báo (vòng #…) — Xác nhận hay Từ chối áp cho cả vòng, cùng xe và cùng tài xế"*
  - Bước 2: lỗi *"Chuyến #… thuộc vòng dự báo #… (cùng một xe và một tài xế cho cả vòng): hãy bấm Xác nhận để kích hoạt cả vòng, hoặc Từ chối để hủy cả vòng."*; cả hai lượt vẫn chờ duyệt
- **Đã chạy:** 2026-11-25 trên bản sao `busmanagement_ct8`: bị từ chối đúng câu
- **Tự động hoá:** `ForecastLoopServiceTest.confirmingOneLeg_activatesTheWholeLoop_andTheManualApprovalPathRefusesALoopLeg`


---

### TC_APR_021 — Vòng giữ xe: nhãn trên Hàng chờ duyệt, xác nhận / từ chối cả vòng (CT9, CM-29, CM-27)

- **Mã TC:** TC_APR_021
- **Tên Kịch Bản:** Happy path — Admin duyệt một vòng giữ xe do job đêm tạo
- **Điều kiện tiên quyết:** Hàng chờ duyệt có một vòng giữ xe (hai chuyến thêm, cùng xe, cùng tài xế)
- **Các bước thực hiện:**
  1. `GET /admin/trips/pending`, xem hai lượt; mở `/admin/trips/approve/{id}` của một lượt
  2. Bấm "✅ Xác nhận" ở chuyến thêm về (`POST /admin/trips/confirm`)
  3. Với một vòng giữ khác: bấm "Từ chối cả vòng"
- **Kết quả mong đợi:**
  - Bước 1: nhãn "🔁 Vòng dự báo #… · giữ xe · chuyến thêm đi" / "· giữ xe · chuyến thêm về", dòng nhắc *"Vòng giữ xe: xe và kíp lái chờ ở bến xa giữa chuyến thêm đi và chuyến thêm về."*; phụ đề màn Duyệt *"Lượt của một vòng giữ xe do job đêm tạo từ dự báo (vòng #…) — …"*
  - Bước 2: cả hai lượt `ACTIVE`, thông báo *"… Cả vòng dự báo cũng được kích hoạt: #…, #…."*
  - Bước 3: cả hai lượt `CANCELLED`; job đêm không đề xuất lại hai khung đó (TC_RC_024)
- **Đã chạy:** 2026-11-25 trên bản sao `busmanagement_ct9`: xác nhận #51617 → #51616 và #51617 `ACTIVE`; từ chối #51618 → #51618 và #51619 `CANCELLED`
- **Tự động hoá:** `ForecastLoopServiceTest.aHeldCard_becomesOneLoopOfTwoMarkedExtras_keptOnARerun_andConfirmedAsAWhole`

### TC_APR_022 — Vòng dự báo chờ duyệt: form Sửa khoá tuyến, giờ, xe, kíp và trạng thái; giá vẫn sửa được (lỗi #37)

- **Mã TC:** TC_APR_022
- **Tên Kịch Bản:** Error + không-mời — form Sửa không đi vòng qua luật duyệt cả vòng (CM-27)
- **Điều kiện tiên quyết:** Một vòng dự báo chờ duyệt (job đêm vừa lập)
- **Các bước thực hiện:**
  1. Mở `/admin/trip-management/trips/edit/{id}` của một lượt
  2. POST tay form Sửa với tài xế khác, rồi với xe khác, rồi với `status=ACTIVE`, rồi với giờ đi dời 20 phút
  3. POST form Sửa chỉ đổi giá
- **Kết quả mong đợi:**
  - Bước 1: khung vàng "Một số ô bị khoá" nêu ba lý do; ô tuyến, xe, tài xế, phụ xe bị khoá, ô giờ chỉ đọc; select trạng thái chỉ có `PENDING_APPROVAL`; form vẫn gửi giá trị cũ bằng ô ẩn
  - Bước 2: mỗi lần một câu từ chối kèm "Chưa có thay đổi nào được lưu."; DB không đổi; cả vòng vẫn chờ duyệt
  - Bước 3: "Cập nhật chuyến xe thành công!"; giá mới được lưu
- **Đã chạy:** 2026-12-18 trên bản sao DB thật: vòng #51945 (#51946 là lượt về) — tài xế 29 → 30, xe 10 → 2, `status=ACTIVE` bị từ chối; giá 300.000 → 280.000 lưu được
- **Tự động hoá:** `ForecastLoopServiceTest.aPendingLoopLeg_offersNoOtherStatus_andRefusesAnotherTime`, `aPendingLoopLeg_takesANewPriceAndSeatCount_butRefusesAnotherDriver`

### TC_APR_023 — Vòng dự báo chờ duyệt: Hủy một lượt = Từ chối cả vòng; Xóa một lượt = rút cả vòng (lỗi #37)

- **Mã TC:** TC_APR_023
- **Tên Kịch Bản:** Happy path — nút Hủy, Xóa của danh sách chuyến theo cả vòng
- **Điều kiện tiên quyết:** Hai vòng dự báo chờ duyệt A và B
- **Các bước thực hiện:**
  1. Danh sách chuyến: bấm Xóa ở lượt về của vòng A
  2. Bấm Hủy ở lượt về của vòng B
  3. Chạy job đêm ("Chạy ngay")
- **Kết quả mong đợi:**
  - Hộp xác nhận nói rõ: Hủy là "TỪ CHỐI cả vòng … job đêm không đề xuất lại khung này"; Xóa là "xóa mềm CẢ VÒNG … Job đêm được lập lại vòng nếu dự báo vẫn cần"
  - Bước 1: *"✅ Đã xóa cả vòng dự báo: chuyến #…, #…."*; cả hai lượt `is_deleted = 1`
  - Bước 2: *"Đã hủy cả vòng dự báo: chuyến #…, #…."*; cả hai lượt `CANCELLED`
  - Bước 3: khung của vòng A có vòng mới; khung của vòng B thì không, khung "Job đêm" ghi *"Không đề xuất lại 1 khung mà Admin đã từ chối vòng dự báo."*
- **Đã chạy:** 2026-12-18 trên bản sao DB thật: Xóa #51946 → #51945, #51946 xoá mềm; Hủy #51948 → #51947, #51948 `CANCELLED`; chạy lại → vòng mới #51951 ở khung 25/12 18:00 của vòng A, khung của vòng B không được lập lại
- **Tự động hoá:** `ForecastLoopServiceTest.cancellingAPendingLoopLeg_rejectsTheWholeLoop_soTheSlotIsNotProposedAgain`, `deletingAPendingLoopLeg_withdrawsTheWholeLoop_soTheJobMayProposeItAgain`

### TC_APR_024 — Vòng dự báo đã duyệt: khoá tuyến, giờ; đổi xe thì được hỏi đổi cả lượt kia; Hủy, Xóa theo cả vòng hoặc không lượt nào (lỗi #37)

- **Mã TC:** TC_APR_024
- **Tên Kịch Bản:** Happy path + Error — vòng đã duyệt là chuyến thật
- **Điều kiện tiên quyết:** Một vòng dự báo đã duyệt, hai lượt `ACTIVE`, chưa bán vé
- **Các bước thực hiện:**
  1. Mở form Sửa của lượt về; POST tay với `status=CANCELLED`, rồi với giờ đi khác, rồi với tuyến khác
  2. POST form Sửa với xe khác
  3. Cho lượt đi có 1 vé; xem danh sách chuyến và Bảng điều hành; POST tay Hủy, Xóa lượt về và Hủy ở Bảng điều hành
  4. Trả lượt đi về 0 vé; bấm Hủy ở Bảng điều hành
  5. Xóa lượt về (đã `CANCELLED`)
- **Kết quả mong đợi:**
  - Bước 1: ô tuyến, giờ chỉ đọc; select trạng thái không có `CANCELLED`; cả ba POST bị từ chối kèm "Chưa có thay đổi nào được lưu."
  - Bước 2: lưu được; danh sách chuyến hiện **một** hộp nhắc về lượt kia. "Đổi ngay": lượt kia cùng xe, cùng kíp, số ghế theo xe mới (2026-12-23; trước đó chỉ là một lời cảnh báo)
  - Bước 3: không lượt nào có nút Hủy, Xóa; ba POST bị từ chối, câu báo nêu vé của lượt đi; không lượt nào đổi
  - Bước 4: *"Đã hủy cả vòng dự báo: chuyến #…, #…."*; hai lượt `CANCELLED`
  - Bước 5: chỉ lượt đó bị xoá mềm
- **Đã chạy:** 2026-12-18 trên bản sao DB thật, vòng #51905/#51906 (vé của #51905 đặt bằng SQL trên bản sao, vì quầy xếp chuyến chính trước); đổi xe 2 → 14 cảnh báo đúng *"lượt #51905 (xe 29A-001.02)"*. 2026-12-23: vòng #52044/#52043, đổi lượt đi sang xe 29A-001.10, "Đổi ngay" → cả hai lượt xe 29A-001.10
- **Tự động hoá:** `ForecastLoopServiceTest.anApprovedLoopLeg_takesAnotherBus_andTheOtherLegIsOfferedTheSameBus`, `cancellingAnApprovedLoopLeg_cancelsTheWholeLoop_unlessALegHasTickets`

### TC_APR_025 — Màn Duyệt hiện giờ lái của ngày chuyến chạy (lỗi #44)

- **Mã TC:** TC_APR_025
- **Tên Kịch Bản:** Happy path — con số trên màn hình là con số mà luật 8h/ngày so
- **Điều kiện tiên quyết:** Một chuyến chờ duyệt vài ngày tới, tài xế có `totalDrivingHours24h` = 9.0
- **Các bước thực hiện:**
  1. Mở màn Duyệt của chuyến đã được gán đủ
  2. Mở màn Duyệt của một chuyến chưa gán được (phân công thủ công); thêm một ô tài xế phụ
- **Kết quả mong đợi:**
  - Bước 1: *"Ngày dd/MM: lái X h / 8h"*, X = tổng giờ các chuyến người đó lái trong ngày đó, kể cả chuyến này; không có số 9.0
  - Bước 2: ba dropdown (chính, phụ, phụ xe) ghi cùng một số giờ cho cùng một người
- **Đã chạy:** 2026-12-23 trên bản sao DB thật: vòng #52043 / #52044 (hai lượt cùng ngày) ghi 7.0h, khớp SQL
- **Tự động hoá:** `AdminTripApproveHoursTest` (4 test)

---

<a name="module-6"></a>
## MODULE 6: TẦNG BẢO MẬT & CẤU HÌNH (Security & Configuration)
**Config:** `SecurityConfig`, `DataInitializer`

---

### TC_SEC_001 — SecurityConfig: Tất cả request được phép không cần xác thực

- **Mã TC:** TC_SEC_001
- **Tên Kịch Bản:** Xác nhận cấu hình `anyRequest().permitAll()` hoạt động đúng — tất cả URL đều truy cập được mà không cần đăng nhập
- **Điều kiện tiên quyết:** Application đang chạy, SecurityConfig được load
- **Các bước thực hiện:**
  1. Truy cập không có session/cookie: `GET /admin/buses`
  2. `GET /admin/stations`
  3. `GET /admin/trip-management/trips`
  4. `GET /admin/trips/pending`
  5. `GET /api/admin/trips/available-resources?departure=2026-09-01T08:00&arrival=2026-09-01T10:00`
- **Kết quả mong đợi:**
  - Tất cả 5 request đều trả về HTTP 200 (không phải 401, 403, hoặc redirect đến `/login`)
  - Không có header `WWW-Authenticate` trong response
  - Không có pop-up nhập username/password của browser (HTTP Basic đã tắt)

---

### TC_SEC_002 — SecurityConfig: CSRF được tắt — POST request không cần CSRF token

- **Mã TC:** TC_SEC_002
- **Tên Kịch Bản:** Xác nhận CSRF protection đã được disable — form POST không cần `_csrf` token
- **Điều kiện tiên quyết:** Application chạy với SecurityConfig load
- **Các bước thực hiện:**
  1. `POST /admin/buses/create` với form data hợp lệ, **KHÔNG gửi** `_csrf` token
  2. `POST /admin/stations/create` tương tự
  3. `POST /admin/trip-management/trips/create` tương tự
- **Kết quả mong đợi:**
  - HTTP 302 Redirect (không phải 403 Forbidden)
  - Không có response body chứa "Invalid CSRF Token"
  - Form submission thành công

---

### TC_SEC_003 — SecurityConfig: Form Login đã tắt — không có trang /login mặc định

- **Mã TC:** TC_SEC_003
- **Tên Kịch Bản:** Xác nhận Spring Security không tự tạo trang login khi `formLogin(form -> form.disable())`
- **Điều kiện tiên quyết:** Application chạy
- **Các bước thực hiện:**
  1. `GET /login`
- **Kết quả mong đợi:**
  - HTTP 404 Not Found (Spring Security không tạo endpoint `/login` mặc định)
  - KHÔNG phải HTTP 200 với form đăng nhập

---

### TC_SEC_004 — SecurityConfig: HTTP Basic Authentication đã tắt

- **Mã TC:** TC_SEC_004
- **Tên Kịch Bản:** Xác nhận không có hộp thoại nhập username/password khi gửi request Authorization header
- **Điều kiện tiên quyết:** Application chạy
- **Các bước thực hiện:**
  1. Gửi `GET /admin/buses` với header `Authorization: Basic dXNlcjpwYXNz` (base64 của "user:pass")
- **Kết quả mong đợi:**
  - HTTP 200 (không phải 401 với `WWW-Authenticate: Basic realm="..."`)
  - Header `WWW-Authenticate` không xuất hiện trong response
  - Request được xử lý bình thường

---

### TC_SEC_005 — DataInitializer: Dữ liệu seed được tái tạo đúng khi khởi động với profile `demo`

- **Mã TC:** TC_SEC_005
- **Tên Kịch Bản:** Kiểm tra `DataInitializer.run()` xóa dữ liệu cũ và tạo lại đúng bộ seed data
- **Điều kiện tiên quyết:** Có dữ liệu cũ trong DB từ lần chạy trước
- **Các bước thực hiện:**
  1. Khởi động ứng dụng **với profile `demo`**: `./mvnw spring-boot:run -Dspring-boot.run.profiles=demo`
  2. Kiểm tra DB sau khi khởi động
- **Kết quả mong đợi:**
  - Thứ tự xóa: `trips → drivers → users → buses → busTypes → routeStations → routes → stations` (đúng thứ tự FK)
  - Tạo lại: 3 BusType (Limousine/22, Giường nằm/40, Ghế ngồi/50)
  - Tạo 30+ tài xế theo các nhóm A-G
  - Tạo xe với các trạng thái READY/REPAIRING/TRAVELING như đã định nghĩa
  - Tạo 8 bến xe, 10 tuyến đường (trong đó 3 cặp hai chiều quanh Miền Đông: Cần Thơ, Đà Lạt, Vũng Tàu — cùng km, thời gian, loại xe), các chuyến test TRIP1-TRIPX ở trạng thái ACTIVE
  - Log: `"🧪 [Demo Setup] Đang khởi tạo dữ liệu test..."`

---

### TC_SEC_005B — DataInitializer KHÔNG chạy ở profile mặc định (dữ liệu được giữ nguyên)

- **Mã TC:** TC_SEC_005B
- **Tên Kịch Bản:** Kiểm tra `@Profile("demo")` chặn `DataInitializer` ở profile mặc định — dữ liệu sống sót qua restart
- **Điều kiện tiên quyết:** DB `busmanagement` có sẵn dữ liệu (VD: N chuyến)
- **Các bước thực hiện:**
  1. Khởi động ứng dụng **không kèm cờ profile**: `./mvnw spring-boot:run`
  2. Đếm lại số chuyến trong DB
- **Kết quả mong đợi:**
  - Log KHÔNG xuất hiện dòng `"🧪 [Demo Setup] Đang khởi tạo dữ liệu test..."`
  - Log hiển thị `No active profile set, falling back to 1 default profile: "default"`
  - Số chuyến vẫn đúng bằng N — không có bản ghi nào bị xóa hay seed thêm
  - Cột `trips.created_at` tồn tại (`ddl-auto=update` tự bổ sung mà không drop bảng)

---

### TC_SEC_005C — Test suite không đụng vào database thật

- **Mã TC:** TC_SEC_005C
- **Tên Kịch Bản:** Kiểm tra `src/test/resources/application.properties` cách ly test khỏi DB `busmanagement`
- **Điều kiện tiên quyết:** DB `busmanagement` có sẵn dữ liệu (VD: N chuyến)
- **Các bước thực hiện:**
  1. Chạy `./mvnw test`
  2. Đếm lại số chuyến trong `busmanagement`
- **Kết quả mong đợi:**
  - Test pass (`BUILD SUCCESS`)
  - Database `busmanagement_test` được tự động tạo (`createDatabaseIfNotExist=true`)
  - Số chuyến trong `busmanagement` vẫn đúng bằng N — test không xóa dữ liệu thật
  - Log KHÔNG xuất hiện `"🧪 [Demo Setup]"` (test không kích hoạt profile `demo`)

---

### TC_SEC_006 — DataInitializer: Tài xế với totalDrivingHours24h được cộng đúng vào tổng giờ lái hôm nay

- **Mã TC:** TC_SEC_006
- **Tên Kịch Bản:** Kiểm tra mock seed `totalDrivingHours24h` được cộng dồn vào `getDrivingHoursForDate()` đúng
- **Điều kiện tiên quyết:**
  - "Benjamin Shaw" có `totalDrivingHours24h = 7.0` *(đặt tay bằng SQL trên bản sao: từ 2026-12-26 dữ liệu mẫu để 0 cho mọi người)*
  - Ngày hôm nay không có chuyến nào của tài xế này trong DB (chỉ có mock seed)
- **Các bước thực hiện:**
  1. Gọi `getDrivingHoursForDate(txDaLai7h, LocalDateTime.now(), null)`
- **Kết quả mong đợi:**
  - `hoursFromTrips = 0.0` (không có chuyến thực nào hôm nay)
  - `date.toLocalDate().equals(LocalDateTime.now().toLocalDate())` → TRUE
  - `baseHours = 7.0` → `hoursFromTrips += 7.0`
  - Kết quả trả về: `7.0`
  - Tài xế này chỉ còn có thể nhận chuyến có `effectiveHours <= 1.0` (8 - 7 = 1h)

---

<a name="module-7"></a>
## MODULE 7: QUẢN LÝ SỰ CỐ (Incident Management)

> Module này tương ứng Phase 2 của `docs/development/THESIS_ROADMAP.md`.
> Điểm vào: Dashboard → **"Quản Lý Sự Cố"**, hoặc `/admin/incidents`.
>
> **CẢNH BÁO KHI TEST:** chạy app ở profile **mặc định**
> (`./mvnw spring-boot:run -Dspring-boot.run.jvmArguments="-Dserver.port=8099"`).
> **Không** dùng `-Dspring-boot.run.profiles=demo` — profile đó **xóa sạch** database.

### NHÓM 7.1: CRUD CƠ BẢN

### TC_INC_001 — Hiển thị danh sách sự cố và dải thống kê

- **Mã TC:** TC_INC_001
- **Tên Kịch Bản:** Admin mở trang quản lý sự cố
- **Điều kiện tiên quyết:** Có ít nhất 1 sự cố trong DB
- **Các bước thực hiện:**
  1. `GET /admin/incidents`
- **Kết quả mong đợi:**
  - Trang trả HTTP 200, không có lỗi template
  - Bảng liệt kê sự cố, **mới nhất xếp trước** (sắp theo thời điểm báo giảm dần)
  - 3 ô đếm hiển thị đúng số lượng theo trạng thái: **Mới ghi nhận** / **Đang xử lý** / **Đã xử lý xong** — tổng 3 ô phải khớp số dòng trong bảng
  - Danh sách rỗng → hiện dòng "Chưa có sự cố nào được ghi nhận."

---

### TC_INC_002 — Ghi nhận sự cố đầy đủ thông tin (Happy Path)

- **Mã TC:** TC_INC_002
- **Tên Kịch Bản:** Admin ghi sự cố có gắn cả chuyến và tài xế
- **Điều kiện tiên quyết:** Tồn tại ít nhất 1 xe, 1 tài xế, và 1 chuyến **nằm trong phạm vi mời của dropdown** — `ACTIVE`/`DEPARTED` (mọi ngày) hoặc `COMPLETED`/`CANCELLED` khởi hành trong 7 ngày gần đây (từ 2026-09-21, xem TC_INC_019); một chuyến hoàn thành cũ hơn không xuất hiện trong dropdown
- **Các bước thực hiện:**
  1. `GET /admin/incidents/create`
  2. Chọn Xe, Loại sự cố, Chuyến, Tài xế, Trạng thái; nhập Mô tả
  3. Bấm **Lưu Sự Cố**
- **Kết quả mong đợi:**
  - `flash[success]` = `"Đã ghi nhận sự cố mới!"`, redirect về `/admin/incidents`
  - Dòng mới hiển thị đúng biển số xe, `#id` + tuyến của chuyến, tên tài xế
  - Cột **Thời Điểm Báo** được tự động đóng dấu (Admin không nhập tay)

---

### TC_INC_003 — Ghi nhận sự cố ngoài hành trình (chuyến & tài xế bỏ trống)

- **Mã TC:** TC_INC_003
- **Tên Kịch Bản:** Xe hỏng trong bãi — không thuộc chuyến nào, không rõ người báo
- **Điều kiện tiên quyết:** Tồn tại ít nhất 1 xe
- **Các bước thực hiện:**
  1. `GET /admin/incidents/create`
  2. Chỉ chọn **Xe** + **Loại sự cố**; để Chuyến = "-- Không thuộc chuyến nào --", Tài xế = "-- Không xác định --"
  3. Lưu
- **Kết quả mong đợi:**
  - Lưu thành công (chuyến và tài xế là **tùy chọn**)
  - DB: `trip_id = NULL`, `driver_id = NULL` (chuỗi rỗng được chuyển thành NULL)
  - Cột Chuyến hiển thị **"Ngoài hành trình"**, cột Tài xế hiển thị **"—"**

---

### TC_INC_004 — Chặn ghi sự cố khi không chọn xe

- **Mã TC:** TC_INC_004
- **Tên Kịch Bản:** Admin cố lưu sự cố mà không gắn xe
- **Điều kiện tiên quyết:** Không có
- **Các bước thực hiện:**
  1. `POST /admin/incidents/create` với trường Xe bỏ trống
- **Kết quả mong đợi:**
  - `flash[error]` = `"Lỗi: Sự cố bắt buộc phải gắn với một xe cụ thể!"`
  - Redirect về `/admin/incidents/create`, **không** bản ghi nào được tạo
  - *(Ghi chú: form có `required` phía trình duyệt; test này nhắm ràng buộc tầng server)*

---

### TC_INC_005 — Sửa sự cố: Thời điểm báo không bao giờ thay đổi

- **Mã TC:** TC_INC_005
- **Tên Kịch Bản:** Admin sửa mô tả/loại của một sự cố nhiều lần
- **Điều kiện tiên quyết:** Tồn tại sự cố ID=X đã có `reported_at`
- **Các bước thực hiện:**
  1. `GET /admin/incidents/edit/X` → đổi Mô tả → Lưu
  2. Lặp lại bước 1 lần nữa
- **Kết quả mong đợi:**
  - `flash[success]` = `"Cập nhật sự cố thành công!"`
  - Cột **Thời Điểm Báo** giữ **nguyên giá trị ban đầu** sau cả 2 lần sửa

---

### NHÓM 7.2: VÒNG ĐỜI TRẠNG THÁI (KHÔNG CÓ FSM)

> Khác với `TripStatus`, `IncidentStatus` **không** bị FSM ràng buộc: Admin được
> chuyển tự do giữa 3 giá trị, kể cả mở lại sự cố đã đóng. Ràng buộc duy nhất là
> mốc **Xử Lý Xong Lúc**, do hệ thống tự quản lý — không nhập tay.

### TC_INC_006 — Chuyển sang "Đã xử lý xong" → tự đóng dấu thời điểm

- **Mã TC:** TC_INC_006
- **Điều kiện tiên quyết:** Sự cố ID=X đang ở trạng thái **Mới ghi nhận**, cột Xử Lý Xong Lúc = "—"
- **Các bước thực hiện:**
  1. `GET /admin/incidents/edit/X` → đổi Trạng thái → **Đã xử lý xong** → Lưu
- **Kết quả mong đợi:**
  - Cột **Xử Lý Xong Lúc** tự điền thời điểm hiện tại

---

### TC_INC_007 — Mở lại sự cố đã đóng → gỡ mốc thời điểm

- **Mã TC:** TC_INC_007
- **Tên Kịch Bản:** Admin đóng nhầm một sự cố và mở lại (nghiệp vụ hợp lệ, không bị chặn)
- **Điều kiện tiên quyết:** Sự cố ID=X đang **Đã xử lý xong**, đã có mốc Xử Lý Xong Lúc
- **Các bước thực hiện:**
  1. `GET /admin/incidents/edit/X` → đổi Trạng thái → **Đang xử lý** → Lưu
- **Kết quả mong đợi:**
  - Chuyển trạng thái **thành công** (không có FSM chặn, `RESOLVED` không phải trạng thái cuối)
  - Cột **Xử Lý Xong Lúc** bị **xóa về "—"** (`resolved_at = NULL`)

---

### TC_INC_008 — Tạo mới trực tiếp ở trạng thái "Đã xử lý xong"

- **Mã TC:** TC_INC_008
- **Tên Kịch Bản:** Admin ghi nhận hồi tố một sự cố đã xử lý xong
- **Các bước thực hiện:**
  1. `GET /admin/incidents/create` → chọn Xe + Loại → Trạng thái = **Đã xử lý xong** → Lưu
- **Kết quả mong đợi:**
  - Mốc **Xử Lý Xong Lúc** được đóng dấu **ngay khi tạo**

---

### TC_INC_009 — Xóa sự cố: Không bị chặn

- **Mã TC:** TC_INC_009
- **Tên Kịch Bản:** Admin xóa một bản ghi sự cố ghi nhầm
- **Điều kiện tiên quyết:** Tồn tại sự cố ID=X ở bất kỳ trạng thái nào
- **Các bước thực hiện:**
  1. `GET /admin/incidents/delete/X` → xác nhận
- **Kết quả mong đợi:**
  - `flash[success]` = `"Xóa bản ghi sự cố thành công!"`
  - Xóa được **ngay, không ràng buộc** — một báo cáo ghi nhầm không phải lịch sử vận hành theo nghĩa của chuyến/tuyến
  - Đây cũng là lối thoát duy nhất cho TC_INC_010

---

### NHÓM 7.3: RÀNG BUỘC TOÀN VẸN VỚI XE / TÀI XẾ

> Toàn vẹn tham chiếu ở đây được canh ở **tầng service**, không phải ở DB: JDBC URL
> đặt `foreign_key_checks=0` nên MySQL **không** chặn bản ghi mồ côi.

### TC_INC_010 — Chặn xóa xe khi xe còn bản ghi sự cố

- **Mã TC:** TC_INC_010
- **Tên Kịch Bản:** Admin cố xóa cứng một chiếc xe đang có sự cố gắn với nó
- **Điều kiện tiên quyết:** Xe ID=X **chưa từng có chuyến nào** (để cô lập ràng buộc sự cố) nhưng **có ít nhất 1 sự cố**
- **Các bước thực hiện:**
  1. `GET /admin/buses/delete/X`
- **Kết quả mong đợi:**
  - `flash[error]` = `"Lỗi: Không thể xóa xe này vì đang có bản ghi sự cố gắn với nó. Hãy xóa các bản ghi sự cố của xe ở màn hình Quản Lý Sự Cố trước, hoặc đổi trạng thái xe sang bảo trì thay vì xóa cứng!"`
  - DB: xe ID=X **vẫn còn**, sự cố **vẫn còn**
  - *(Vì Xe là trường **bắt buộc** của sự cố nên không thể gỡ liên kết — bắt buộc phải xóa bản ghi sự cố trước)*

---

### TC_INC_011 — Xóa xe thành công sau khi đã dọn hết sự cố

- **Mã TC:** TC_INC_011
- **Tên Kịch Bản:** Chứng minh ràng buộc TC_INC_010 là lời nhắc dọn dẹp, **không phải ngõ cụt**
- **Điều kiện tiên quyết:** Tiếp nối TC_INC_010
- **Các bước thực hiện:**
  1. Xóa toàn bộ sự cố của xe ID=X (`/admin/incidents/delete/...`)
  2. `GET /admin/buses/delete/X`
- **Kết quả mong đợi:**
  - `flash[success]` = `"Xóa xe thành công!"`, xe ID=X không còn trong DB

---

### TC_INC_012 — Chặn xóa tài xế khi tài xế còn bản ghi sự cố

- **Mã TC:** TC_INC_012
- **Điều kiện tiên quyết:** Tài xế ID=Y **chưa từng được phân công chuyến nào**, nhưng có ít nhất 1 sự cố ghi nhận tài xế đó
- **Các bước thực hiện:**
  1. `GET /admin/drivers/delete/Y`
- **Kết quả mong đợi:**
  - `flash[error]` = `"Lỗi: Không thể xóa tài xế này vì đang có bản ghi sự cố gắn với họ. Hãy gỡ tài xế khỏi các bản ghi sự cố đó (chọn 'Không xác định') hoặc xóa các bản ghi đó trước, hoặc khóa hồ sơ (bỏ tick 'Đang hoạt động') thay vì xóa cứng!"`
  - DB: hồ sơ tài xế và tài khoản `User` đi kèm **vẫn còn**

---

### TC_INC_013 — Gỡ tài xế khỏi sự cố → xóa tài xế thành công, sự cố vẫn còn

- **Mã TC:** TC_INC_013
- **Tên Kịch Bản:** Lối thoát **riêng** của nhánh tài xế — khác với xe, không cần xóa bản ghi sự cố
- **Điều kiện tiên quyết:** Tiếp nối TC_INC_012
- **Các bước thực hiện:**
  1. `GET /admin/incidents/edit/Z` → đổi Tài xế về **"-- Không xác định --"** → Lưu
  2. `GET /admin/drivers/delete/Y`
- **Kết quả mong đợi:**
  - Sau bước 1: sự cố Z có `driver_id = NULL`, cột Tài xế hiển thị "—"
  - Sau bước 2: `flash[success]` = `"Xóa tài xế thành công!"`; hồ sơ tài xế **và** `User` đi kèm bị xóa (cascade)
  - **Sự cố Z vẫn tồn tại** — không mất dữ liệu sự cố khi xóa tài xế

---

### TC_INC_014 — Sự cố đã "Đã xử lý xong" VẪN chặn xóa xe

- **Mã TC:** TC_INC_014
- **Tên Kịch Bản:** Xác nhận ràng buộc **không** lọc theo trạng thái sự cố (quyết định có chủ đích)
- **Điều kiện tiên quyết:** Xe ID=X không có chuyến, chỉ có **1 sự cố duy nhất ở trạng thái "Đã xử lý xong"**
- **Các bước thực hiện:**
  1. `GET /admin/buses/delete/X`
- **Kết quả mong đợi:**
  - **Vẫn bị chặn**, cùng thông báo như TC_INC_010; xe ID=X vẫn còn
  - Đây là hành vi **đúng theo thiết kế**, không phải bug: ràng buộc bảo vệ toàn vẹn tham chiếu, không phải "việc còn đang mở". Lịch sử sự cố đã đóng chính là dữ liệu Phase 7 sẽ dùng để xếp hạng đề xuất thay xe

---

### TC_INC_015 — Xe có cả chuyến lẫn sự cố: ràng buộc chuyến báo trước

- **Mã TC:** TC_INC_015
- **Điều kiện tiên quyết:** Xe ID=1 có **≥1 chuyến** và **≥1 sự cố**
- **Các bước thực hiện:**
  1. `GET /admin/buses/delete/1`
- **Kết quả mong đợi:**
  - Hiện thông báo của **ràng buộc chuyến** trước (`"...xe đã có dữ liệu lịch sử vận hành hoặc phân công..."`), vì ràng buộc chuyến được kiểm tra trước
  - Ràng buộc sự cố chỉ lộ ra khi đã dọn hết chuyến — Admin gặp **2 bức tường nối tiếp**, đây là hành vi đã biết

---

### NHÓM 7.4: CÁC TÁC ĐỘNG CỐ TÌNH **KHÔNG** XẢY RA

> Nhóm này kiểm chứng những gì **không** được phép xảy ra. Đây là **scope đã duyệt**
> (xem Hidden Cost #6 trong roadmap), không phải thiếu sót.

### TC_INC_016 — Ghi sự cố KHÔNG tự đổi trạng thái xe

- **Mã TC:** TC_INC_016
- **Điều kiện tiên quyết:** Xe ID=X đang ở trạng thái **READY**
- **Các bước thực hiện:**
  1. Ghi 1 sự cố loại **Xe hỏng**, trạng thái **Mới ghi nhận**, cho xe ID=X
  2. Mở `/admin/buses`
- **Kết quả mong đợi:**
  - Xe ID=X **vẫn READY** — ghi sự cố **không** tự chuyển xe sang bảo trì
  - Đưa xe vào bảo trì vẫn là thao tác **thủ công** ở màn hình Quản Lý Xe

---

### TC_INC_017 — Xe đang có sự cố mở VẪN được gán cho chuyến mới

- **Mã TC:** TC_INC_017
- **Tên Kịch Bản:** Xác nhận sự cố **không** tham gia vào luồng gán tài nguyên
- **Điều kiện tiên quyết:** Tiếp nối TC_INC_016 (xe ID=X có sự cố "Xe hỏng" đang mở, vẫn READY)
- **Các bước thực hiện:**
  1. Tạo chuyến mới / để hệ thống tự gán tài nguyên cho khung giờ mà xe ID=X rảnh
- **Kết quả mong đợi:**
  - Xe ID=X **vẫn được gán bình thường**, không cảnh báo gì
  - Tương tự với tài xế: sự cố loại **Sự cố nhân sự** **không** loại tài xế khỏi luồng gán
  - Sợi dây duy nhất nối sự cố với điều hành là Admin **tự** đổi trạng thái xe sang bảo trì

---

### TC_INC_018 — Xóa mềm chuyến đang được sự cố tham chiếu

- **Mã TC:** TC_INC_018
- **Tên Kịch Bản:** Hành vi đã biết — không crash, nhưng hiển thị gây hiểu nhầm
- **Điều kiện tiên quyết:** Sự cố ID=Z đang gắn với chuyến ID=T
- **Các bước thực hiện:**
  1. Xóa mềm chuyến ID=T
  2. Mở `/admin/incidents` và `/admin/incidents/edit/Z`
- **Kết quả mong đợi:**
  - Cả 2 trang **vẫn trả HTTP 200**, không ném lỗi
  - Sự cố Z hiển thị **"Ngoài hành trình"** như thể chưa từng có chuyến — hiển thị này **gây hiểu nhầm** nhưng đã được chấp nhận
  - ⚠️ Nếu **lưu lại** sự cố Z ở trạng thái đó, `trip_id` bị xóa **vĩnh viễn** (chuyến đã xóa mềm không còn trong dropdown)

---

### NHÓM 7.5: PHẠM VI MỜI CỦA DROPDOWN "CHUYẾN XE LIÊN QUAN" (2026-09-21)

> Dropdown không còn đổ toàn bộ lịch sử chuyến (2.222 option / 353 KB / 1,2 s mỗi
> lần mở form trên dữ liệu 2026-09-21). Nó chỉ **mời** các chuyến còn có thật để gắn
> một sự cố vào: `ACTIVE`/`DEPARTED` mọi ngày, `COMPLETED`/`CANCELLED` khởi hành
> trong `AdminIncidentController.RECENT_TRIP_DAYS` = 7 ngày gần đây, mới nhất lên
> đầu (`TripService.getRunningAndRecentTrips(since)`). Đây là **phạm vi mời, không
> phải luật**: `IncidentService` không kiểm chuyến thuộc cửa sổ nào.

### TC_INC_019 — Dropdown chuyến chỉ mời chuyến đang vận hành hoặc vừa kết thúc

- **Mã TC:** TC_INC_019
- **Tên Kịch Bản:** Nội dung dropdown khớp đúng luật chọn, đối chiếu bằng SQL
- **Điều kiện tiên quyết:** DB có chuyến ở đủ 5 trạng thái, gồm chuyến `COMPLETED` cũ hơn 7 ngày (dữ liệu backfill) và chuyến `PENDING_APPROVAL`
- **Các bước thực hiện:**
  1. `GET /admin/incidents/create`, lấy tập `value` của các `<option>` trong `<select name="trip">`
  2. Chạy SQL: `SELECT id FROM trips WHERE is_deleted = false AND (status IN ('ACTIVE','DEPARTED') OR (status IN ('COMPLETED','CANCELLED') AND departure_time >= NOW() - INTERVAL 7 DAY))`
- **Kết quả mong đợi:**
  - Hai tập id **bằng nhau** (đo 2026-09-21: 99 = 4 `ACTIVE` + 5 `DEPARTED` + 82 `COMPLETED` + 8 `CANCELLED`)
  - Không có chuyến `PENDING_APPROVAL` nào; không có chuyến `COMPLETED` khởi hành trước cửa sổ
  - Option đầu tiên là chuyến khởi hành **mới nhất** (`ORDER BY departure_time DESC`)
  - Dòng gợi ý dưới select nêu đúng số ngày (7), lấy từ model chứ không hardcode trong template
  - Trang nhẹ (đo 2026-09-21: 27,7 KB / 0,32 s, so với 367 KB / 1,2 s trước đó)

---

### TC_INC_020 — Form sửa vẫn hiện chuyến đang gắn dù đã ra khỏi phạm vi mời

- **Mã TC:** TC_INC_020
- **Tên Kịch Bản:** Chuyến hiện tại của sự cố được thêm lại vào đầu dropdown (không "mất" lựa chọn)
- **Điều kiện tiên quyết:** Sự cố ID=X gắn với chuyến ID=T đã `COMPLETED` từ hơn 7 ngày (dữ liệu thật: sự cố 9 → chuyến 1, 19/07/2026)
- **Các bước thực hiện:**
  1. `GET /admin/incidents/edit/X`
  2. So số `<option>` trong `<select name="trip">` với số option của `GET /admin/incidents/create`
- **Kết quả mong đợi:**
  - Form sửa có **đúng thêm 1** option so với form tạo; option đó là chuyến T, đứng **đầu** và đang `selected`, hiển thị đủ `#T — tuyến — giờ — [COMPLETED]`
  - Các ô Xe / Tài xế / Trạng thái giữ nguyên giá trị đang lưu (đo 2026-09-21: sự cố 9 — xe 17 vẫn được chọn)
  - Lưu lại mà không đổi gì → `trip_id` **giữ nguyên** T (khác TC_INC_018: ở đây chuyến chỉ ra khỏi cửa sổ, không bị xóa mềm)
  - Với sự cố có chuyến còn trong phạm vi (sự cố 14 → chuyến 12 `DEPARTED`): **không** thêm option nào, chuyến 12 đang `selected`
  - Với sự cố không có chuyến (sự cố 10): số option bằng form tạo, không option nào `selected`

---

<a name="module-8"></a>
## MODULE 8 — DỰ BÁO NHU CẦU (Phase 6; viết lại ở GĐ5 của đợt thiết kế lại dự báo, 2026-10-22, QĐ-16)

Toàn bộ module chỉ đọc: không có case nào ghi dữ liệu. Trang là
`GET /admin/analytics/forecast`. Đơn vị là **khung** (tuyến × giờ khởi hành × ngày) và con số dự báo là
**số khách**, không còn là tỉ lệ lấp đầy. Các luật dưới đây còn được khoá bằng test tự động:
`ForecastServiceTest` (đi qua DB test), `ForecastServiceRulesTest` (luật thuần),
`ForecastServiceReferenceTest` (khớp bản Python trên dữ liệu đóng băng).

### TC_FC_001 — Trang dự báo dựng đúng chuỗi, bằng số khách, từ ngày mai

- **Mã TC:** TC_FC_001
- **Tên Kịch Bản:** Happy path — số trên trang phải khớp với DB và với bản Python đã đo
- **Điều kiện tiên quyết:** Đã chạy profile `backfill`; mỗi chuỗi (tuyến × giờ khởi hành) có ≥ 28 ngày có chuyến `COMPLETED`
- **Các bước thực hiện:**
  1. Mở `/admin/analytics/forecast`
  2. Với từng dòng, đối chiếu cột "Lịch sử" (số ngày, số ngày bị chặn — trước P9-4 trang ghi "bán hết") bằng truy vấn SQL độc lập gom `COMPLETED` theo (tuyến, ngày, giờ)
  3. Nếu DB vẫn đúng như lúc xuất `src/test/resources/forecast/slot_history.csv` (ngày cuối 21/10/2026), đối chiếu số khách dự báo với `reference_forecast.csv` (ngày gốc 2026-10-21)
- **Kết quả mong đợi:**
  - HTTP 200; tiêu đề ghi "45 ngày kể từ" ngày mai và "xem trước 90 ngày" (trước 2026-12-25: 7 và 35; LD-2, LD-3)
  - Mỗi chuỗi đủ điều kiện là **một dòng**, xếp theo mức đỉnh (nhu cầu ÷ ghế xe chuẩn) giảm dần
  - Số ngày quan sát = số ngày có ít nhất một chuyến `COMPLETED` của khung; số ngày bị chặn = số ngày có tổng vé ≥ tổng ghế, hay có dòng đặt vé bị từ chối (D1, từ P9-4 — xem TC_BK_011)
  - Số khách khớp `reference_forecast.csv` tới đơn vị hiển thị (dữ liệu biểu đồ trong trang khớp tới 10⁻⁶)

### TC_FC_002 — Nhóm không đủ 28 ngày bị loại và được đếm

- **Mã TC:** TC_FC_002
- **Tên Kịch Bản:** Edge case — chuyến giờ lẻ do Admin tự tạo không được dựng thành chuỗi
- **Điều kiện tiên quyết:** Tồn tại vài chuyến `COMPLETED` ở khung giờ ngoài 06/12/18 (ví dụ 13:00, 21:00)
- **Các bước thực hiện:** Mở `/admin/analytics/forecast`
- **Kết quả mong đợi:**
  - Các nhóm dưới 28 ngày quan sát **không** xuất hiện thành dòng dự báo; nhóm có đúng 28 ngày thì có
  - Thẻ tóm tắt hiển thị đúng số nhóm bị bỏ qua kèm lý do "thiếu dữ liệu"
  - ⚠️ Không được xóa các chuyến giờ lẻ để bảng gọn hơn — đó là dữ liệu thật của Admin

### TC_FC_003 — Khung gộp chuyến tăng cường; chỉ chuyến `COMPLETED` làm nên lịch sử

- **Mã TC:** TC_FC_003
- **Tên Kịch Bản:** Kiểm chứng luật gom khung (M-3)
- **Điều kiện tiên quyết:** Có ngày một khung có cả chuyến gốc (06:00) và chuyến tăng cường (06:30) đã hoàn thành; có ngày khung chỉ có chuyến `CANCELLED`
- **Các bước thực hiện:** So cột "Lịch sử" của chuỗi với truy vấn SQL gom theo (tuyến, ngày, `HOUR(departure_time)`) chỉ trên `COMPLETED`
- **Kết quả mong đợi:**
  - Chuyến 06:30 cộng vào khung 06:00 (cả vé lẫn ghế) — không thành chuỗi riêng
  - Ngày chỉ có chuyến `CANCELLED` (hoặc chưa kết thúc) **không** được tính là một ngày quan sát — không phải "0 khách"
  - Khung có chuyến gốc đầy 40/40 và chuyến tăng cường 10/22 là **không bán hết** (50/62)

### TC_FC_004 — Cần tăng cường và số chuyến cần là một định nghĩa

- **Mã TC:** TC_FC_004
- **Tên Kịch Bản:** Kiểm chứng ngưỡng 90% trên nhu cầu dự báo (M-4)
- **Các bước thực hiện:** Trên bảng nhu cầu (45 ngày, xem từng tuần), xem các ô tô đỏ và các ô ngay dưới ngưỡng
- **Kết quả mong đợi:**
  - Ô đỏ khi và chỉ khi nhu cầu ÷ ghế xe chuẩn **> 90%** — cùng ngưỡng `Trip.needsReinforcement()`; đúng 90% thì chưa đỏ
  - Ô đỏ ghi "cần N chuyến" với N = max(2, ⌈nhu cầu ÷ ghế xe chuẩn⌉) (QĐ-18); ô không đỏ không ghi
  - Ví dụ: 57,6 khách / xe 40 chỗ → 144%, cần 2 chuyến; 53,8 khách / xe 22 chỗ → cần 3 chuyến; 40 khách / xe 22 chỗ → cần 2 chuyến (công thức cũ trước QĐ-18 ra 3)
  - Cột "Xe chuẩn" là sức chứa loại xe phù hợp của tuyến; tuyến chưa có loại xe thì là sức chứa trung bình đội xe, có dấu `*`

### TC_FC_005 — Tự chấm điểm trên số vé, không so nhu cầu với số vé

- **Mã TC:** TC_FC_005
- **Tên Kịch Bản:** Kiểm chứng khối "Mô hình có thực sự tốt hơn không?" (G5-7)
- **Các bước thực hiện:** Mở trang, đọc khối tự chấm điểm
- **Kết quả mong đợi:**
  - 8 ngày gốc, mỗi tuần một ngày, ngày gốc cuối = 7 ngày trước ngày cuối của lịch sử
  - Mô hình và SN4 sạch được chấm trên **cùng** các ngày-khung, bằng min(dự báo; số ghế đã chạy) so với số vé
  - Trên DB thật ngày 2026-10-22: 787 ngày-khung; sai số số vé 16,1% (SN4 17,5%); khung bán hết được báo trước 43,7% (SN4 12,6%); cờ bắt được 61,7% (SN4 46,3%), báo đúng 67,3% (SN4 66,4%) — khớp `reference_backtest.csv`
  - Mô hình thua thì khối phải nói thẳng (cảnh báo vàng), không che

### TC_FC_006 — Khối "Tết vừa qua"

- **Mã TC:** TC_FC_006
- **Tên Kịch Bản:** Kiểm chứng mô hình học được Tết
- **Điều kiện tiên quyết:** Lịch sử chứa một Tết trọn 35 ngày sau ngày gốc và một Tết trước đó
- **Các bước thực hiện:** Đọc khối "Tết vừa qua"; chọn chuỗi tuyến 1 — 06:00 trên biểu đồ
- **Kết quả mong đợi:**
  - Ngày gốc là Chủ nhật gần nhất cách Tết ít nhất 3 tuần (Tết 17/02/2026 → 25/01/2026), cửa sổ 26/01–01/03
  - Trên DB thật ngày 2026-10-22: 493 ngày-khung; sai số số vé 19,8% (SN4 35,9%); báo trước 48% khung bán hết (SN4 5%)
  - Biểu đồ ngày 13/02: mô hình ~54 khách, cột số vé chạm đường số ghế 22 (bán hết)
  - Lịch sử chưa có Tết nào đủ điều kiện thì khối **ẩn**, không hiện số 0

### TC_FC_007 — Nhớ kết quả tới khi dữ liệu đổi

- **Mã TC:** TC_FC_007
- **Tên Kịch Bản:** Kiểm chứng cache trong bộ nhớ (M-5)
- **Các bước thực hiện:**
  1. Mở trang hai lần liên tiếp
  2. Đổi số vé của một chuyến `COMPLETED` (trên bản sao DB), mở lại
- **Kết quả mong đợi:**
  - Lần 2: dòng thông tin mô hình ghi "dùng lại kết quả đó vì lịch sử không đổi", cùng giờ tính
  - Sau khi đổi một vé: "vừa tính lại", giờ tính mới
  - Không có bảng mới, không có tác vụ chạy định kỳ

### TC_FC_008 — Không đủ dữ liệu lịch sử: trang vẫn sống

- **Mã TC:** TC_FC_008
- **Tên Kịch Bản:** Edge case — bản cài mới chưa chạy backfill
- **Điều kiện tiên quyết:** Không chuỗi nào đạt ngưỡng 28 ngày
- **Các bước thực hiện:** Mở `/admin/analytics/forecast`
- **Kết quả mong đợi:**
  - **HTTP 200**, không ném `TemplateProcessingException` (phần đầu bảng tham chiếu `series[0]` phải được `th:if` chặn)
  - Hiện thông báo "Chưa đủ dữ liệu lịch sử để dự báo" kèm ngưỡng và đúng lệnh chạy profile `backfill`
  - Khối tự chấm điểm, biểu đồ và bảng hệ số lễ **tự ẩn** thay vì hiện 0

### TC_FC_009 — Đề xuất và What-if đọc cùng một dự báo

- **Mã TC:** TC_FC_009
- **Tên Kịch Bản:** Regression — hai màn tiêu thụ dự báo theo đơn vị nhu cầu (GĐ6, QĐ-17; trước đó là cầu nối tạm G5-1)
- **Các bước thực hiện:** Mở `/admin/analytics/recommendation` và `/admin/analytics/what-if` cùng lúc với trang Dự báo
- **Kết quả mong đợi:**
  - HTTP 200 cả hai
  - Số khung đông của màn Đề xuất và của What-if ở hệ số nhu cầu 100% **đúng bằng** số ô đỏ của bảng nhu cầu (mọi tuần)
  - Số thẻ Đề xuất = số "Chuyến thêm cần" của What-if ở 100% = Σ(số chuyến cần − 1) của các ô đỏ (TC_RC_002, TC_WI_001)
  - Doanh thu theo khách tràn, không còn "đầy xe × giá vé" (TC_RC_001); What-if dưới 100% vẫn đếm đúng (TC_WI_002)

### TC_FC_010 — Bảng nhu cầu gom theo cặp tuyến (route pairs CT7, phần M1)

- **Mã TC:** TC_FC_010
- **Tên Kịch Bản:** Happy path — hai chiều của một cặp đặt liền nhau
- **Điều kiện tiên quyết:** Như TC_FC_001; các tuyến có lịch ghép được thành cặp
- **Các bước thực hiện:** Mở `/admin/analytics/forecast`, xem bảng nhu cầu, bấm qua các tuần
- **Kết quả mong đợi:**
  - Mỗi cặp một dòng tiêu đề "Bến xe Miền Đông ↔ …"; dưới đó 3 chuỗi chiều rời Miền Đông (06, 12, 18) rồi 3 chuỗi chiều về
  - Cặp có ô đỏ cao nhất lên trước; tuyến không có đúng một tuyến chiều ngược ở nhóm cuối
  - Mọi con số của các ô không đổi so với trước (chỉ đổi thứ tự); tổng số chuỗi không đổi
  - Tự động: `PairPlanServiceTest.theForecastTable_groupsBothDirectionsOfAPair_outboundFirst`

---

<a name="module-9"></a>
## MODULE 9 — ĐỀ XUẤT THAY THẾ PHƯƠNG TIỆN (Phase 7, bước 1)

Toàn bộ module chỉ đọc. Trang là `GET /admin/analytics/vehicle-replacement`.

### TC_VR_001 — Bảng xếp hạng dựng đúng và điểm khớp công thức

- **Mã TC:** TC_VR_001
- **Tên Kịch Bản:** Happy path — số trên trang phải khớp phép tính độc lập
- **Điều kiện tiên quyết:** Đội xe có ít nhất 2 xe với odometer khác nhau
- **Các bước thực hiện:**
  1. Mở `/admin/analytics/vehicle-replacement`
  2. Với vài dòng đầu, tính lại bằng SQL: hao mòn = `(km - min)/(max - min)`, độ tin cậy = `số sự cố / số sự cố cao nhất`, điểm = `(0,7×hao mòn + 0,3×độ tin cậy)×100`
- **Kết quả mong đợi:**
  - HTTP 200, **mỗi xe trong đội là một dòng** (không lọc bớt xe nào)
  - Xếp theo điểm **giảm dần**; hòa điểm thì xe nhiều km hơn đứng trước
  - Ba cột hao mòn / độ tin cậy / điểm khớp phép tính độc lập
  - Xe có sự cố hiển thị đúng cơ cấu "N hỏng · M tai nạn"

### TC_VR_002 — Không được trùng với "Cảnh báo bảo dưỡng"

- **Mã TC:** TC_VR_002
- **Tên Kịch Bản:** Kiểm chứng đây là câu hỏi khác, không phải tính năng cũ đổi tên
- **Các bước thực hiện:** Mở `/admin/analytics` xem dải "Cảnh báo bảo dưỡng", rồi mở màn đề xuất thay xe và so sánh
- **Kết quả mong đợi:**
  - Cảnh báo bảo dưỡng chỉ liệt kê xe **chạm ngưỡng bảo dưỡng**; màn thay xe xếp hạng **toàn đội**
  - Hai danh sách **không trùng thứ tự**: một xe có thể cấp bách về bảo dưỡng nhưng xếp thấp về ưu tiên thay, và ngược lại
  - Màn thay xe **không** hiển thị cột "km kể từ lần bảo dưỡng cuối"

### TC_VR_003 — Chỉ đếm sự cố liên quan tới xe

- **Mã TC:** TC_VR_003
- **Tên Kịch Bản:** Sự cố kẹt xe / nhân sự không được làm giảm điểm của xe
- **Các bước thực hiện:**
  1. Ghi nhận cho một xe một sự cố loại **`ROAD_ISSUE`** (hoặc `STAFF_ISSUE`)
  2. Mở lại màn đề xuất thay xe
- **Kết quả mong đợi:**
  - Cột "Sự cố xe" của xe đó **không tăng**, điểm và thứ hạng **không đổi**
  - Chỉ `VEHICLE_BREAKDOWN` và `ACCIDENT` mới làm thay đổi con số
  - ⚠️ Đây là quy tắc dễ bị "dọn dẹp" nhầm thành đếm tất cả các loại — nếu case này fail, bộ lọc loại đã bị gỡ

### TC_VR_004 — Đội xe chưa có sự cố nào: trang vẫn sống

- **Mã TC:** TC_VR_004
- **Tên Kịch Bản:** Edge case — mẫu số bằng 0 khi chuẩn hóa độ tin cậy
- **Điều kiện tiên quyết:** Không xe nào có sự cố loại liên quan tới xe
- **Các bước thực hiện:** Mở `/admin/analytics/vehicle-replacement`
- **Kết quả mong đợi:**
  - **HTTP 200**, không ném `ArithmeticException` (chia cho 0 phải được chặn)
  - Mọi ô "Độ tin cậy" hiển thị **0%**
  - Điểm cao nhất đúng bằng **70** — tức chỉ còn phần hao mòn đóng góp
  - Thứ hạng trở thành **thuần theo km giảm dần**
  - Hiện cảnh báo "tín hiệu sự cố quá mỏng" với tỉ lệ đúng bằng *toàn bộ / toàn bộ* xe

---

<a name="module-10"></a>
## MODULE 10 — ĐỀ XUẤT TĂNG CƯỜNG (Phase 7, bước 2–3; chuyển sang đơn vị nhu cầu ở GĐ6 của đợt thiết kế lại dự báo, 2026-10-23, QĐ-17)

Toàn bộ module chỉ đọc. Trang là `GET /admin/analytics/recommendation`. Điều kiện chung: đã chạy `backfill` để Dự báo có dữ liệu. Mỗi thẻ là **một chuyến thêm**. Các luật còn được khoá bằng test tự động: `RecommendationServiceTest` (6, đi qua DB test), `ForecastServiceRulesTest` và `SlotDemandModelReferenceTest` (số khách tràn), `TripServiceAvailabilityContextTest` (giữ chỗ).

### TC_RC_001 — Mỗi chuyến thêm một thẻ; số khách và tiền khớp phép tính độc lập

- **Mã TC:** TC_RC_001
- **Tên Kịch Bản:** Happy path — số trên thẻ phải khớp phép tính độc lập
- **Điều kiện tiên quyết:** Dự báo có ít nhất một ngày-khung vượt ngưỡng tăng cường; đội xe/tài xế còn tài nguyên rảnh cho các khung tương lai
- **Các bước thực hiện:**
  1. Mở `/admin/analytics/recommendation`
  2. Với vài thẻ, tính lại bằng Python (`scipy`): số khách = EO(ghế trước nó) − EO(ghế trước nó + ghế xe của thẻ), EO(c) = E[(nhu cầu − c)⁺] với nhu cầu theo nhị thức âm quanh dự báo của ô đó trên trang Dự báo, cùng size của lần khớp; ghế trước nó = xe chuẩn + các thẻ "chuyến thêm" trước nó của cùng khung
  3. Đối chiếu giá vé bằng SQL: giá của chuyến `COMPLETED` gần nhất cùng (tuyến, giờ khởi hành)
- **Kết quả mong đợi:**
  - **HTTP 200**, không ném `TemplateProcessingException`/`SpelEvaluationException`/`LazyInitializationException`
  - Số thẻ của một khung = "cần N chuyến" trên trang Dự báo − số chuyến đã có trong khung (khung chưa có chuyến nào: − 1; route pairs CT7, xem TC_RC_010); thẻ ghi "Chuyến thêm k/(N − 1)"
  - "Số khách KV" khớp bước 2 (1 chữ số thập phân); doanh thu = số khách × giá vé (làm tròn tới đồng); chi phí một lượt = nhiên liệu/km × km + lương/giờ × giờ × số tài xế; từ CT7 doanh thu, chi phí, lợi nhuận trên thẻ là **của cả vòng** (cộng lượt đi kèm, xem TC_RC_008), phần riêng của chuyến thêm ghi ngay dưới
  - Ví dụ trên DB thật (2026-10-23): tuyến Niệm Nghĩa → Mỹ Đình, 18:00, 25/10: 57,6 khách / xe 40 chỗ, chuyến thêm chở 17,7 khách, lãi 1.324.275đ
  - Trang **không** tạo chuyến/không phân công (DB không đổi trước và sau khi mở nhiều lần)
  - ⚠️ Nếu thẻ của khung 20,1 khách / xe 22 chỗ hiện ~20 khách (đầy xe) thì cầu nối cũ đã quay lại

### TC_RC_002 — Engine không tự định nghĩa "hot"

- **Mã TC:** TC_RC_002
- **Tên Kịch Bản:** Regression — không sinh chỗ mới cho ngưỡng 0.90
- **Điều kiện tiên quyết:** Như TC_RC_001
- **Các bước thực hiện:** Đối chiếu với trang Dự báo cùng thời điểm: số khung đông và tổng (số chuyến cần − 1) của các ô đỏ
- **Kết quả mong đợi:**
  - "… khung dự báo đông …, còn thiếu Y chuyến thêm" khớp chính xác: X = số ô đỏ; Y = Σ(N − số chuyến đã có), khung chưa có chuyến nào tính là 1 (từ CT7; trước đó Σ(N − 1))
  - ⚠️ Nếu ai đó nhét lại việc so sánh với 0.90 vào `RecommendationService`, con số sẽ lệch khỏi Dự báo — case này bắt được

### TC_RC_003 — Giữ chỗ: các thẻ "Đủ điều kiện" chạy được cùng lúc

- **Mã TC:** TC_RC_003
- **Tên Kịch Bản:** Thay case "cảnh báo trùng khung" cũ (đã bỏ ở GĐ6, M-14)
- **Điều kiện tiên quyết:** Có nhiều thẻ cùng ngày và giờ khởi hành, hoặc một khung cần từ 3 chuyến
- **Các bước thực hiện:** Mở trang; liệt kê xe và tài xế của các thẻ "Đủ điều kiện" cùng thời lượng tuyến
- **Kết quả mong đợi:**
  - **Không** xe nào xuất hiện ở hai thẻ có khoảng [giờ đi − 1h, giờ đến + 1h] giao nhau
  - **Không** tài xế nào ở hai thẻ có khoảng [giờ đi − 30 phút, giờ đến + 30 phút] giao nhau, và không ai quá 8 giờ lái trong một ngày
  - Không còn cảnh báo "danh sách gợi ý, không phải lịch phân công khả thi đồng thời"
  - Trên DB thật (2026-10-23): 41 thẻ dùng 5 xe và 9 tài xế, 0 trùng xe, 0 trùng tài xế, nhiều nhất 6 giờ lái/người/ngày. Trước GĐ6: 41 thẻ dùng chung 2 xe và 1 tài xế
  - Tự động: `RecommendationServiceTest.slotNeedingThreeTrips_…`, `…oneBus_…`, `…reservedTrips_countTowardTheEightHourDrivingLimit`

### TC_RC_004 — Thiếu tài nguyên: thẻ vẫn hiện, tính với xe chuẩn

- **Mã TC:** TC_RC_004
- **Tên Kịch Bản:** Edge case — không có xe/tài xế hợp lệ rảnh cho chuyến thêm
- **Điều kiện tiên quyết:** Một khung cần nhiều chuyến thêm hơn số xe (hoặc tài xế) còn rảnh trong cửa sổ đó — ví dụ chỉ còn một xe phù hợp
- **Các bước thực hiện:** Mở trang
- **Kết quả mong đợi:**
  - Thẻ mang trạng thái **Thiếu tài nguyên**, ghi rõ thiếu xe hay thiếu tài xế
  - Thiếu xe: không có biển số; số khách, doanh thu, lợi nhuận **vẫn hiện**, tính với xe chuẩn (ghi chú nói rõ "số khách tính với xe chuẩn N chỗ")
  - Trang vẫn **HTTP 200**, không crash
  - Tự động: `RecommendationServiceTest.oneBus_theSecondExtraTripOfTheSameHour_hasNoResource`

### TC_RC_005 — Predicate in-memory ≡ điều kiện SQL, và chuyến giữ chỗ (test tự động)

- **Mã TC:** TC_RC_005
- **Tên Kịch Bản:** Tương đương — tối ưu preload không đổi hành vi; giữ chỗ đi qua đúng luật cũ
- **Điều kiện tiên quyết:** Chạy `mvnw test` (integration test `TripServiceAvailabilityContextTest`, DB `busmanagement_test`)
- **Các bước thực hiện:** `./mvnw test`
- **Kết quả mong đợi:**
  - `isBusBusy` / `isDriverBusyInWindow` / `getDrivingHoursForDate` cho **đúng cùng kết quả** ở nhánh SQL (`ctx = null`) và nhánh preload (`ctx != null`) qua mọi ca biên: chạm/vượt biên khoảng thời gian, loại trừ chuyến, CANCELLED/COMPLETED, thiếu giờ đến (null), và ba vai trò tài xế chính/phụ/phụ xe
  - Một chuyến giữ chỗ (`PENDING_APPROVAL`, chưa lưu) làm xe bận, tài xế bận và cộng giờ lái ở nhánh preload; nhánh SQL **không** thấy nó (không ghi DB)
  - Có "neo" khẳng định ca dương thật-sự-dương để test không pass rỗng nghĩa
  - ⚠️ Nếu ai sửa một nhánh mà quên nhánh kia, hoặc thu hẹp phạm vi preload sai, case này vỡ
  - **Bảo toàn hành vi (kiểm bằng tay):** bật/tắt tối ưu preload cho ra trang recommendation **byte-identical** (đã xác minh khi ship Phase 7: ~18,7s → ~0,97s, nội dung không đổi)

### TC_RC_006 — Chuyến lỗ dự kiến vẫn có thẻ; xếp theo lãi

- **Mã TC:** TC_RC_006
- **Tên Kịch Bản:** Trung thực — ngưỡng 90% vẫn là định nghĩa duy nhất, lãi/lỗ là thông tin (G6-4)
- **Điều kiện tiên quyết:** Có khung vừa quá 90% xe chuẩn (khách tràn ít)
- **Các bước thực hiện:** Mở trang, xem cột lợi nhuận và khối tóm tắt "Lãi / lỗ dự kiến"
- **Kết quả mong đợi:**
  - Thẻ lỗ vẫn hiện, lợi nhuận đỏ kèm nhãn **"lỗ dự kiến"**; trạng thái vẫn có thể là "Đủ điều kiện" (chạy được ≠ có lãi)
  - Thẻ xếp theo lợi nhuận **giảm dần**; khối tóm tắt đếm đúng số thẻ lãi và lỗ
  - Trên DB thật (2026-10-23): 4 chuyến có lãi · 37 chuyến lỗ dự kiến; nếu chỉ chạy 4 chuyến có lãi thì lãi 1.750.444đ
  - Tự động: `RecommendationServiceTest.slotNeedingThreeTrips_…` (chuyến thêm 2/2 lỗ, xếp sau)

### TC_RC_007 — Xe khan hiếm về chuyến có lãi trước

- **Mã TC:** TC_RC_007
- **Tên Kịch Bản:** Thứ tự xét — chuyến lãi cao giữ xe trước, không phải chuyến sớm nhất (G6-4)
- **Điều kiện tiên quyết:** Hai khung chồng giờ trên cùng tuyến, chỉ một xe phù hợp: khung sớm vừa quá 90% (chuyến thêm lỗ), khung muộn đông hẳn (chuyến thêm có lãi)
- **Các bước thực hiện:** Mở trang
- **Kết quả mong đợi:**
  - Chuyến thêm có lãi của khung muộn "Đủ điều kiện"; chuyến thêm lỗ của khung sớm "Thiếu tài nguyên"
  - Tự động: `RecommendationServiceTest.scarceBus_goesToTheMostProfitableExtraTrip_notTheEarliest`

### TC_RC_008 — Mỗi thẻ là một vòng: "về ngay" ở khung chiều ngược sớm nhất (route pairs CT7, PA-B)

- **Mã TC:** TC_RC_008
- **Tên Kịch Bản:** Happy path — lãi cả vòng của chuyến thêm rời bến nhà
- **Điều kiện tiên quyết:** Một khung chiều đi (rời Bến xe Miền Đông) được dự báo đông; ở Miền Đông có xe rảnh và tài xế rảnh; tuyến có đúng một tuyến chiều ngược
- **Các bước thực hiện:**
  1. Mở `/admin/analytics/recommendation`, tìm thẻ của khung đó
  2. Đọc cột "Lượt đi kèm" và ba cột tiền cả vòng
- **Kết quả mong đợi:**
  - Cột "Lượt đi kèm" ghi **"Về ngay"**, tuyến chiều ngược, giờ là khung thường lệ (06/12/18) **sớm nhất** sau giờ tới + 1 giờ mà **cùng xe và cùng tài xế** chạy được cả vòng (≤ 8 giờ/ngày; CT7c) — ví dụ tuyến Đà Lạt 06:00 tới 12:00, tài xế duy nhất đã lái 6 giờ thì lượt về là **06:00 sáng hôm sau**, không phải 18:00
  - Có biển số và tên tài xế của lượt về; số khách KV của lượt về thường gần 0
  - Chi phí cả vòng = 2 × chi phí một lượt (ví dụ Vũng Tàu: 2 × 700.000đ); doanh thu cả vòng = doanh thu chuyến thêm + doanh thu lượt về
  - Trên DB thật ngày 2026-11-22: 10 thẻ "Về ngay"; chi phí khớp phép tính tay ở cả 22 thẻ đủ điều kiện
  - Tự động: `RecommendationLoopTest.anExtraTripLeavingHome_…`, `…theReturnLegWaitsForTheNextMorning_…`

### TC_RC_009 — Bến xa không có xe: "đưa xe tới trước"; xe kẹt ở bến xa: "không cần" (CT7)

- **Mã TC:** TC_RC_009
- **Tên Kịch Bản:** Edge case — thẻ ở bến xa
- **Điều kiện tiên quyết:** (a) Một khung chiều về (về Miền Đông) dự báo đông, ở bến xa không có xe rảnh; (b) một xe bến nhà Miền Đông đang đứng ở bến xa, không còn chuyến nào
- **Các bước thực hiện:** Mở trang, xem thẻ của hai khung
- **Kết quả mong đợi:**
  - (a) Thẻ **"Đủ điều kiện"** (trước CT7: "Thiếu tài nguyên"), lượt đi kèm **"Đưa xe tới trước"** — khung chiều đi **muộn nhất** mà xe tới kịp giờ đi của chuyến thêm cộng 1 giờ; cùng một xe chạy lượt đưa tới và chuyến thêm; chi phí 2 lượt
  - (b) Lượt đi kèm **"Không cần"**, chi phí cả vòng = một lượt
  - Không đưa được xe nào tới (ví dụ khung 06:00 ngày mai lúc đã quá 23:00 hôm nay): thẻ "Thiếu tài nguyên", ghi chú nói rõ
  - Tự động: `RecommendationLoopTest.anExtraTripFromTheFarEnd_…`, `…aBusStrandedAtTheFarEnd_…`

### TC_RC_010 — Chỉ đề xuất phần khung còn thiếu (CT7, cách 2a)

- **Mã TC:** TC_RC_010
- **Tên Kịch Bản:** Edge case — khung đã có chuyến
- **Điều kiện tiên quyết:** Trên **bản sao** DB: một khung đông cần 2 chuyến đã có chuyến chính và một chuyến tăng cường (06:30); một khung khác đã có chuyến chính chạy xe lớn hơn xe chuẩn; một khung có chuyến chính đã hủy
- **Các bước thực hiện:** Mở trang Đề xuất
- **Kết quả mong đợi:**
  - Khung đã đủ 2 chuyến **không có thẻ**; tiêu đề ghi "(đã có 1 chuyến thêm trong hệ thống)"
  - Khung có xe lớn vẫn có thẻ, ghi "Khung đã có 1 chuyến · 40 ghế"; số khách KV tính sau 40 ghế đó (gần 0)
  - Khung có chuyến chính đã hủy ghi "Chưa có lịch — giả định 1 xe chuẩn" (chuyến hủy không chở ai)
  - Tự động: `RecommendationLoopTest.tripsAlreadyInTheSlot_areSubtracted_andTheirRealSeatsCount`

### TC_RC_011 — Trang "Kế hoạch cặp tuyến" (CT7, CM-9)

- **Mã TC:** TC_RC_011
- **Tên Kịch Bản:** Happy path — nhìn là thấy chiều nào được tăng cường, xe đi rồi về thế nào
- **Điều kiện tiên quyết:** Đã bấm "Tạo lịch" cho các ngày sắp tới ở `/admin/timetable`; màn Đề xuất có thẻ đủ điều kiện
- **Các bước thực hiện:**
  1. Từ trang chủ bấm ô **"Kế Hoạch Cặp Tuyến"** (hay `/admin/analytics/pair-plan`)
  2. Ở bảng tổng quan, bấm một ngày có ★
- **Kết quả mong đợi:**
  - **HTTP 200**; tổng quan có một dòng mỗi cặp (Miền Đông ↔ Đà Lạt / Cần Thơ / Vũng Tàu), mỗi ngày ghi số ★, số "thiếu" và lãi cả vòng — khớp các thẻ của màn Đề xuất cùng lúc
  - Bảng của từng cặp: hai dòng khung (chiều đi, chiều về) ở 06:00 / 12:00 / 18:00 với dự báo, ghế đã có, "cần N", ★; mỗi xe một hàng — ví dụ cặp Vũng Tàu 23/11/2026: 29A-001.10 "→ đi 06:00, ← về 12:00, → đi 18:00", tối ngủ ở Bến xe Vũng Tàu
  - Hàng ★ có chuyến thêm và lượt về / lượt đưa xe tới, ghi chú lý do và lãi cả vòng; chuyến thêm chưa xếp được nằm dưới bảng kèm lý do
  - Ngày chưa tạo lịch: dòng cảnh báo "chưa có chuyến nào — bấm Tạo lịch"
  - Trang **không** ghi DB
  - Tự động: `PairPlanServiceTest` (4)


### TC_RC_012 — Cả vòng một xe, một tài xế (route pairs CT7c, CM-24 PA-A)

- **Mã TC:** TC_RC_012
- **Tên Kịch Bản:** Happy path — lịch thường lệ phủ cả tuần mà vẫn có thẻ đủ điều kiện
- **Điều kiện tiên quyết:** **Bản sao** DB thật; đã "Tạo lịch" cho cả 7 ngày tới (mọi chuyến có cả phụ xe)
- **Các bước thực hiện:** Mở `/admin/analytics/recommendation`, xem các thẻ "Đủ điều kiện"
- **Kết quả mong đợi:**
  - Mỗi thẻ "Về ngay" / "Đưa xe tới trước" ghi **cùng một biển số và cùng một tài xế** cho chuyến thêm và lượt đi kèm
  - Một tài xế đang ở bến nhà, chuyến kế tiếp cũng đi từ bến nhà, vẫn được chọn cho chuyến thêm rời bến nhà nếu lượt về đưa họ về kịp, và mỗi ngày ≤ 8 giờ lái
  - Phép kiểm độc lập (`check_cards.py`): 0 trùng giờ (xe ±1 giờ, người ±30 phút), 0 đứt chuỗi vị trí, 0 ngày quá 8 giờ, 0 vượt mốc bảo trì
- **Đã chạy:** 2026-11-23, cùng bản sao sau "Tạo lịch" 27/11–03/12: code trước CT7c 2/25 thẻ đủ điều kiện (16 "có xe nhưng không có tài xế"); chỉ CT7c 19/25; CT7c + CT7d 15/25 (máy nay cộng km đã xếp và quãng về — chỉ CT7c thì phép kiểm thấy 12 lượt vượt mốc bảo trì). DB thật (chỉ đọc): 25/25, 48 lượt, 0 vi phạm. 2026-11-25 DB thật (chỉ đọc), sau khi chủ dự án "Tạo lịch" 27/11–03/12: 15/25 (7 về ngay, 8 đưa xe tới; cả 15 vòng cùng một xe, cùng một tài xế), `check_cards.py` 30 lượt 0 vi phạm
- **Tự động hoá:** `RecommendationLoopTest.theOnlyDriver_whoseNextTripLeavesHome_runsTheWholeLoop_becauseTheReturnBringsThemBackInTime`

### TC_RC_013 — Không xếp được cả vòng: thiếu tài nguyên, không còn "tính như về rỗng" (CT7c)

- **Mã TC:** TC_RC_013
- **Tên Kịch Bản:** Edge case — chuyến thêm chạy được một mình nhưng không có lượt về cho cùng xe, cùng tài xế
- **Điều kiện tiên quyết:** Tuyến 6 giờ có cặp; chỉ một tài xế, bằng lái hết hạn từ ngày kia (lượt về 18:00 cùng ngày thì quá 8 giờ, sáng ngày kia thì hết bằng)
- **Các bước thực hiện:** Mở trang Đề xuất
- **Kết quả mong đợi:**
  - Thẻ **"Thiếu tài nguyên"**, ghi chú *"Không xếp được cả vòng (chuyến thêm rồi về ngay trong 2 ngày): có xe … nhưng không có tài xế nào rảnh, đang đứng đúng bến và còn đủ giờ lái …"*; tiền theo kế hoạch
  - "Tính như về rỗng" chỉ còn ở tuyến không có đúng một tuyến chiều ngược
- **Tự động hoá:** `RecommendationLoopTest.whenNoBusAndDriverCanRunTheWholeLoop_theCardHasNoResource_insteadOfAnEmptyReturn`


---

### TC_RC_014 — Job đêm: thẻ đáng chạy thành vòng chờ duyệt, hai lượt nối với nhau (CT8b, QĐ-24, CM-15, CM-26)

- **Mã TC:** TC_RC_014
- **Tên Kịch Bản:** Happy path — dự báo tự đề xuất bằng chuyến chờ duyệt thật
- **Điều kiện tiên quyết:** Dự báo có chuỗi, lịch sử cũ không quá 7 ngày. Có thẻ "Đủ điều kiện", lãi cả vòng > 0, chuyến thêm còn ≥ 72 giờ (D+3…D+45; trước 2026-12-25 là D+7)
- **Các bước thực hiện:**
  1. Bấm "Chạy ngay" ở `/admin/analytics/recommendation`
  2. Mở `/admin/trips/pending`
- **Kết quả mong đợi:**
  - Khung "Job đêm" kể từng vòng vừa tạo: tuyến, giờ, xe, lãi cả vòng, lượt đi kèm
  - Mỗi vòng có hai chuyến `PENDING_APPROVAL`, `is_extra_trip = true`:
    - chuyến thêm **đúng giờ khung** (06/12/18, không +30 phút);
    - lượt đi kèm ("về ngay" hay "đưa xe tới");
    - cùng xe và cùng tài xế mà thẻ ghi, số ghế theo xe;
    - `forecast_loop_id`: chuyến thêm = id của chính nó, lượt đi kèm = id chuyến thêm;
    - `original_trip_id` = chuyến chính của khung của từng lượt
  - Thẻ chưa tới 72 giờ, thẻ lỗ, thẻ thiếu tài nguyên: không tạo
  - Trang Đề xuất mở bao nhiêu lần cũng không tạo gì (chỉ job ghi)
- **Đã chạy:** 2026-11-25:
  - bản sao `busmanagement_ct8`: lần khởi động đầu tạo 4 vòng (#51610, #51612, #51614, #51616);
  - DB thật, khi chủ dự án khởi động lại app: 3 vòng (#51610, #51612, #51614); `check_loops.py` 0 vi phạm
- **Tự động hoá:** `ForecastLoopServiceTest.profitableFeasibleCards_atLeast72HoursAhead_becomePendingLoops_ofTwoLinkedLegs`

---

### TC_RC_015 — Job đêm chạy lại không tạo trùng (CT8b)

- **Mã TC:** TC_RC_015
- **Tên Kịch Bản:** Regression — chạy hai lần một đêm (lần chạy bù khi khởi động + 01:00, hay bấm nút nhiều lần)
- **Điều kiện tiên quyết:** Sau TC_RC_014, dự báo không đổi
- **Các bước thực hiện:**
  1. Bấm "Chạy ngay" lần nữa
- **Kết quả mong đợi:**
  - "tạo 0, giữ N": kế hoạch lần hai đã trừ các vòng đang chờ duyệt, vì chúng chiếm chỗ trong khung và giữ xe, tài xế
  - Không có chuyến nào mới
- **Đã chạy:** 2026-11-25 trên bản sao: lần hai tạo 0, giữ 3. Vòng còn lại (#51614) bị rút vì lãi 20.810đ của nó đã xuống ≤ 0 (TC_RC_016)
- **Tự động hoá:** `ForecastLoopServiceTest.runningAgain_keepsEveryLoop_andCreatesNoDuplicate`

---

### TC_RC_016 — Dự báo giảm: vòng còn chờ duyệt bị rút (xoá mềm), vòng đã duyệt được giữ (CT8b, CM-28 (a))

- **Mã TC:** TC_RC_016
- **Tên Kịch Bản:** Error/Edge — khung hết cần tăng cường
- **Điều kiện tiên quyết:** Hai vòng của cùng loại khung, một chờ duyệt và một đã được xác nhận. Dự báo của khung giảm xuống dưới số ghế
- **Các bước thực hiện:**
  1. Chạy job
- **Kết quả mong đợi:**
  - Vòng chờ duyệt: cả hai lượt bị **xoá mềm** (`is_deleted = 1`, vẫn `PENDING_APPROVAL`, biến khỏi app), không thành `CANCELLED`. Khung "Job đêm" ghi "Rút (dự báo không còn cần) vòng #…"
  - Vòng đã duyệt (đang mở bán) giữ nguyên
  - Dự báo tăng lại thì khung được đề xuất lại (khác TC_RC_018)
- **Đã chạy:** 2026-11-25 trên bản sao:
  - #51614 bị rút ở lần chạy thứ hai;
  - sau khi #51616 bị từ chối, "Chạy ngay" tạo lại khung đó thành #51618 (lãi 1.053.981đ), vì lượt 18:00 28/11 không còn chia khách tràn cho #51616
- **Tự động hoá:** `ForecastLoopServiceTest.whenTheForecastDrops_pendingLoopsAreWithdrawn_butAnApprovedLoopIsKept`

---

### TC_RC_017 — Còn dưới 72 giờ mà chưa duyệt: vòng bị rút (CT8b, CM-28 (b))

- **Mã TC:** TC_RC_017
- **Tên Kịch Bản:** Error/Edge — không kịp bán vé
- **Điều kiện tiên quyết:** Một vòng chờ duyệt mà chuyến thêm khởi hành sau chưa tới 72 giờ
- **Các bước thực hiện:**
  1. Chạy job
- **Kết quả mong đợi:**
  - Cả vòng bị xoá mềm, xe và tài xế được trả lại. Khung "Job đêm" ghi "Rút (còn dưới 72 giờ mà chưa duyệt) vòng #…"
  - Phần rút này chạy cả khi dữ liệu dự báo cũ (TC_RC_019)
- **Tự động hoá:** `ForecastLoopServiceTest.aPendingLoopWithLessThan72HoursLeft_isWithdrawnByTheDeadline`

---

### TC_RC_018 — Khung mà Admin đã từ chối vòng thì không được đề xuất lại (CT8b, cách hiểu khi cài)

- **Mã TC:** TC_RC_018
- **Tên Kịch Bản:** Error/Edge — người đã quyết "không" cho khung đó
- **Điều kiện tiên quyết:** Admin đã từ chối một vòng (TC_APR_019); dự báo của khung vẫn cần tăng cường
- **Các bước thực hiện:**
  1. Chạy job
- **Kết quả mong đợi:**
  - Khung đó không có vòng mới. Khung "Job đêm" ghi *"Không đề xuất lại 1 khung mà Admin đã từ chối vòng dự báo."*
  - Các vòng khác vẫn được giữ hay tạo bình thường
  - Khác job 10 giây (TC_AI_009) và khác vòng bị job tự rút (TC_RC_016)
- **Đã chạy:** 2026-11-25 trên bản sao: sau khi từ chối #51616, "Chạy ngay" bỏ qua khung đó
- **Tự động hoá:** `ForecastLoopServiceTest.aSlotWhoseLoopTheAdminRejected_isNotProposedAgain`

---

### TC_RC_019 — Thẻ lỗ và dữ liệu cũ: không tự tạo (CT8b, QĐ-24 mục 2, CM-10)

- **Mã TC:** TC_RC_019
- **Tên Kịch Bản:** Error/Edge — job chỉ tạo khi đáng chạy và khi dự báo đủ tin
- **Điều kiện tiên quyết:** (a) thẻ "Đủ điều kiện" nhưng lãi cả vòng ≤ 0; (b) lịch sử dự báo cũ hơn 7 ngày, hay chưa có chuỗi dự báo nào
- **Các bước thực hiện:**
  1. Chạy job
- **Kết quả mong đợi:**
  - (a) thẻ lỗ vẫn hiện trên màn Đề xuất nhưng không thành vòng
  - (b) không tạo vòng nào, không rút theo dự báo. Khung "Job đêm" ghi *"Không tự tạo vòng: lịch sử dự báo cũ N ngày (quá 7 ngày)"*; rút theo hạn duyệt vẫn chạy
- **Tự động hoá:** `ForecastLoopServiceTest.lossMakingCards_stayOnThePage_butAreNeverCreated`, `…staleHistory_createsNothing_andSaysWhy`

---

### TC_RC_020 — Khung "Job đêm" và nút "Chạy ngay" (CT8a, CM-10 cách T2)

- **Mã TC:** TC_RC_020
- **Tên Kịch Bản:** Happy path — Admin xem job đã làm gì và chạy nó tức thì
- **Điều kiện tiên quyết:** App vừa khởi động với `dispatch.nightly.enabled=true`. Lần chạy bù chạy ngay khi app sẵn sàng
- **Các bước thực hiện:**
  1. Mở `/admin/analytics/recommendation`
  2. Bấm "Chạy ngay" (`POST /admin/analytics/recommendation/nightly-run`)
  3. Khởi động app với `-Ddispatch.nightly.enabled=false`, mở lại trang
- **Kết quả mong đợi:**
  - Bước 1: khung "Job đêm" ghi lần chạy gần nhất:
    - giờ và nguồn: "chạy bù khi khởi động", "hẹn giờ" hay "Admin bấm Chạy ngay";
    - số chuyến đã đóng và số vé của chúng (từ P9-4: vé đã đặt, không còn "vé mô phỏng"), chuyến chờ duyệt đã hủy, bảo trì đã ghi nhận;
    - lịch thường lệ đã thêm;
    - vòng tạo / giữ / rút kèm lý do, và lỗi nếu có;
    - nút sang Hàng chờ duyệt
  - Bước 2: thông báo *"Đã chạy job đêm (… ms): tạo N vòng chờ duyệt, rút M vòng."*. Đang có một lần chạy khác thì: *"Job đêm đang chạy ở một lần khác — thử lại sau ít phút."*
  - Bước 3: *"Chưa chạy lần nào kể từ khi app khởi động."*, kèm cảnh báo *"Hẹn giờ đang TẮT (dispatch.nightly.enabled=false) — chỉ chạy khi bấm nút."*. DB không đổi khi chỉ khởi động app
  - Bước nào lỗi cũng không làm hỏng trang: lỗi hiện thành dòng đỏ, các bước khác vẫn chạy
- **Đã chạy:** 2026-11-25:
  - bản sao: lần khởi động đầu mất 23 giây; "Chạy ngay" sau khi xác nhận / từ chối như TC_RC_016, TC_RC_018;
  - DB thật với cờ tắt (`verify` chỉ đọc): 21 trang 200, DB giống hệt trước và sau


---

### TC_RC_021 — Vòng giữ xe: chuyến thêm đi và chuyến thêm về sau đó thành một thẻ, một xe, một tài xế (CT9, CM-29…CM-32)

- **Mã TC:** TC_RC_021
- **Tên Kịch Bản:** Happy path — hai thẻ ngược chiều riêng thì lỗ (lượt đi kèm gần như rỗng), ghép thì có lãi
- **Điều kiện tiên quyết:** Một cặp có khung đi nóng (ví dụ 18:00) và khung về nóng hôm sau (12:00); một xe, một tài xế ở bến nhà
- **Các bước thực hiện:**
  1. Mở `/admin/analytics/recommendation`
- **Kết quả mong đợi:**
  - Một thẻ "Giữ xe ở bến xa": chuyến thêm đi 18:00, *"Chờ ở <bến xa> thêm 6 giờ (từ 06:00 …), tiền chờ 165,750đ"*, rồi chạy chuyến thêm về 12:00 hôm sau; cùng biển số và tài xế ở hai lượt; ô khách KV của chuyến về là khách tràn của khung đó như một chuyến thêm
  - Chi phí cả vòng = 2 lượt + tiền chờ; ô lãi ghi thêm *"hai vòng riêng: …đ"* (lãi theo kế hoạch của hai vòng riêng)
  - Tóm tắt: "Chuyến thêm còn thiếu" vẫn đếm chuyến thêm; *"… N vòng giữ xe gánh hai chuyến thêm mỗi vòng"*; số trên tiêu đề "Thẻ Đề Xuất" là số thẻ
  - Đôi nào không tăng lãi, chờ quá 7 ngày, hay một tài xế phải lái > 8 giờ trong ngày thì không ghép
- **Đã chạy:** 2026-11-25, DB thật (chỉ đọc): 15 thẻ, 3 vòng giữ; ví dụ Miền Đông → Đà Lạt 06:00 28/11 + Đà Lạt → Miền Đông 18:00 29/11, chờ thêm 12 giờ (331,500đ), lãi 1,931,689đ so với 47,447đ của hai vòng riêng
- **Tự động hoá:** `RecommendationHoldTest.anOutboundAndALaterInboundExtra_becomeOneHeldLoop_onOneBusAndOneDriver`; phép tính tay ở `LoopEconomicsTest` (`waitCost_…`, `earliestReturn_…`, `aProfitableHold_…`, `noHold_…`, `theLargestGainIsPairedFirst_…`)

---

### TC_RC_022 — Không xếp được vòng giữ thì quay về hai thẻ riêng (CT9, CM-32)

- **Mã TC:** TC_RC_022
- **Tên Kịch Bản:** Error/Edge — không có xe (hay tài xế) chạy được cả vòng giữ
- **Điều kiện tiên quyết:** Như TC_RC_021 nhưng không có xe nào
- **Các bước thực hiện:**
  1. Mở trang Đề xuất
- **Kết quả mong đợi:**
  - Không thẻ nào là vòng giữ; mỗi chuyến thêm một thẻ "Thiếu tài nguyên", như trước CT9
  - Không mất chuyến thêm nào: "Chuyến thêm còn thiếu" = số thẻ
- **Tự động hoá:** `RecommendationHoldTest.whenNoBusCanRunTheHeldLoop_theTwoExtrasFallBackToTwoSeparateCards`

---

### TC_RC_023 — Job đêm lưu vòng giữ, giữ nó khi chạy lại, và thay vòng thường cũ (CT9, CM-29)

- **Mã TC:** TC_RC_023
- **Tên Kịch Bản:** Happy path / Regression — vòng giữ là vòng dự báo hai lượt
- **Điều kiện tiên quyết:** Có thẻ giữ xe còn ≥ 72 giờ; có thể đang có vòng thường (CT8b) chờ duyệt ở đúng các khung đó
- **Các bước thực hiện:**
  1. Bấm "Chạy ngay" (hay khởi động app)
  2. Bấm "Chạy ngay" lần nữa
- **Kết quả mong đợi:**
  - Bước 1: khung "Job đêm" ghi *"Tạo vòng #… · xe … · lãi cả vòng …đ (giữ xe ở <bến xa> thêm N giờ, về bằng chuyến thêm …)"*; hai lượt `PENDING_APPROVAL`, cả hai là chuyến thêm, `forecast_loop_hold` = true, chuyến gốc của mỗi lượt là chuyến chính của khung nó. Vòng thường cũ mà kế hoạch nay muốn thay bằng vòng giữ thì bị rút (xoá mềm)
  - Bước 2: "tạo 0, giữ N, rút 0" — giữ theo cả hai khung của vòng
- **Đã chạy:** 2026-11-25 trên bản sao `busmanagement_ct9`: rút #51610 và #51614; tạo #51616 (xe 11A-111.11 chờ ở Đà Lạt thêm 6 giờ, lãi 6.174.074đ) và #51618 (Cần Thơ); chạy lại: tạo 0, giữ 3, rút 0
- **Tự động hoá:** `ForecastLoopServiceTest.aHeldCard_becomesOneLoopOfTwoMarkedExtras_keptOnARerun_andConfirmedAsAWhole`, `…pendingSingleLoops_areReplacedByHeldLoops_whenThePlanNowPairsThem`

---

### TC_RC_024 — Admin từ chối một vòng giữ: không khung nào trong hai khung được đề xuất lại (CT9)

- **Mã TC:** TC_RC_024
- **Tên Kịch Bản:** Error/Edge — người đã quyết "không" cho cả hai chuyến thêm
- **Điều kiện tiên quyết:** Đã từ chối một vòng giữ (TC_APR_021 bước 3); dự báo của hai khung vẫn cần tăng cường; đủ xe cho hai thẻ riêng
- **Các bước thực hiện:**
  1. Chạy job
- **Kết quả mong đợi:**
  - Không vòng nào mới ở hai khung đó; kế hoạch của job không ghép hai khung đó, nên chúng hiện như hai thẻ riêng và cả hai bị bỏ qua (*"Không đề xuất lại 2 khung …"*)
  - Các vòng khác vẫn được giữ
- **Đã chạy:** 2026-11-25 trên bản sao: sau khi từ chối #51618, "Chạy ngay" ghi "tạo 0, giữ 1, rút 0": không vòng nào được tạo lại ở hai khung đó
- **Tự động hoá:** `ForecastLoopServiceTest.aRejectedHeldLoop_keepsBothOfItsSlotsFromBeingProposedAgain`

---

### TC_RC_025 — Trang Kế hoạch cặp tuyến: chuyến thêm về của vòng giữ và xe đang được giữ (CT9)

- **Mã TC:** TC_RC_025
- **Tên Kịch Bản:** Happy path — nhìn là thấy xe nào đang chờ ở bến xa, chờ tới bao giờ, vì sao
- **Điều kiện tiên quyết:** Màn Đề xuất có thẻ giữ xe; hay đã có một vòng giữ được lưu
- **Các bước thực hiện:**
  1. Mở `/admin/analytics/pair-plan?date=` các ngày của vòng giữ, kể cả ngày ở giữa mà xe không chạy lượt nào
- **Kết quả mong đợi:**
  - Chuyến thêm về ★ được tính vào khung và ngày của nó; không có km "lượt đi kèm" cho vòng giữ
  - Mục *"Xe được giữ ở bến xa (vòng giữ xe)"*: *"🅿 <biển số> (tài xế …) chờ ở <bến xa> từ … tới … để chạy chuyến thêm … về bến nhà — chờ thêm N giờ … (tiền chờ …); lãi cả vòng giữ …, hai vòng riêng …"*; vòng đã lưu ghi *"(vòng dự báo #…, chờ duyệt)"*, không có phép so tiền
- **Đã chạy:** 2026-11-25 trên bản sao: ngày 28/11 có ba dòng của màn Đề xuất và *"🅿 29A-001.08 (vòng dự báo #51618, chờ duyệt) chờ ở Bến xe Cần Thơ từ 21:30 28/11 tới 06:00 29/11 …"*
- **Tự động hoá:** `PairPlanServiceTest.aHeldLoop_showsBothExtras_andTheBusBeingHeld`, `…aSavedHeldLoop_isListed_onTheDayTheBusDoesNotMove`

---

### TC_RC_026 — Tham số tiền chờ: form, mặc định, chặn 0 (CT9, CM-8)

- **Mã TC:** TC_RC_026
- **Tên Kịch Bản:** Happy path + Error/Edge
- **Điều kiện tiên quyết:** Dòng tham số chi phí lưu từ trước CT9 (chưa có hai cột tiền chờ)
- **Các bước thực hiện:**
  1. Mở `/admin/cost-parameters`
  2. Lưu lương chờ 400000, phí nằm bến 200000
  3. Lưu lương chờ 0
- **Kết quả mong đợi:**
  - Bước 1: hai ô mới "Lương Chờ (đồng / tài xế / ngày)" = 333000, "Phí Xe Nằm Bến (đồng / xe / ngày)" = 330000 — đọc ra mặc định, chưa ghi gì xuống DB
  - Bước 2: *"Đã lưu tham số chi phí!"*; màn Đề xuất *"Đang áp dụng: … lương chờ 400,000đ/tài xế/ngày, phí xe nằm bến 200,000đ/ngày"*
  - Bước 3: *"Lỗi: Lương chờ mỗi tài xế mỗi ngày phải lớn hơn 0!"*, không lưu
- **Đã chạy:** 2026-11-25 trên bản sao `busmanagement_ct9`: đúng cả ba bước
- **Tự động hoá:** `CostParameterServiceTest.aRowSavedBeforeCt9_readsTheWaitingDefaults_withoutWriting`, `…save_rejectsAWaitingRateThatIsNotPositive`

---

<a name="module-11"></a>
## MODULE 11 — MÔ PHỎNG KỊCH BẢN / WHAT-IF (Phase 8; chuyển sang đơn vị nhu cầu ở GĐ6, 2026-10-23, QĐ-17)

Toàn bộ module chỉ đọc: ghi đè chi phí chỉ sống trong phiên mô phỏng. Trang là `GET /admin/analytics/what-if`, nhận `deltaBuses`, `deltaDrivers`, `demandFactorPercent`, `fuelCostPerKm`, `driverWagePerHour`. Các luật còn được khoá bằng `WhatIfSimulationServiceTest` (5, đi qua DB test) và `WhatIfCoverageTest` (12, JUnit thuần).

### TC_WI_001 — Ở 100% nhu cầu, What-if khớp màn Đề xuất

- **Mã TC:** TC_WI_001
- **Tên Kịch Bản:** Happy path — hai màn cùng nói về một kế hoạch
- **Các bước thực hiện:** Mở `/admin/analytics/what-if` (không tham số) và `/admin/analytics/recommendation`
- **Kết quả mong đợi:**
  - HTTP 200 cả hai; hai cột Hiện trạng và Kịch bản giống nhau
  - "Khung dự báo đông" = số khung đông của màn Đề xuất; "Chuyến thêm cần" = số thẻ
  - Khi mọi thẻ đều chạy xe chuẩn và đội xe phủ hết: chi phí, doanh thu, lợi nhuận và dòng "Nếu chỉ chạy chuyến có lãi" bằng tổng của các thẻ, tới từng đồng
  - Trên DB thật (2026-10-23): 41 khung, 41 chuyến thêm, phủ 41/41, lỗ 19.113.706đ; chỉ chạy chuyến có lãi: 4 chuyến, lãi 1.750.444đ
  - Phần "Throughput được suy từ dữ liệu" ghi 15,0h ÷ (3,0h + 1,0h) = 3,75 chuyến/xe/ngày

### TC_WI_002 — Hệ số nhu cầu nhân vào số khách, không kẹp trước

- **Mã TC:** TC_WI_002
- **Tên Kịch Bản:** Regression — lỗi cũ "50% tới 90% đều ra 0 khung đông"
- **Các bước thực hiện:** Mở `/admin/analytics/what-if?demandFactorPercent=70`, rồi `=130`, `=150`
- **Kết quả mong đợi:**
  - 70%: vẫn còn chuyến thêm khi khung cần quá 1,1 xe chuẩn (trên DB thật: 2 chuyến, lỗ 1.436.922đ) — trước GĐ6 trang báo 0
  - 130% và 150%: số chuyến thêm **lớn hơn** số khung đông, vì có khung cần từ 3 chuyến (trên DB thật: 87 khung / 88 chuyến; 100 khung / 103 chuyến, lãi 28.637.628đ)
  - Tự động: `WhatIfSimulationServiceTest.demandFactor_scalesPassengers_notAClampedRate`

### TC_WI_003 — Độ phủ đối chiếu theo từng ngày (lỗi #7)

- **Mã TC:** TC_WI_003
- **Tên Kịch Bản:** Regression — năng lực ngày vắng không "cho vay" sang ngày cao điểm
- **Các bước thực hiện:** Giảm mạnh tài xế hoặc xe (ví dụ `deltaDrivers=-32`)
- **Kết quả mong đợi:**
  - Độ phủ < 100% và nút thắt đúng bên bị giảm; số "phủ được" = ⌊Σ theo ngày của min(chuyến thêm cần trong ngày, năng lực còn lại của ngày đó)⌋ (từ LD-14 đã trừ lịch — TC_WI_008)
  - Tự động: `WhatIfCoverageTest` (12 test)

### TC_WI_004 — Thiếu năng lực: kế hoạch phủ được lấy chuyến có lãi trước

- **Mã TC:** TC_WI_004
- **Tên Kịch Bản:** Tiền của kế hoạch phủ được nói về đúng các chuyến sẽ chạy
- **Các bước thực hiện:** Giảm xe để năng lực một ngày nhỏ hơn số chuyến thêm cần trong ngày đông nhất
- **Kết quả mong đợi:**
  - Trong mỗi ngày, các chuyến có lãi kỳ vọng cao được phủ trước (cùng thứ tự màn Đề xuất giữ xe)
  - Dòng "Nếu chỉ chạy chuyến có lãi" không bao giờ lớn hơn số chuyến phủ được
  - Ví dụ trên DB thật: 3 xe, 3 tài xế, 300% nhu cầu → phủ 56/249 chuyến thêm (22,5%), nút thắt tài xế, cả 56 chuyến được phủ đều có lãi
  - Tự động: `WhatIfSimulationServiceTest.whenCapacityIsShort_theCoveredPlanTakesTheMostProfitableTripsFirst`

### TC_WI_005 — Ghi đè chi phí không lưu, giá trị vô nghĩa bị bỏ qua

- **Mã TC:** TC_WI_005
- **Tên Kịch Bản:** Edge case — đầu vào của phiên mô phỏng
- **Các bước thực hiện:**
  1. Mở trang với `fuelCostPerKm=9000&driverWagePerHour=60000`, rồi mở `/admin/cost-parameters`
  2. Mở trang với `fuelCostPerKm=0`, `demandFactorPercent=10`, `demandFactorPercent=500`
- **Kết quả mong đợi:**
  - Bước 1: cột Kịch bản đổi chi phí; màn tham số chi phí và DB **không** đổi
  - Bước 2: giá 0 hoặc âm bị coi là "không ghi đè" (dùng giá cấu hình); hệ số bị kẹp về 50% và 300%; HTTP 200

### TC_WI_006 — Tiền cả vòng theo kế hoạch; năng lực không đổi (route pairs CT7, CM-7 = W1)

- **Mã TC:** TC_WI_006
- **Tên Kịch Bản:** Regression — một định nghĩa lãi với màn Đề xuất
- **Điều kiện tiên quyết:** Như TC_WI_001
- **Các bước thực hiện:** Mở `/admin/analytics/what-if` ở 100%, so với màn Đề xuất cùng lúc
- **Kết quả mong đợi:**
  - Số chuyến thêm cần = số thẻ màn Đề xuất (cả hai trừ chuyến đã có trong khung)
  - Chi phí kế hoạch phủ được = tổng chi phí **hai lượt** của mỗi chuyến thêm (DB thật ngày 2026-11-22: 88,1 triệu, đúng gấp đôi 44,05 triệu trước CT7)
  - Khi xe thật đi đúng kế hoạch (xe dự phòng ở bến nhà, về ngay được), doanh thu và chi phí bằng đúng tổng các thẻ; khi có xe rảnh ở bến xa hay luật 8 giờ đẩy lượt về sang hôm sau thì hai màn khác nhau — trang ghi rõ giới hạn
  - Độ phủ vẫn tính mỗi chuyến thêm là một lượt xe (trang ghi "Giới hạn")
  - Tự động: `RecommendationLoopTest.whatIf_countsTheSameLoopMoney_asTheCards_…`, `WhatIfSimulationServiceTest`

---

---

### TC_WI_007 — What-if ghép vòng giữ xe đúng như màn Đề xuất (CT9)

- **Mã TC:** TC_WI_007
- **Tên Kịch Bản:** Regression — hai màn cùng một kế hoạch
- **Điều kiện tiên quyết:** Như TC_RC_021, đội xe phủ hết
- **Các bước thực hiện:**
  1. Mở `/admin/analytics/what-if` (không tham số) và `/admin/analytics/recommendation`
- **Kết quả mong đợi:**
  - "Chuyến thêm cần" của What-if = "Chuyến thêm còn thiếu" của màn Đề xuất (đếm chuyến thêm, không đếm thẻ)
  - Doanh thu, chi phí của What-if = tổng của các thẻ, kể cả tiền chờ của vòng giữ
  - "Nếu chỉ chạy chuyến có lãi" đếm theo chuyến thêm: một vòng giữ có lãi góp hai chuyến
- **Tự động hoá:** `RecommendationHoldTest.whatIf_pairsTheSameHolds_andCountsTheSameMoney_asTheCards`

---

### TC_WI_008 — Năng lực cho chuyến thêm đã trừ lịch của từng ngày (LD-14, lỗi #50)

- **Mã TC:** TC_WI_008
- **Tên Kịch Bản:** Regression — lỗi cũ "bớt 20 xe vẫn Đủ năng lực"
- **Điều kiện tiên quyết:** Lịch thường lệ 45 ngày đã có
- **Các bước thực hiện:** Mở `/admin/analytics/what-if`, rồi `?deltaBuses=-14`, rồi `?deltaBuses=-20`
- **Kết quả mong đợi:**
  - Dòng "đã có trong lịch" bằng số chuyến chưa hủy mỗi ngày, trung bình cả 45 ngày, và **giống nhau** ở hai cột
  - Bản sao DB thật ngày 25/12 (24 xe `READY`): hiện trạng phủ 160/160; bớt 14 xe phủ 145; bớt 20 xe phủ 0, nút thắt là xe
  - Khi có ngày đội xe không chạy nổi lịch đã có, trang báo thẳng, kể cả khi không cần chuyến thêm nào
- **Tự động hoá:** `WhatIfSimulationServiceTest`, `WhatIfCoverageTest.aDayWithNoSpareCapacity_coversNothing_andLendsNothing`

## MODULE 12 — ĐẶT VÉ: BÁN VÉ TẠI QUẦY VÀ KHÁCH ẢO (Phase 9 P9-1…P9-6, 2026-12-02/03)

> Quyết định: `docs/development/booking_decisions.md` (ĐV-1…ĐV-15). Màn `/admin/bookings/counter`. Mọi case ghi
> vào DB: chạy trên **bản sao** (skill `verify`). Số liệu mẫu lấy từ lần kiểm 2026-12-02 trên bản sao của DB thật.

### TC_BK_001 — Bán vé tại quầy: máy xếp chuyến chính trước, rồi chuyến tăng cường theo giờ đi

- **Mã TC:** TC_BK_001
- **Tên Kịch Bản:** Happy path — khách chọn khung, máy chọn chuyến (ĐV-1)
- **Điều kiện tiên quyết:** Khung có chuyến chính 18:00 còn 1 chỗ, chuyến tăng cường 18:00 (vòng dự báo) và 18:30 (job 10 giây) đang bán
- **Các bước thực hiện:**
  1. Mở `/admin/bookings/counter`, chọn tuyến và ngày, bấm Xem
  2. Ở khung 18:00, bán lần lượt 1, 2, 3 vé
- **Kết quả mong đợi:**
  - Bảng của khung liệt kê chuyến theo đúng thứ tự máy thử (chính → tăng cường theo giờ đi → id); chuyến hủy không hiện; chuyến chờ duyệt ghi "Chờ duyệt — chưa bán được"
  - `flash[success]` "Đã bán n vé khung …: xếp vào chuyến #… (giờ, loại) — chuyến này giờ x/y vé"
  - 1 vé vào chuyến chính; 2 vé vào chuyến tăng cường 18:00; 3 vé vào chuyến 18:30; mỗi lượt một dòng `bookings` (BOOKED, COUNTER)
- **Tự động hoá:** `BookingServiceTest.counter_fillsTheMainTripFirst_thenTheExtrasByDepartureTime`, `counterSlots_listEachSlotsTripsInPlacementOrder_withWhyItCannotBeSold`

### TC_BK_002 — Nhóm không vừa một chuyến nào: ghi bị từ chối, không tách nhóm

- **Mã TC:** TC_BK_002
- **Tên Kịch Bản:** Edge — ghế lẻ ở hai chuyến cộng lại đủ nhưng không chuyến nào một mình đủ
- **Điều kiện tiên quyết:** Chuyến chính còn 1 chỗ, chuyến tăng cường còn 2 chỗ
- **Các bước thực hiện:** Bán 3 vé vào khung
- **Kết quả mong đợi:** `flash[warning]` "Hết chỗ: … Đã ghi 3 vé bị từ chối"; một dòng `bookings` REFUSED, `trip_id` NULL, quantity 3; số vé hai chuyến không đổi
- **Tự động hoá:** `BookingServiceTest.counter_neverSplitsAGroup_andRefusesItWhenNoSingleTripHasRoomForAllOfIt`

### TC_BK_003 — Ba trường hợp báo lỗi và KHÔNG ghi gì

- **Mã TC:** TC_BK_003
- **Tên Kịch Bản:** Error — không phải nhu cầu bị từ chối (ĐV-13, ĐV-10, ĐV-14)
- **Các bước thực hiện / Kết quả mong đợi:**
  - Khung chỉ có chuyến chờ duyệt (hay khung đã chạy, khi POST tay) → `flash[error]` "Khung … không có chuyến nào đang bán (chưa mở bán, chuyến còn chờ duyệt, hoặc khung đã chạy). Chưa ghi gì."; trang quầy không hiện form bán, ghi "Chưa mở bán: chuyến của khung đang chờ duyệt."
  - Mọi chuyến đang bán của khung đã tới giờ → `flash[error]` "… đã tới giờ khởi hành …"
  - Gõ 51 vé cho khung có xe lớn nhất 50 chỗ (POST tay, vì ô số vé giới hạn `max`) → `flash[error]` "Nhóm 51 vé lớn hơn số ghế của chuyến lớn nhất trong khung (50 ghế) … Chưa ghi gì." *(đo 2026-12-02 trên bản sao)*
  - Trong cả ba: không thêm dòng `bookings`, số vé không đổi
- **Tự động hoá:** `BookingServiceTest.counter_recordsNothing_whenTheSlotIsNotOnSale_hasLeft_orTheGroupCannotFitAnyBus`

### TC_BK_004 — Hai quầy cùng bán những chỗ cuối cùng (khoá, đề cương IV.2)

- **Mã TC:** TC_BK_004
- **Tên Kịch Bản:** Concurrency — không bán quá số ghế
- **Điều kiện tiên quyết:** Khung còn đúng 2 chỗ, chuyến tăng cường chưa được duyệt
- **Các bước thực hiện:** Mở hai tab quầy, cùng bấm Bán 2 vé gần như đồng thời
- **Kết quả mong đợi:** Một tab `flash[success]` (chuyến thành 50/50), tab kia `flash[warning]` (bị từ chối); `tickets_sold` = 50, không bao giờ 52 *(đo 2026-12-02: quầy B bán, quầy A bị từ chối)*
- **Tự động hoá:** `BookingServiceLockTest.theSecondCounter_waitsForTheFirst_thenSeesTheTripFull_andIsRefused` (lượt thứ hai phải CHỜ khoá, rồi thấy đầy)

### TC_BK_005 — Bán vé kích hoạt job 10 giây

- **Mã TC:** TC_BK_005
- **Tên Kịch Bản:** Happy path — demo chính của Phase 9
- **Điều kiện tiên quyết:** Khung còn ≥ 72 giờ tới giờ chạy, chưa có chuyến tăng cường chờ duyệt
- **Các bước thực hiện:** Bán vé tới khi khung > 90% ghế (chuyến mới mở bán < 48 giờ thì cần ≥ 95%); chờ ≤ 10 giây; mở `/admin/trips/pending`
- **Kết quả mong đợi:** Có chuyến tăng cường chờ duyệt lúc giờ chính + 30 phút, gốc là chuyến chính; trang quầy hiện nó trong khung, "Chờ duyệt — chưa bán được" *(đo 2026-12-02: #51673 18/50 → 48/50 sau đoàn 30 người; #51734 18:30 xuất hiện sau ~7 giây)*
- **Tự động hoá:** cổng của job: `TripServiceScannerHotGateTest`, `TripServiceScannerSlotTest`

### TC_BK_006 — Chuyến đang bán đã có vé: không Hủy, không Xoá (ĐV-3, F-4)

- **Mã TC:** TC_BK_006
- **Tên Kịch Bản:** Error + không-mời
- **Các bước thực hiện / Kết quả mong đợi:**
  - Danh sách chuyến và bảng điều hành: chuyến có vé **không có** nút Hủy (và không có nút Xoá); chuyến 0 vé vẫn có
  - Form Sửa: select trạng thái không có CANCELLED
  - POST `/admin/trip-management/trips/cancel/{id}` → `flash[error]` "Không thể hủy: Chuyến #… đang bán và đã có N vé: không hủy được, vì dự án không có hoàn vé …"
  - POST `/admin/trip-management/trips/delete/{id}` → `flash[error]` "Chuyến #… đang bán và đã có N vé: không xóa được, và cũng không hủy được …"
  - POST tay form Sửa với `status=CANCELLED` → câu từ chối kèm "Chưa có thay đổi nào được lưu."; giá và mọi ô khác không đổi
  - Chuyến vẫn ACTIVE, chưa xoá
- **Tự động hoá:** `TripServicePolicyExposureTest.cancelRefusal_*`, `TripServiceTicketGuardTest.cancelling_*`, `deleting_*` (vé bán SAU khi chuyến được nạp vẫn chặn được)

### TC_BK_007 — Form Sửa đếm số vé mới nhất (F-1)

- **Mã TC:** TC_BK_007
- **Tên Kịch Bản:** Regression — không ghi đè vé vừa bán
- **Các bước thực hiện / Kết quả mong đợi:**
  - Chuyến 50/50: sửa "Tổng số ghế" thành 49 → `flash[error]` "Lỗi: Tổng số ghế (49) không được nhỏ hơn số vé đã bán (50)!"
  - Sửa giá 180.000 → 185.000 → `flash[success]` "Cập nhật chuyến xe thành công"; DB: giá 185.000, vé vẫn 50
  - Đổi trạng thái (Xuất phát ở bảng điều hành) không ghi lại số vé cũ
- **Tự động hoá:** `TripServiceTicketGuardTest.editingTheSeats_isCheckedAgainstTheLatestCount_notTheLoadedOne`, `changingTheStatus_doesNotWriteBackTheLoadedTicketCount`

### TC_BK_008 — Khách ảo đặt vé trong job đêm: đúng số tới hạn, chạy lại không trùng (P9-3)

- **Mã TC:** TC_BK_008
- **Tên Kịch Bản:** Happy path — bước đầu tiên của job đêm, trước bước đóng khung (ĐV-11)
- **Điều kiện tiên quyết:** `dispatch.nightly.simulate-operations=true`; các khung của tuyến lịch thường lệ có chuyến đang bán. Chạy trên **bản sao**
- **Các bước thực hiện:**
  1. Khởi động app (lần chạy bù) hoặc bấm "Chạy ngay" ở `/admin/analytics/recommendation`
  2. Bấm "Chạy ngay" lần nữa
- **Kết quả mong đợi:**
  - Log: bước "Khách ảo" chạy trước "Vận hành mô phỏng"; màn Đề xuất ghi "khách ảo đặt X vé (Y bị từ chối) ở Z khung"
  - Mỗi khung có đúng số khách ảo tới hạn theo đường 15/25/60 (ngày xe chạy: đủ D); mỗi khách một dòng `bookings` SIMULATED, 1 vé
  - Mỗi khung đang mở: tổng vé của các chuyến = tổng vé của các dòng BOOKED (quầy + khách ảo)
  - Lần bấm thứ hai: "khách ảo đặt 0 vé ở 0 khung", không thêm dòng nào
- **Đã chạy:** 2026-12-02, bản sao của DB thật — lần chạy đầu (chuyển giao, ĐV-15): 1.135 khách có chỗ, 18 bị từ chối, 116 khung, ~9 giây; 130/132 khung đang mở khớp vé/dòng (2 khung lệch đúng 39 vé = số vé quầy đã bị đặt về 0 ngoài app); lần thứ hai: 0. Khung còn ≥ 72 giờ đầy tối đa 20%, không khung nào > 90%
- **Tự động hoá:** `SimulatedCustomersTest.aSlotOnSale_*`, `theNextNight_*`, `aFullSlot_*`, `counterTickets_*`; `SimulatedCustomersShareTest`

### TC_BK_009 — Khung chỉ có chuyến chờ duyệt thì khách chờ; chạy bù sau giờ xe chạy vẫn đặt (P9-3)

- **Mã TC:** TC_BK_009
- **Tên Kịch Bản:** Edge — ĐV-13, ĐV-10
- **Các bước thực hiện / Kết quả mong đợi:**
  - Khung có khách tới hạn nhưng chuyến chính đang chờ duyệt → không dòng nào, "khung chờ chuyến mở bán" +1; sau khi duyệt, lần chạy kế tiếp đặt một lần mọi khách đã tới hạn
  - Chuyến 18:00 hôm qua đã khởi hành mà chưa được đóng → lần chạy hôm nay đặt đủ D khách vào nó, rồi bước đóng khung mới chốt
  - Tuyến ngoài lịch thường lệ, giờ ngoài khung (ví dụ 09:15): không có khách ảo
- **Tự động hoá:** `SimulatedCustomersTest.aSlotWithOnlyAPendingTrip_*`, `catchUp_afterDeparture_*`, `otherRoutes_andOffSlotHours_*`

### TC_BK_010 — Bước đóng khung giữ đúng số vé đã đặt; bước khách ảo lỗi thì chưa đóng (P9-4)

- **Mã TC:** TC_BK_010
- **Tên Kịch Bản:** Happy path + regression — thay luật rót vé của TC_TRIP_051 (ĐV-7)
- **Điều kiện tiên quyết:** `dispatch.nightly.simulate-operations=true`. Khung đã chạy xong có chuyến chính và chuyến tăng cường đang bán, mỗi chuyến đã có vé (khách ảo, quầy). Chạy trên **bản sao**
- **Các bước thực hiện:**
  1. Khởi động app (lần chạy bù) hoặc bấm "Chạy ngay" ở `/admin/analytics/recommendation`
- **Kết quả mong đợi:**
  - Mỗi chuyến của khung đi `ACTIVE → DEPARTED → COMPLETED` (xe `READY`, odometer cộng quãng đường) với **đúng số vé nó đang có**: không thêm vé nào, kể cả khi khách mô phỏng của khung nhiều hơn. Người đã bị từ chối không thành vé của chuyến tăng cường duyệt muộn
  - Màn Đề xuất ghi "đóng N chuyến (X vé)" — X là tổng vé đã đặt, không còn chữ "vé mô phỏng"
  - Mọi khung đóng từ P9-3 trở đi: vé của chuyến = tổng các dòng BOOKED trỏ vào nó
  - Bước khách ảo ném lỗi → bước đóng khung **không chạy** lần đó, dòng đỏ "Vận hành mô phỏng: bỏ qua — bước khách ảo lỗi…"; lịch thường lệ và vòng dự báo vẫn chạy. Lần chạy sau đặt nốt khách rồi mới đóng
- **Đã chạy:** 2026-12-02, bản sao của DB thật, job đêm bật: chạy bù đóng 4 chuyến 18:00 (99 vé), cả 4 giữ đúng số vé = dòng BOOKED (37, 9, 11, 42); "Chạy ngay" lần nữa: +0 khách, đóng 0, `CHECKSUM TABLE` không đổi; 0 chuyến bán quá ghế
- **Tự động hoá:** `SimulatedOperationsTest.aFinishedSlot_isClosedWithExactlyTheTicketsBooked_throughTheStateMachine`; `NightlyDispatchServiceTest` (2 ca)

### TC_BK_011 — Dự báo học số người bị từ chối: khung bị chặn ở vé + số bị từ chối (P9-4, D1)

- **Mã TC:** TC_BK_011
- **Tên Kịch Bản:** Happy path + regression — ĐV-4
- **Điều kiện tiên quyết:** Có khung đã chạy xong (`COMPLETED`) có dòng đặt vé REFUSED. Chạy trên **bản sao**
- **Các bước thực hiện:**
  1. Mở `/admin/analytics/forecast`, `/admin/analytics/recommendation`, `/admin/analytics/what-if`, `/admin/analytics/pair-plan`
  2. Xoá các dòng REFUSED trên bản sao (giữ bản lưu), mở lại bốn trang; rồi trả các dòng lại
- **Kết quả mong đợi:**
  - Khung có người bị từ chối được hiểu là "nhu cầu ít nhất = vé + số bị từ chối": 22 vé / 22 ghế, 18 người bị từ chối → bị chặn ở 40, không phải 22. Nhóm bị từ chối khi hai chuyến cùng còn vài ghế → mức chặn có thể dưới số ghế (74 vé / 80 ghế, đoàn 5 → 79)
  - Nhãn trên màn Dự báo: "bị chặn" thay cho "bán hết"; phần tự chấm so min(dự báo; mức chặn) với vé + số bị từ chối
  - Không có dòng REFUSED nào: mọi con số của bốn trang **giống hệt** code trước P9-4 (chỉ khác chữ trên màn Dự báo và thời gian tính)
- **Đã chạy:** 2026-12-02, bản sao của DB thật (một khung có người bị từ chối: tuyến 2, 12:00 hôm nay, #51579 22/22, 18 khách ảo), so code trước và sau P9-4 trên cùng bản sao, job đêm tắt: bỏ dòng REFUSED → Dự báo, Đề xuất, What-if, Kế hoạch cặp tuyến giống hệt từng số; giữ dòng REFUSED → chỉ chuỗi tuyến 2 — 12:00 tăng (có ngày lên 92% xe chuẩn, cần 2 chuyến), màn Đề xuất có thêm thẻ của khung đó, các con số lãi của khung khác xê dịch vài đồng (độ phân tán nhị thức âm là chung cho mọi chuỗi)
- **Tự động hoá:** `ForecastServiceRulesTest.refusedPeople_censorTheirSlotAtTicketsPlusRefused`; `ForecastServiceTest.refusedBookings_censorTheirSlot_andLiftTheForecast`

### TC_BK_012 — Màn "Khung đã chạy": ghế, vé, người bị từ chối, ghế trống của từng khung (P9-5, ĐV-5)

- **Mã TC:** TC_BK_012
- **Tên Kịch Bản:** Happy path — số trên trang phải khớp với DB
- **Điều kiện tiên quyết:** Có khung đã chạy xong (chuyến `COMPLETED`) trong 30 ngày, trong đó có khung có dòng đặt vé (từ 02/12/2026) và khung lịch sử không có dòng nào
- **Các bước thực hiện:**
  1. Mở `/admin/analytics/slot-outcomes` (hoặc nút "Khung đã chạy" trên màn Dự báo); bấm "30 ngày"
  2. Đối chiếu từng dòng bằng một câu SQL độc lập gom chuyến `COMPLETED` theo (tuyến, ngày, giờ) trong cửa sổ, cộng dòng đặt vé REFUSED của đúng khung
- **Kết quả mong đợi:**
  - HTTP 200; cửa sổ 7 ngày tính cả hôm nay (ví dụ 27/11–03/12); `?days=5` → 7 ngày
  - Mỗi khung một dòng, khung mới nhất trước; chuyến tăng cường 18:30 nằm trong khung 18:00 (cột Chuyến = 2)
  - Khung có dòng đặt vé: cột bị từ chối là số (có thể 0); khung không có dòng đặt vé: "—", và không vào tỉ lệ "Phục vụ được"
  - Khung có tổng ghế < ghế xe chuẩn của tuyến mang nhãn "dưới xe chuẩn"; ô "Chạy dưới một xe chuẩn" đếm chúng và số người bị từ chối ở đó
  - Trang chỉ đọc: `CHECKSUM TABLE` không đổi
- **Đã chạy:** 2026-12-03, bản sao của DB thật, job đêm tắt: 7 ngày — 106 khung, 108 chuyến, 2.892 / 3.798 (76,1%), 906 ghế trống, phục vụ 89,1% trên 6 khung có dữ liệu đặt vé, 9 khung dưới xe chuẩn với cả 18 người bị từ chối (tuyến 2, 12:00 ngày 02/12, xe 22 chỗ / xe chuẩn 40); 30 ngày — 433 khung. 106 và 433 dòng khớp từng ô với SQL độc lập
- **Tự động hoá:** `SlotOutcomeServiceRulesTest` (3), `SlotOutcomeServiceTest` (1)

### TC_BK_013 — Luồng demo: đoàn khách đánh thức job 10 giây, hai tab, duyệt, khách sang chuyến tăng cường (P9-6)

- **Mã TC:** TC_BK_013
- **Tên Kịch Bản:** Happy path đầu-cuối — đúng `docs/development/booking_demo_script.md`
- **Điều kiện tiên quyết:** Bản sao DB thật (hay DB thật đã sao lưu), app mở với job đêm bật. Một khung cách hôm nay ≥ 4 ngày có đúng một chuyến đang bán
- **Các bước thực hiện:**
  1. Sao lưu DB (`mysqldump --result-file=…`), ghi `CHECKSUM TABLE trips, bookings`
  2. Ở màn quầy, bán đoàn 30 và nhóm còn thiếu để khung ≥ 95%, chừa 2 chỗ
  3. Chờ ~10 giây, mở `/admin/trips/pending`
  4. Mở màn quầy của khung ở hai tab; tab A bán 2 vé, rồi tab B bán 2 vé
  5. Bấm "✅ Xác nhận" chuyến tăng cường; ở màn quầy bán một nhóm 6
  6. Tắt app, khôi phục bản sao lưu, so checksum
- **Kết quả mong đợi:**
  - Bước 2: hai thông báo xanh, cùng chuyến chính; bước 3: một chuyến tăng cường chờ duyệt lúc giờ khung + 30 phút, đã có xe và tài xế
  - Bước 4: tab A xanh (đầy); tab B vàng "Hết chỗ … Đã ghi 2 vé bị từ chối"; không chuyến nào quá ghế
  - Bước 5: chuyến tăng cường thành "Đang bán"; nhóm 6 được xếp vào nó vì chuyến chính đã đầy
  - Bước 6: checksum giống hệt bước 1
- **Đã chạy:** 2026-12-03, bản sao DB thật: #51713 (tuyến 13, 18:00 ngày 08/12) 5/50 → đoàn 30 + 13 = 48/50 → #51753 lúc 18:30 sau 12 giây → tab A 50/50, tab B bị từ chối → Xác nhận → nhóm 6 vào #51753 (6/22) → khôi phục giống hệt
- **Tự động hoá:** từng phần ở `BookingServiceTest`, `BookingServiceLockTest`, `TripServiceTicketGuardTest`; luồng đầy đủ chạy tay theo kịch bản demo

### TC_BK_014 — Tổng duyệt nhiều đêm: bốn đêm liên tiếp, tắt máy ba đêm, chạy bù (P9-6)

- **Mã TC:** TC_BK_014
- **Tên Kịch Bản:** Regression — job đêm qua nhiều ngày trên dữ liệu thật
- **Điều kiện tiên quyết:** Bản sao DB thật nạp vào `busmanagement_test` (skill `verify`); không app nào chạy trên bản sao
- **Các bước thực hiện:**
  1. `./mvnw -o test -Dtest=NightRehearsalTest -Drehearsal=true`
- **Kết quả mong đợi:**
  - Mỗi đêm in một dòng `REHEARSAL` (khách, đóng khung, lịch) và **0 vi phạm**: khách ảo đã ghi = số tới hạn (khung có chuyến bán được từ trước lần chạy), vé = dòng BOOKED, từ chối chỉ khi khung đầy, không chuyến nào quá ghế hay đã tới nơi mà chưa đóng
  - Đêm chạy bù đặt dồn khách của mọi ngày lỡ và đóng đủ chuyến của các ngày đó
- **Đã chạy:** 2026-12-03, bản sao DB thật: 04–07/12, chạy bù 11/12, 12/12 — 0 vi phạm; chạy bù +1.868 khách, đóng 72 chuyến. Làm hỏng bước đóng khung (+1 vé) → 15 vi phạm đêm đầu
- **Tự động hoá:** `NightRehearsalTest` (chỉ chạy khi có `-Drehearsal=true`; bộ test thường bỏ qua)

### TC_BK_015 — Chuyến đã có vé giữ nguyên tuyến và giờ; giá vẫn sửa được (lỗi #38)

- **Mã TC:** TC_BK_015
- **Tên Kịch Bản:** Error + không-mời — vé ghi tuyến và khung giờ lúc khách mua
- **Điều kiện tiên quyết:** Một chuyến đang bán, ngoài vòng dự báo, 0 vé
- **Các bước thực hiện:**
  1. Bán 2 vé ở quầy vào khung của chuyến
  2. Mở form Sửa của chuyến
  3. POST tay form Sửa với giờ đi khác, rồi với tuyến khác
  4. POST form Sửa chỉ đổi giá
  5. Với một chuyến 0 vé khác: dời giờ đi 30 phút
- **Kết quả mong đợi:**
  - Bước 2: khung vàng *"Chuyến #… đã có 2 vé: không đổi tuyến, giờ đi, giờ đến — mỗi vé ghi tuyến và khung giờ lúc khách mua …"*; ô tuyến bị khoá, ô giờ chỉ đọc; xe và kíp vẫn chọn được
  - Bước 3: *"Lỗi: Chuyến #… đã có 2 vé: … Chưa có thay đổi nào được lưu."*; DB không đổi
  - Bước 4: "Cập nhật chuyến xe thành công!"
  - Bước 5: lưu được như trước (chuyến tự do)
- **Đã chạy:** 2026-12-18 trên bản sao DB thật: #51823 (tuyến 10, 19/12 12:00) 2 vé; dời 12:00 → 13:00 và đổi tuyến 10 → 2 bị từ chối, giá 100.000 → 110.000 lưu được; #51825 dời 12:00 → 12:30 lưu được
- **Tự động hoá:** `TripServiceTicketGuardTest.movingTheDeparture_isRefused_whenATicketWasSoldAfterTheTripWasLoaded` (vé bán SAU khi form nạp chuyến), `changingTheRoute_ofATripWithTickets_isRefused_andNothingIsSaved`

### TC_BK_017 — Khách ảo đặt vé Tết sớm từ 30 ngày trước (LD-6)

- **Mã TC:** TC_BK_017
- **Tên Kịch Bản:** Happy path — đường đặt vé riêng cho khung trong cửa sổ Tết
- **Điều kiện tiên quyết:** **Bản sao** DB, lịch 45 ngày; đồng hồ ở khoảng 30 ngày trước Tết
- **Các bước thực hiện:** Bấm "Chạy ngay", đếm dòng `bookings` SIMULATED theo ngày khởi hành
- **Kết quả mong đợi:**
  - Khung Tết còn 7–30 ngày đã có vé: 60% khách của khung rải đều từ N-30 tới N-7, 40% còn lại theo đường 15/25/60. Ví dụ khung 100 khách: tới N-12 đã có 48 người đặt
  - Khung ngày thường (và lễ khác) còn hơn 6 ngày: chưa có khách ảo nào
  - Tới ngày xe chạy, tổng số khách của khung Tết bằng đúng số khi không có luật này
- **Tự động hoá:** `SimulatedCustomersShareTest`

### TC_BK_016 — Bước đóng khung: chuyến tối đã Xuất phát không chặn khung trưa; xe chưa về chỉ giữ lại khung của nó (lỗi #29)

- **Mã TC:** TC_BK_016
- **Tên Kịch Bản:** Regression + edge — job đêm ghi bù quá khứ (ruling V3)
- **Điều kiện tiên quyết:** `dispatch.nightly.simulate-operations=true`; hai khung 12:00 hôm nay đã chạy xong, chưa
  được đóng: chuyến A (xe 5) và chuyến B (xe 11). Chạy trên **bản sao**
- **Các bước thực hiện:**
  1. Bảng điều hành: Xuất phát chuyến 18:00 hôm nay của xe 5; bấm "Chạy ngay" ở `/admin/analytics/recommendation`
  2. Dựng lại: thêm chuyến C (12:00 hôm nay, xe 12, chưa đóng); Xuất phát một chuyến **quá hạn** của xe 12 trên tuyến
     ngoài lịch thường lệ, **không** Hoàn thành; bấm "Chạy ngay"
  3. Hoàn thành chuyến quá hạn đó; bấm "Chạy ngay" lần nữa
- **Kết quả mong đợi:**
  - Bước 1: A và B `COMPLETED` với đúng số vé; xe 5 **giữ** `TRAVELING` (chuyến 18:00 còn chạy), odometer cộng km của A;
    không có dòng đỏ "Vận hành mô phỏng: …"
  - Bước 2: B đóng; khung của C **không** đóng (cả khung — dự báo không đọc nửa khung); trang Đề xuất có dòng vàng
    *"Chưa đóng 1 khung vì xe chưa về từ chuyến trước (đóng ở lần chạy sau, khi chuyến đó được Hoàn thành ở Bảng điều
    hành): khung 12:00 …, tuyến #…: Xe … vẫn đang chạy chuyến #… "*; log có dòng `WARN` cùng nội dung
  - Bước 3: khung của C đóng; xe 12 `READY`; dòng vàng không còn
- **Đã chạy:** 2026-12-18 tối, bản sao DB thật lúc 16:33 (ba chuyến 12:00 #51805/#51806/#51808 đưa về `ACTIVE` bằng SQL
  trên bản sao để dựng cảnh "job 01:00 chưa chạy"): bước 1 với #51810 → #51805, #51808 đóng, xe 5 odometer 311880 →
  312060, vẫn `TRAVELING`; bước 2 với #3340 (tuyến 1, 22/09) → #51805 đóng, #51806 giữ lại, dòng vàng đúng như trên;
  bước 3 → #51806 đóng, xe 12 `READY`. Trước bản sửa: bước 1 để xe 5 `READY` khi #51810 đang chạy; với luật V1 cả bước
  đóng rollback mỗi đêm (bảng V1/V2/V3 ở mục "Ruling mới cho #29", `current_bugs_found.md`)
- **Tự động hoá:** `SimulatedOperationsTest.aLaterTripAlreadyDeparted_doesNotStopClosingTheEarlierSlot_andTheBusStaysTravelling`,
  `…aBusStillOnAnEarlierTrip_holdsBackOnlyItsSlot_untilThatTripIsCompleted`

## PHỤ LỤC: MA TRẬN CHUYỂN TRẠNG THÁI FSM

| Từ → Đến | ACTIVE | PENDING | DEPARTED | COMPLETED | CANCELLED |
|---|---|---|---|---|---|
| **PENDING_APPROVAL** | ✅ | ✅ (self) | ❌ | ❌ | ✅ |
| **ACTIVE** | ✅ (self) | ❌ | ✅ | ❌ | ✅ |
| **DEPARTED** | ❌ | ❌ | ✅ (self) | ✅ | ❌ |
| **COMPLETED** | ❌ | ❌ | ❌ | ✅ (self) | ❌ |
| **CANCELLED** | ❌ | ❌ | ❌ | ❌ | ✅ (self) |

*Ghi chú: Self-transition (from == to) luôn trả về `true` và không kích hoạt đồng bộ BusStatus*

---

## PHỤ LỤC: MA TRẬN XÓA MỀM CHUYẾN XE

| Trạng thái | ticketsSold | Kết quả | Exception |
|---|---|---|---|
| DEPARTED | bất kỳ | ❌ Chặn cứng | `IllegalStateException` |
| COMPLETED | bất kỳ | ❌ Chặn cứng | `IllegalStateException` |
| ACTIVE | > 0 | ❌ Chặn (đếm dưới khoá từ Phase 9, F-4; cũng không Hủy được — ĐV-3) | `IllegalStateException` |
| ACTIVE | = 0 | ✅ Cho phép | - |
| PENDING_APPROVAL | bất kỳ | ✅ Cho phép | - |
| CANCELLED | bất kỳ | ✅ Cho phép | - |

*Lượt của vòng dự báo (lỗi #37, 2026-12-18): nút Xóa xoá theo cả vòng — mọi lượt chưa `CANCELLED` phải xoá được theo
bảng trên, không thì không lượt nào bị xoá; lượt đã `CANCELLED` xoá riêng.*

---

## PHỤ LỤC: MA TRẬN isHotTrip() — 5 GATE CHẶN

| Gate | Điều kiện | Kết quả nếu FAIL |
|---|---|---|
| **Gate 1** | `occupancyRate > 0.9` | `return false` |
| **Gate 3** | `departureTime.isAfter(now)` | `return false` — log "đã khởi hành" |
| **Gate 4** | `hoursUntilDeparture >= 72` | `return false` — log "không đủ thời gian" |
| **Gate 5A** | Chỉ áp dụng khi `occupancyRate < 0.95` | — |
| **Gate 5B** | `hoursOnSale >= 48` (nếu Gate 5A) | `return false` — log "spike ảo" |
| **BYPASS** | `occupancyRate >= 0.95` | Bỏ qua Gate 5 hoàn toàn |

---

## PHỤ LỤC: THỐNG KÊ TEST CASE

| Module | Số TC | Happy Path | Error/Edge Case |
|---|---|---|---|
| Module 1 — Bus Management | 16 | 7 | 9 |
| Module 2 — Station Management | 6 | 3 | 3 |
| Module 3 — Trip FSM & CRUD | 41 | 15 | 26 |
| Module 4 — Rule-based Scheduler | 22 | 6 | 16 |
| Module 5 — Admin Approval | 19 | 11 | 8 |
| Module 6 — Security & Config | 6 | 2 | 4 |
| Module 7 — Incident Management | 20 | 12 | 8 |
| **TỔNG** | **130** | **56** | **74** |

> **⚠️ Bảng này đã lệch so với thực tế (phát hiện 2026-07-17, chưa đối soát):** đếm trực tiếp
> số heading `### TC_*` trong file cho ra **108** case, không phải 94. Cụ thể: `TC_SEC` thực có
> **8** case (Phase 0 thêm `TC_SEC_005B`/`TC_SEC_005C` nhưng không cập nhật bảng này), `TC_FSM`
> thực có **29**, và **8** case `TC_DEL` không được tính vào module nào. Chỉ dòng Module 7 và
> dòng TỔNG (tổng số học của các dòng trong bảng) là mới; các dòng cũ được giữ nguyên thay vì
> đoán lại phần Happy/Error của chúng. Cần một lượt đối soát riêng. *(2026-09-21: Module 7 +2 —
> `TC_INC_019`/`TC_INC_020`, phạm vi mời của dropdown chuyến — dòng Module 7 và TỔNG cộng thêm 2
> theo đúng cách bảng này vẫn đang được duy trì; phần lệch cũ chưa đối soát vẫn nguyên.)* *(2026-09-23: Module 5 +1 — `TC_APR_014`, Group C(a) — cộng theo cùng cách. Group C(c) — cảnh báo khi sửa km của tuyến có chuyến `DEPARTED` — chưa có TC thủ công vì Quản lý Tuyến chưa có module (xem "Khoảng trống đã biết" ngay dưới); nó được khoá bằng `RouteServiceDistanceWarningTest` (4 test).)* *(2026-09-24: Module 5 +1 — `TC_APR_015`, lỗi #27 (nút Từ chối ở MANUAL MODE) — cộng theo cùng cách, tính vào Error/Edge Case.)* *(2026-09-24: Module 5 +1 — `TC_APR_016`, mục #26 (số ghế theo xe khi duyệt thủ công) — tính vào Happy Path. `TC_AI_010`/`TC_AI_011` được cập nhật tại chỗ, không đổi số lượng.)* *(2026-11-17: Module 1 +2 — `TC_BUS_012` (bến nhà bắt buộc, Error/Edge) và `TC_BUS_013` (đổi bến nhà, Happy Path), CT5a của đợt cặp tuyến — cộng theo cùng cách. Bến nhà của **tài xế** chưa có case thủ công vì Quản lý Tài xế chưa có module (xem "Khoảng trống đã biết"); nó được khoá bằng `DriverServiceHomeStationTest` (4 test) và đã chạy tay trên bản sao ngày 2026-11-17.)* *(2026-11-17, CT5b: Module 4 +2 — `TC_AI_019` (Happy Path), `TC_AI_020` (Error/Edge); Module 5 +1 — `TC_APR_017` (Happy Path) — cộng theo cùng cách. Màn Đề xuất tăng cường (Module 10) không thêm case: phép kiểm 25 thẻ / 0 vi phạm vị trí ghi ở `route_pairs_progress.md`, CT5b.)* *(2026-11-17, lỗi #35/#36: Module 3 +1 — `TC_TRIP_044` (Error/Edge) — cộng theo cùng cách. Phần hiệu năng của #35 đo bằng `performance_schema`, không thành test case.)* *(2026-11-19, CT6 lịch thường lệ: Module 3 +4 — `TC_TRIP_045` (Happy Path), `TC_TRIP_046`, `TC_TRIP_047`, `TC_TRIP_048` (Error/Edge) — cộng theo cùng cách. Lịch thường lệ đặt ở Module 3 vì nó tạo chuyến qua đúng lối của form Tạo.)* *(2026-11-22, CT7 lãi cả vòng và trang Kế hoạch cặp tuyến: Module 8 +1 — `TC_FC_010`; Module 10 +4 — `TC_RC_008` (Happy Path), `TC_RC_009`, `TC_RC_010` (Error/Edge), `TC_RC_011` (Happy Path); Module 11 +1 — `TC_WI_006` (Regression). Bảng trên chỉ có Module 1–7 như trước, nên các dòng của nó không đổi. `TC_RC_001`, `TC_RC_002` sửa tại chỗ theo cách 2a và lãi cả vòng.)* *(2026-11-23, CT7c + CT7d (CM-24, CM-25): Module 1 +1 — `TC_BUS_014` (Happy Path); Module 3 +2 — `TC_TRIP_049` (Happy Path), `TC_TRIP_050` (Error/Edge); Module 10 +2 — `TC_RC_012` (Happy Path), `TC_RC_013` (Error/Edge) — cộng theo cùng cách. `TC_RC_008` sửa tại chỗ: lượt về là cùng xe, cùng tài xế.)* *(2026-11-25, CT8 (QĐ-24): Module 3 +3 — `TC_TRIP_051`, `TC_TRIP_053` (Happy Path), `TC_TRIP_052` (Error/Edge); Module 4 +1 — `TC_AI_021` (Error/Edge); Module 5 +3 — `TC_APR_018`, `TC_APR_019` (Happy Path), `TC_APR_020` (Error/Edge); Module 10 +7 — `TC_RC_014`, `TC_RC_020` (Happy Path), `TC_RC_015`…`TC_RC_019` (Error/Edge/Regression) — cộng theo cùng cách. `TC_AI_007`–`TC_AI_009` viết lại tại chỗ theo khung (CT8c); nhóm 4.1 thêm một ghi chú.)* *(2026-11-25, CT9 (QĐ-25, QĐ-26): Module 4 +1 — `TC_AI_022` (Error/Edge); Module 5 +1 — `TC_APR_021` (Happy Path); Module 10 +6 — `TC_RC_021`, `TC_RC_023`, `TC_RC_025`, `TC_RC_026` (Happy Path), `TC_RC_022`, `TC_RC_024` (Error/Edge); Module 11 +1 — `TC_WI_007` (Regression) — cộng theo cùng cách.)* *(2026-12-23, lỗi #44, #46, #47: Module 1 +1 — `TC_BUS_015` (Error/Edge); Module 3 +1 — `TC_TRIP_056`, Module 5 +1 — `TC_APR_025` (Happy Path) — cộng theo cùng cách. Lỗi #45 chưa có case tay: khoá bằng `DashboardServiceAiStatsTest`.)* *(2026-12-25, lịch 45 ngày: Module 1 +1 — `TC_BUS_016` (Happy Path); Module 3 +2 — `TC_TRIP_060`, `TC_TRIP_061` (Happy Path); Module 12 +1 — `TC_BK_017` — cộng theo cùng cách.)*

> **Khoảng trống đã biết:** Phase 1 (Quản lý Tài xế, Quản lý Tuyến đường, Bảng Điều hành)
> chưa có module test case riêng — các chức năng đó hiện chỉ được chạm tới gián tiếp qua
> TC_INC_012/TC_INC_013. Phase 4 (Đề xuất tài xế khả dụng) cũng chưa có case nào. Đây là nợ
> tài liệu, không phải nợ tính năng.
>
> *(Bổ sung 2026-12-23, lỗi #43.)* **Khoá lộ trình của tuyến đã có chuyến** cũng thuộc khoảng trống này: khoá bằng
> `RouteServiceStopsLockTest` (9 lượt chạy). Cách thử tay: mở form Sửa tuyến 2 — hai ô bến bị khoá, có khung vàng, không
> có nút "Thêm Trạm Dừng"; đổi km rồi Lưu vẫn thành công. Mở form Sửa một tuyến chưa có chuyến: thêm, xóa, đổi bến như
> cũ.
>
> *(Bổ sung 2026-10-23, GĐ7 của đợt thiết kế lại dự báo.)* Ba thay đổi của đợt đó chưa có case thủ công
> nhưng đã được khoá bằng test tự động: **hướng dòng khách dịp lễ** trên form tuyến (GĐ1) —
> `RouteServiceHolidayFlowTest` (tạo, sửa, sửa về "Không theo chiều", giá trị lưu ở cột) cùng
> `HolidayCalendarTest` (ngày Tết / Giỗ Tổ 2023–2032, cửa sổ, từ chối ngoài phạm vi); **bộ sinh dữ liệu
> lịch sử** (GĐ2–GĐ3) — `HistorySimulationTest`, `HistoricalDataBackfillPlanTest`,
> `HistoricalDataBackfillGenerateTest`; **cửa sổ ngày của danh sách chuyến** (GĐ2) có cả TC_TRIP_043
> lẫn `TripServiceTripListTest`.

> **Bổ sung 2026-12-26 (lỗi #51–#54):** `TC_BUS_017`, `TC_BUS_018`, `TC_FSM_023b`. Bảng thống kê phía trên vẫn
> **cố ý chưa cộng thêm**, cùng lý do ghi ở dưới.

> **Bổ sung 2026-12-25 (LD-13, LD-14):** `TC_TRIP_062`, `TC_TRIP_063`, `TC_WI_008`. Bảng thống kê phía trên vẫn
> **cố ý chưa cộng thêm**, cùng lý do ghi ở dưới.

> **Bổ sung 2026-12-02/03 (Phase 9 P9-1…P9-6):** thêm Module 12 — Đặt vé: bán vé tại quầy và khách ảo, 14 case
> `TC_BK_001`–`TC_BK_014` (7 happy path, 7 error/edge/concurrency/regression; TC_BK_010–011 của P9-4 vừa là happy path
> vừa khoá hồi quy; TC_BK_012 là màn "Khung đã chạy" của P9-5; TC_BK_013 là luồng demo, TC_BK_014 là tổng duyệt nhiều
> đêm của P9-6). TC_TRIP_051 ghi thêm rằng luật rót vé đã thay ở P9-4. Ma trận xoá mềm ghi thêm việc đếm
> vé dưới khoá. Bảng thống kê phía trên vẫn **cố ý chưa cộng thêm**, cùng lý do ghi ở dưới.

> **Viết lại 2026-10-23 (đợt thiết kế lại dự báo, GĐ6, QĐ-17):** Module 10 viết lại theo đơn vị nhu cầu:
> 7 case `TC_RC_001`–`TC_RC_007` (TC_RC_003 cũ "cảnh báo trùng khung" thành "giữ chỗ" vì cảnh báo đó đã bỏ;
> thêm TC_RC_006 chuyến lỗ dự kiến, TC_RC_007 xe khan hiếm về chuyến có lãi). Thêm Module 11 — What-if, 5 case
> `TC_WI_001`–`TC_WI_005` (Phase 8 trước đây chưa có case nào). TC_FC_009 viết lại. Các luật mới còn được khoá
> bằng `RecommendationServiceTest`, `WhatIfSimulationServiceTest`, `ForecastServiceRulesTest`. Bảng thống kê phía
> trên vẫn **cố ý chưa cộng thêm**, cùng lý do ghi ở dưới.

> **Viết lại 2026-10-22 (đợt thiết kế lại dự báo, GĐ5, QĐ-16):** Module 8 viết lại theo dự báo nhu cầu
> của khung: 9 case `TC_FC_001`–`TC_FC_009` (TC_FC_003 cũ "chu kỳ cuối tuần" bỏ cùng mô hình cũ; TC_FC_004 cũ
> thành TC_FC_008). Các luật mới còn được khoá bằng `ForecastServiceTest`, `ForecastServiceRulesTest`,
> `ForecastServiceReferenceTest`. Bảng thống kê phía trên vẫn **cố ý chưa cộng thêm**, cùng lý do ghi ở dưới.

> **Bổ sung 2026-07-23 (Phase 7 bước 2):** thêm Module 10 — Đề Xuất Tăng Cường, 5 case
> `TC_RC_001`–`TC_RC_005` (1 happy path, 4 edge/regression/tương-đương), tất cả chỉ đọc. `TC_RC_002`
> chống thoái hóa (ngưỡng 0.90 không được sinh chỗ thứ tư); `TC_RC_005` là case **tương đương
> tự động** (`TripServiceAvailabilityContextTest`) khóa việc predicate Java in-memory luôn khớp
> điều kiện SQL sau khi thêm tối ưu preload. Bảng thống kê phía trên **cố ý chưa cộng thêm** (đã
> lệch từ trước).

> **Bổ sung 2026-07-22 (Phase 7 bước 1):** thêm Module 9 — Đề Xuất Thay Thế Phương Tiện, 4 case
> `TC_VR_001`–`TC_VR_004` (1 happy path, 3 edge/regression case), tất cả chỉ đọc. `TC_VR_002` và
> `TC_VR_003` là hai case **chống thoái hóa**: case đầu bắt lỗi nếu ai đó biến màn này thành bản
> sao của Cảnh báo bảo dưỡng, case sau bắt lỗi nếu bộ lọc loại sự cố bị gỡ.

> **Bổ sung 2026-07-22 (Phase 6):** thêm Module 8 — Dự Báo Nhu Cầu, 4 case `TC_FC_001`–`TC_FC_004`
> (1 happy path, 3 edge case), tất cả đều chỉ đọc. Bảng thống kê phía trên **cố ý chưa được cộng
> thêm**: nó đã lệch từ trước (xem cảnh báo ngay trên) và việc cộng thêm vào một tổng sai sẽ chỉ
> làm sai lệch trông có vẻ chính xác hơn. Cần một lượt đối soát riêng cho cả bảng.

---

*Tài liệu này được soạn dựa trên phân tích mã nguồn thực tế từ `repomix-output.xml`. Mọi tên biến, thông báo lỗi, tên hàm và logic nghiệp vụ được trích xuất trực tiếp từ code.*