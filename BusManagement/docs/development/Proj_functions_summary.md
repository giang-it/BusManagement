# Tóm tắt Chức năng Project: BusManagement

> Tài liệu này tổng hợp **toàn bộ chức năng đã được lập trình thực tế** trong source code (không phải spec lý thuyết), dựa trên việc đọc trực tiếp từng file trong `repomix-output.xml`. Mục tiêu: làm input cho Codex review/kiểm tra logic.

---

## 0. Thông tin chung

- **Tech stack:** Java 17, Spring Boot 4.0.8 (`pom.xml:8`), Spring Data JPA (Hibernate), Thymeleaf, MySQL, Lombok.
- **Kiến trúc:** Layered (Controller → Service → Repository → Domain/Entity), có một REST Controller (`TripRestController`) phục vụ AJAX.
- **Bảo mật:** `SecurityConfig` cho phép **mọi request không cần đăng nhập** (`anyRequest().permitAll()`, CSRF/form-login/http-basic đều bị tắt). Không có phân quyền ROLE_ADMIN/ROLE_DRIVER/ROLE_USER nào được enforce ở tầng Spring Security, dù entity `User`/`Role` có định nghĩa enum 3 vai trò.
- **Database init:** Mặc định `spring.jpa.hibernate.ddl-auto=update` — dữ liệu **được giữ** qua các lần khởi động, `DataInitializer` không chạy. Chỉ profile `demo` (`-Dspring-boot.run.profiles=demo`) mới dùng `create-drop` + chạy `DataInitializer` (`@Profile("demo")`) để xóa sạch và seed lại dữ liệu test. Test dùng DB riêng `busmanagement_test`.
- **Soft delete:** `Trip` dùng `@SQLDelete` + `@SQLRestriction("is_deleted = false")` — mọi `delete()` qua JPA chỉ là UPDATE `is_deleted=true`, và mọi SELECT tự động loại các trip đã xóa.

### Khoảng cách giữa spec ban đầu và code thực tế

`.agent_instructions/03_functional_spec.md` mô tả bốn nhóm: Admin, Tài xế, Khách hàng, Hệ thống tự động. Code hiện có nhóm **Admin** gần như đầy đủ và phần lớn nhóm **Hệ thống tự động**; **chưa có** trang cho tài xế và khách hàng, đăng nhập, thanh toán, thông báo. Đối chiếu từng mục, gồm cả phiếu đăng ký đề tài: `proposal_coverage.md` (2026-12-26).

---

## 1. Domain Model (Entities)

| Entity | Vai trò | Trường đáng chú ý |
|---|---|---|
| `User` | Tài khoản hệ thống | `username`, `password` (plaintext, không mã hóa), `role` (enum `Role`), quan hệ 1-1 với `Driver` |
| `Role` | Enum | `ROLE_ADMIN`, `ROLE_DRIVER`, `ROLE_USER` — định nghĩa nhưng không được Spring Security sử dụng để phân quyền |
| `Driver` | Hồ sơ tài xế, `@MapsId` dùng chung PK với `User` | `licenseNumber`, `licenseExpiryDate`, `experienceYears`, `totalDrivingHours24h` (giờ lái nền, dữ liệu giả; từ 2026-12-26 dữ liệu mẫu để 0 cho mọi người), `monthlyRestDays`, `isActive`; method `isLicenseValid(LocalDate)` (kiểm theo ngày khởi hành) + `isLicenseValid()` (theo hôm nay, chỉ để hiển thị) |
| `Bus` | Xe khách | `licensePlate`, `busType` (N-1 `BusType`), `odometer`, `lastMaintenanceOdometer`, `maintenanceThreshold`, `status` (enum `BusStatus`); methods `getKmSinceLastMaintenance()`, `needsMaintenance()` |
| `BusStatus` | Enum | `READY`, `TRAVELING`, `REPAIRING` |
| `BusType` | Loại xe | `typeName` (unique), `capacity` |
| `Route` | Tuyến đường | `distanceKm`, `estimatedDuration`, `suitableBusType` (N-1 `BusType`), `holidayFlow` (enum `HolidayFlow`, cho phép null — dành cho dự báo nhu cầu, QĐ-8 của `forecast_decisions.md`; bộ sinh dữ liệu đọc nó từ GĐ2, Demand Forecast từ GĐ5 để chia nhóm học hệ số lễ), `routeStations` (1-N, `@BatchSize(20)`). **Không còn** hai cột text `departurePoint`/`destinationPoint` (đã xoá — `Route.java` chỉ còn comment "ĐÃ XÓA"; đính chính 2026-09-19, câu cũ ở đây mâu thuẫn với `database_schema.md`): điểm đi/đến được **suy ra** từ `routeStations` theo `stopOrder` qua `getDepartureStation()`/`getDestinationStation()`, và `getDeparturePointDisplay()`/`getDestinationPointDisplay()` trả tên trạm (hoặc "(Chưa gán trạm)") cho tầng view; method `getSuitableBusType()` chỉ trả field: loại xe gợi ý do Admin chọn, `null` = không quy định |
| `HolidayFlow` | Enum | `LEAVING_HUB` (rời TP lớn), `TOWARD_HUB` (về TP lớn); `Route.holidayFlow = null` nghĩa là không theo chiều |
| `Holiday`, `HolidayCalendar` | Lịch ngày lễ — **không phải entity**, không có bảng | 5 dịp theo Điều 112 BLLĐ 2019 và cửa sổ quanh mỗi dịp; ngày neo âm lịch lấy từ bảng tra 2022–2033 có ghi nguồn, phủ 01/01/2023 → 31/12/2032, ngoài phạm vi thì ném lỗi (QĐ-9). Dùng bởi bộ sinh dữ liệu (`HistorySimulation`, `HistoricalDataBackfill`, từ GĐ2) và Demand Forecast (`SlotDemandModel` từ GĐ4, `ForecastService` từ GĐ5) |
| `Station` | Bến xe | `stationName`, `address`, `routeStations` (1-N) |
| `RouteStation` | Bảng nối Route-Station (Embeddable composite key `RouteStationId`) | `stopOrder` |
| `Trip` | Chuyến xe — entity trung tâm | `route`, `bus`, `driver` (tài xế chính), `assistant` (phụ xe, cũng là `Driver`), `coDrivers` (`List<Driver>`, ManyToMany — tài xế phụ cho chuyến dài), `departureTime`, `arrivalTimeExpected`, `totalSeats`, `ticketsSold`, `price`, `status` (enum `TripStatus`, default `PENDING_APPROVAL`), `originalTrip` (self-reference cho chuyến tăng cường), `isExtraTrip`, `saleOpenedAt`, `isDeleted` (soft-delete flag). Methods: `getOccupancyRate()`, `needsReinforcement()` (>90%), `getTripDurationHours()`, `getHoursOnSale()`, `getHoursUntilDeparture()` |
| `TripStatus` | Enum | `ACTIVE`, `PENDING_APPROVAL`, `DEPARTED`, `COMPLETED`, `CANCELLED` |

---

## 2. Finite State Machine (FSM) cho Trip.status

Định nghĩa whitelist trong `TripService.canTransition()`:

```
PENDING_APPROVAL → ACTIVE | CANCELLED
ACTIVE            → DEPARTED | CANCELLED
DEPARTED          → COMPLETED
COMPLETED, CANCELLED → (terminal, không chuyển đi đâu nữa)
(from == to luôn hợp lệ, coi như no-op)
```

- Mọi thay đổi status hợp lệ **phải** đi qua `TripService.updateTripStatus(tripId, newStatus)`. Hàm này: kiểm tra `canTransition()`, nếu chuyển sang `ACTIVE` thì gọi `changeStatusToActive()` (đóng dấu `saleOpenedAt` nếu chưa có), đồng bộ `BusStatus` (ACTIVE→DEPARTED: set bus = TRAVELING; →COMPLETED: set bus = READY, trừ khi xe còn chuyến `DEPARTED` khác thì giữ TRAVELING), rồi save. **Lỗi #29 (ruling V3, 2026-12-18):** vào `DEPARTED` bị từ chối khi xe chưa về từ chuyến trước — còn chuyến `DEPARTED` khác của cùng xe khởi hành trước hoặc cùng giờ. Luật nằm một chỗ: `departRefusalReason(tripId, busId, departure)` / `departRefusalReasons(trips)` (một câu truy vấn `TripRepository.findByBusIdInAndStatus` cho cả danh sách); bốn nơi hỏi nó: `updateTripStatus` (chặn thật), form Sửa (trước bước 1, với xe và giờ của form), Bảng điều hành (thay nút "Xuất phát" bằng "Xe chưa về"), job đêm (`SimulatedOperations` bỏ qua cả khung vướng, báo ở trang Đề xuất qua `NightlyRunDto.blockedSlots`). Chuyến khởi hành SỚM hơn chuyến đang chạy vẫn xuất phát được: job ghi bù chuyến 12:00 khi chuyến 18:00 của cùng xe đã được bấm Xuất phát.
- Các luồng đã được audit và sửa để **không bypass FSM**: `cancelTrip()`, `rejectTrip()`, `updateTrip()` (tách 2 bước: update field thường qua `updateManualTrip()`, đổi status qua `updateTripStatus()`).
- `createManualTrip()` dùng `changeStatusToActive()` trực tiếp (không qua `updateTripStatus()`) vì đây là trường hợp **tạo**: `Trip` còn transient (id `null`, chưa có bản ghi nào trong DB) ⇒ thật sự không có "from state" nào để kiểm. Lưu ý trạng thái của nó lúc đó **không** phải mặc định `PENDING_APPROVAL` của entity — `AdminTripManagementController.createTrip():117` đã set thẳng `ACTIVE` trước khi gọi service. Hệ quả: **không được gom guard của #20 vào trong `changeStatusToActive()`**, vì nó sẽ ném lỗi ở đúng lối tạo chuyến này.
- `approveTrip()`/`confirmAutoAssignedTrip()` **cũng** dùng `changeStatusToActive()` trực tiếp, nhưng **KHÔNG** vì lý do trên: cả hai mở đầu bằng `tripRepository.findById(tripId)`, tức thao tác trên bản ghi đã tồn tại và **có** from-state. Từ bản sửa lỗi **#20**, cả hai gọi `requirePendingApproval(trip)` ngay đầu method, nên chỉ chuyến `PENDING_APPROVAL` mới được duyệt — đúng dòng duy nhất mà whitelist FSM cho phép đi tới `ACTIVE`.
  > ⚠️ **Đính chính (2026-08-12).** Trước đó dòng này gộp cả ba method vào một câu: *"đây là trường hợp tạo/duyệt — không có 'from state' cần kiểm tra transition"*. Câu đó **đúng với `createManualTrip()` và sai với hai method kia** — một tính chất của method thứ nhất bị khái quát cho cả ba. Chính câu sai đó là thứ đã khiến lỗ #20 sống sót qua **ba** lần rà toàn dự án: đợt audit "không bypass FSM" ghi ở gạch đầu dòng trên đã dừng lại ở đây vì tài liệu nói không có gì phải kiểm. Cùng khuôn với lỗi #14, nơi một câu javadoc sai cũng đã che lỗi khỏi các lần rà trước.

---

## 3. Module: Quản lý Xe (Bus)

**Controller:** `AdminBusController` (`/admin/buses`) — list/create/edit/delete qua `BusService`.
**Service:** `BusService`

- `findAllWithBusType()`, `findById()`, `findAllBusTypes()`.
- `saveBus()`: **CHỈ dùng để TẠO MỚI** (ném `IllegalArgumentException` nếu entity đã có id — cập nhật phải qua `updateBus`). Auto-default `maintenanceThreshold=5000.0`, `lastMaintenanceOdometer=0.0`, `odometer=0.0` nếu null, rồi `validate()`.
- `updateBus(id, form)`: nạp bản ghi cũ rồi **chép từng field** (khuôn `IncidentService.updateIncident`). Ba ô số để trống nghĩa là **giữ nguyên giá trị cũ**, không phải đặt về 0 — mặc-định-lúc-tạo áp cho luồng sửa chính là lỗi #16 (xoá trắng ô odometer làm mất số km trọn đời). Muốn đặt 0 thì gõ số 0. **Chặn** chuyển status sang `REPAIRING` nếu xe còn trip ở `PENDING_APPROVAL`/`ACTIVE`/**`DEPARTED`** — tức **mọi chuyến chưa kết thúc**, đúng phần bù của tập trạng thái cuối trong FSM, và đúng cùng tập `DriverService.BUSY_STATUSES` đang dùng để chặn khóa tài xế. (`DEPARTED` được thêm 2026-08-06, lỗi #15: trước đó xe đang lăn bánh vẫn đánh dấu bảo trì được, rồi dấu ấy bị side-effect `COMPLETED → READY` xoá âm thầm.)
- `validate()` (dùng chung cho cả hai): odometer ≥ 0, km bảo trì cuối ≥ 0, `odometer ≥ lastMaintenanceOdometer` (nếu không `kmSinceLastMaintenance` âm ⇒ xe không bao giờ tới hạn bảo trì), `maintenanceThreshold > 0` (ngưỡng 0 khiến `needsMaintenance()` luôn true ⇒ xe bị khoá vĩnh viễn).
- **Guard thứ hai trong `updateBus()` — không cho HẠ loại xe (Group C(d), 2026-09-23):** chặn khi sức chứa của loại mới **nhỏ hơn số ghế lớn nhất** mà các chuyến chưa kết thúc của xe đang mở bán (`TripRepository.findMaxTotalSeatsForBus`, cùng tập trạng thái với guard `REPAIRING` — nay gom thành hằng số `UNFINISHED_TRIP_STATUSES` để hai guard không giữ hai bản sao). Đây là cửa sau của luật #22: luật đó nằm ở `validateBusForTrip()` nên chỉ kiểm lúc **gán xe vào chuyến**, không kiểm lúc đổi loại xe — hạ xe Ghế ngồi (50) xuống Limousine (22) làm mọi chuyến đang mở bán quá số chỗ kèm báo THÀNH CÔNG. Luật phát biểu là **"không làm tệ hơn"**: chỉ chặn khi loại mới nhỏ hơn loại đang có, nên giữ nguyên hoặc nâng lên luôn được phép (nâng lên chính là đường Admin tự khắc phục một vi phạm tồn đọng). Bất đối xứng đó là cố ý — xe 20 đã vi phạm #22 sẵn từ trước (chuyến 6, `DEPARTED`, 40 ghế trên xe 22 chỗ, giữ làm lịch sử), nếu guard chỉ hỏi "sức chứa mới < ghế đang bán" thì xe đó không sửa nổi cả odometer. Xe chưa gán loại thì bỏ qua, đúng cách #22 bỏ qua.
- **Chống trùng biển số (lỗi #52, 2026-12-26):** `refusePlateOfAnotherBus()` gọi ở cả tạo lẫn sửa. Cách so chung nằm ở `service/SameText` (bỏ qua hoa thường, khoảng trắng thừa; giữ dấu): `holderOf(giá trị mới, giá trị đang lưu, danh sách, cách đọc)` trả về bản ghi đang giữ giá trị đó, hoặc rỗng khi ô để trống hay không đổi. Cùng khuôn: `StationService.refuseNameOfAnotherStation()`, `DriverService.refuseLicenceOfAnotherDriver()`, `RouteService.refuseStopsOfAnotherRoute()` (cùng các bến, cùng thứ tự). DB không có `unique` cho các cột này, theo ruling.
- **Tình trạng bảo trì trên danh sách xe (lỗi #53, 2026-12-26):** ba mức như Dashboard, hỏi thẳng `needsMaintenance()` và `isNearMaintenance(0)`.
- `deleteBus()`: **chặn cứng** xóa nếu xe đã từng gắn với bất kỳ trip nào (`existsByBusId`) — gợi ý đổi sang `REPAIRING` thay vì xóa.
- **Loại xe bắt buộc (lỗi #46, 2026-12-23):** `validate()` gọi `requireBusType()`, áp cho cả tạo lẫn sửa. Ô loại xe trên form không dùng `th:field` (nó làm trình duyệt chọn sẵn loại đầu danh sách), cùng khuôn ô Bến nhà.
- **Bến nhà (QĐ-23, CT5a, 2026-11-17):** `Bus.homeStation` (cột `home_station_id`) bắt buộc. Form có ô `required`; `validate()` gọi `requireHomeStation()`, nên áp cho cả tạo lẫn sửa; `updateBus()` chép trường này như mọi trường khác. Danh sách bến cho form đến từ `@ModelAttribute("stations")` của `AdminBusController` (tiêm `StationService`). Vị trí của xe tính bằng `domain/LocationRule`. Từ CT5b (2026-11-17) gắn vào việc chọn xe — xem §7.6, §7.7. Tài xế có trường giống hệt (`Driver.homeStation`, `DriverService.requireHomeStation()`; lối tạo kiểm trước mọi lần ghi).
- **Ngày bảo trì dự kiến (route pairs CT7d, CM-25 cách M1, 2026-11-23):** `Bus.plannedMaintenanceDate` (cột `planned_maintenance_date`, cho phép null). Chỉ Lịch thường lệ đặt (§20.4b); danh sách xe và form sửa chỉ hiển thị. `updateBus()` thấy km lần bảo trì cuối **tăng** (Admin ghi nhận bảo trì) thì tự xoá (`recordMaintenance`, cuối lớp); giữ nguyên hay giảm (sửa lỗi gõ) thì giữ. `saveBus()` luôn để trống — POST tự chế không đặt được. Ngày đã qua mà chưa ghi nhận thì hết tác dụng (`Bus.hasPlannedMaintenance(today)`). **Nhiều ngày cho một xe (LD-5, 2026-12-25):** cột cũ giữ ngày **gần nhất**, các ngày sau ở bảng `bus_later_maintenance_dates` (`Bus.laterMaintenanceDates`); đọc, ghi qua `allPlannedMaintenanceDays()`, `activeMaintenanceDays(today)`, `addPlannedMaintenance`, `dropPlannedMaintenanceThrough`, `clearPlannedMaintenance`. Ghi nhận bảo trì bỏ các ngày đã qua; ngày sắp tới gần nhất chỉ bỏ khi km còn lại cộng các chuyến đã xếp tới ngày kế tiếp vẫn dưới 90%. Mốc 90% nay có một định nghĩa dùng chung: `Bus.reachesNearMaintenance(km)`; `isNearMaintenance` gọi nó với km thật.

**Lưu ý kiến trúc:** `AdminController` (`/admin`) chỉ có `GET /users/new` + `POST /users/save` gọi `AdminService.createNewUser()`. **Không có route tạo xe song song** — `BusService` là lối ghi `buses` duy nhất từ giao diện (ngoài `DataInitializer`/`HistoricalDataBackfill` là seeder). *(Câu cũ ở đây mô tả `/buses/new`, `/buses/save` và `AdminService.createNewBus()` — không có thứ nào tồn tại trong mã nguồn; đã sửa 2026-08-05 khi rà lối ghi cho bản sửa #16.)*

---

## 4. Module: Quản lý Bến xe (Station)

**Controller:** `AdminStationController` (`/admin/stations`) — list/create/edit/delete qua `StationService`.
**Service:** `StationService`

- `createStation()`: **CHỈ tạo mới** — ném `IllegalArgumentException` nếu entity đã có id (tripwire khuôn `BusService.saveBus()`, lỗi #21: trước đây một hàm `save()` là upsert, POST tự chế mang id có sẵn sẽ ghi đè bến đó).
- `updateStation(id, form)`: nạp bản ghi theo id từ URL rồi chép `stationName`/`address` (khuôn `updateBus`/`updateIncident`), không merge nguyên object form.
- `deleteById()`: chặn xóa nếu station đang có `routeStations` (đang thuộc tuyến nào), hoặc đang là **bến nhà** của xe hay tài xế, kể cả tài xế đã khoá (lỗi #39, 2026-12-18 — `refuseIfHomeStation()`, qua `BusRepository.findByHomeStationId` / `DriverRepository.findByHomeStationId`; câu báo nêu tối đa năm xe, năm tài xế).
- **`DataInitializer` CÓ seed `RouteStation`:** `createRoute()` (`DataInitializer:252`) gọi `linkRouteStation()` hai lần cho mỗi tuyến (`:261-262`, stopOrder 1 và 2), và cả 10 tuyến seed đều đi qua hàm đó (6 tuyến cũ + 4 tuyến chiều ngược của 3 cặp quanh Miền Đông, thêm ngày 2026-11-16 ở CT2). Lối ghi `routes` còn lại là `RouteService.createRoute()`/`updateRoute()`, nơi `validateRoute()` đòi tối thiểu 2 trạm — nên **không có đường nào tạo ra một tuyến không có trạm**, và điểm đi/đến luôn suy được từ `routeStations`.
  *(Câu cũ ở đây nói `DataInitializer` "(tùy version) **không seed `RouteStation`**", "`route_stations` có thể trống" và "route vẫn dùng String tự do cho điểm đi/đến". Cả ba vế đều sai, và **sai từ trước khi file này vào repo**: seeding `RouteStation` cùng việc xóa hai field String được làm ở `a3b0e63` **2026-06-27**, còn file này vào repo ở `07af949` **2026-07-14** — muộn hơn 17 ngày. Cùng hình dạng với đính chính `project_report.md` 🟣 #3 ngày 2026-09-19 ("đã cũ nửa câu ngay từ lúc được đưa vào `docs/`"). Đã sửa 2026-09-22.)*

---

## 5. Module: Quản lý Người dùng (User) — tối giản

**Controller:** `AdminController` (`/admin`)

- `GET /admin/dashboard`: thống kê `totalUsers`, `totalBuses`, `pendingTrips` (count theo `TripStatus.PENDING_APPROVAL`).
- `GET/POST /admin/users/new`, `/users/save`: tạo User **không phải tài xế** qua `AdminService.createNewUser()` — **không mã hóa password** (có comment TODO nhắc nhưng chưa làm). **Từ 2026-09-19 (lỗi #25):** select role không mời `ROLE_DRIVER` và service từ chối nó (tài xế phải tạo ở `/admin/drivers/create` để có hồ sơ `Driver` kèm theo); trùng username / username trống bị `AdminService.requireUsernameAvailable()` chặn với câu nghiệp vụ thay vì rơi xuống unique constraint của DB thành HTTP 500; controller bọc `try/catch` → flash "Lỗi: …" trên chính form như mọi controller khác. Luật username duy nhất nay ở **một** chỗ — `DriverService` uỷ quyền sang `AdminService.requireUsernameAvailable()` cho cả tạo lẫn sửa tài xế.

Không có chức năng sửa/xóa/list user nào khác trong code.

---

## 6. Module: Quản lý Trip (CRUD thủ công) — `AdminTripManagementController` (`/admin/trip-management`)

### 6.1. Danh sách & lọc
- `GET /trips`: liệt kê mọi trip **chưa kết thúc** (bất kể ngày) cộng trip **đã kết thúc** (`COMPLETED`/`CANCELLED`, suy từ FSM) khởi hành trong 30 ngày gần nhất, qua `TripService.getTripsForList(status, since)` → `TripRepository.findForTripList(...)` (JOIN FETCH đầy đủ route/bus/busType/driver/assistant/coDrivers, tránh N+1; mới nhất lên đầu). *(QĐ-12, 2026-10-21 — thay cho `findAllWithDetails()` nạp toàn bộ, vì lịch sử mô phỏng từ 2023 có ~21 nghìn chuyến.)*
- `GET /trips/filter?status=...&days=...`: lọc theo `TripStatus` với cùng cửa sổ; `days` ∈ {7, 30, 90}, giá trị khác dùng mặc định 30.
- **Nút nào được mời (lỗi #23, 2026-09-19):** cả hai handler đi qua `populateTripList()`, hàm này đưa vào model ba `Set<Long>` — `editableIds` (`editRefusalReason(trip) == null`), `cancellableIds` (`TripService.allowedTransitionsFrom(status)` chứa `CANCELLED` **và** chuyến chưa ở `CANCELLED`), `deletableIds` (`TripService.deleteRefusalReason(trip) == null`) — và `trip-list.html` chỉ hỏi `contains(trip.id)`. Template **không** còn tự chép điều kiện trạng thái: trước đây nút Hủy hiện cả trên `DEPARTED` (FSM cấm) và nút Xóa hiện theo `ticketsSold == 0` (chỉ đúng nhánh `ACTIVE` của `deleteTrip()`), tức 10 nút luôn bị từ chối và 136 chuyến bị giấu nút Xóa dù xóa được.

- **Nhãn "⚠ Xe không ở bến đi" / "⚠ Người không ở bến đi" (2026-12-23):** chuyến chưa xuất phát, từ hôm nay, mà theo lịch xe hay người đang ở bến khác lúc khởi hành. Tính bằng `TripFollowUpService.misplaced()`, cùng `LocationRule` với ghi chú của ô chọn; không biết đang ở đâu thì không gắn nhãn. Trang không lọc dùng lại danh sách đã nạp; trang lọc theo trạng thái nạp thêm lịch bằng một câu.

### 6.2. Tạo chuyến thủ công (Manual Trip Creation)
- `GET /trips/create`: hiển thị form, đổ toàn bộ `routes`, `buses`, `drivers` từ Repository (không lọc theo tình trạng rảnh/bận).
- `POST /trips/create`:
  1. Resolve `route`/`bus`/`driver` theo ID (404-style RuntimeException nếu không tìm thấy).
  2. Gán `assistant` nếu có; clear & gán `coDrivers` nếu có.
  3. **Hard-code** `trip.setStatus(ACTIVE)` và `trip.setExtraTrip(false)` ngay tại Controller; từ lỗi #28 (2026-12-18) đặt cứng thêm những trường một chuyến mới phải có — `ticketsSold = 0`, `saleOpenedAt`, `forecastLoopId`, `forecastLoopHold`, `originalTrip` = `null` — vì `@ModelAttribute Trip` bind được mọi setter, POST tự chế từng mang vào 999 vé.
  4. Gọi `tripService.createTripFromForm(trip)`: chặn giờ khởi hành **đã qua** (`!departure.isAfter(now)`, ruling 2026-12-18 — chỉ ở lối Tạo), rồi gọi `createManualTrip(trip)` để validate + lưu. Ô giờ khởi hành của form có `min` = phút kế tiếp (lớp không-mời).
  5. Bắt mọi `Exception`, hiển thị flash `error`, redirect lại form tạo (form rỗng, mất dữ liệu đã nhập).
- **`TripService.createManualTrip(trip)`:**
  - `validateTripInput(trip)` (lỗi #28, 2026-12-18; dùng chung với bản sửa): giờ khởi hành và giờ đến bắt buộc, giờ đến **sau hẳn** giờ khởi hành, `totalSeats ≥ 1`, `totalSeats ≥ ticketsSold`, `price` khác null và `≥ 0` (giá 0 được). Trước đó chỉ kiểm "giờ đến trước giờ đi" khi giờ đến khác null: chuyến giờ đến NULL lọt mọi câu kiểm trùng lịch. Luật "giờ đi chưa qua" **không** ở đây mà ở `createTripFromForm`, vì lịch thường lệ cũng lưu qua `createManualTrip` (CM-14) và đã tự bỏ khung đã qua theo `now` chụp đầu lượt chạy — đặt luật đồng hồ ở đây thì một lượt chạy vắt qua 06:00/12:00/18:00 sẽ ném lỗi và rollback cả lượt.
  - `validateBusForTrip(bus, trip, null)` — xem mục 6.5.
  - `validateStaffForTrip(trip, null)` — xem mục 6.5.
  - `changeStatusToActive(trip)` (set ACTIVE + đóng dấu `saleOpenedAt`).
  - Save, trả về `warning` (String|null) nếu có cảnh báo bảo trì.
  - **Vấn đề đã ghi nhận:** trip thủ công luôn ACTIVE ngay, bỏ qua hoàn toàn flow `PENDING_APPROVAL` mà chuyến máy đề xuất phải trải qua → 2 luồng tạo trip không nhất quán về FSM entry point.

### 6.3. REST endpoint hỗ trợ form tạo trip (Wizard) — `TripRestController` (`/api/admin/trips`)
- `GET /available-resources?departure=...&arrival=...` (ISO LocalDateTime): trả JSON `{buses: [...], drivers: [...], assistants: [...]}` gồm các xe/tài xế/phụ xe **thực sự rảnh** trong khung giờ, dùng cho JS phía form tạo trip lọc động (khắc phục một phần vấn đề "hiển thị toàn bộ DB" từng được ghi nhận ở review trước). Validate `arrival` phải sau `departure`.
- **`drivers` và `assistants` là HAI danh sách riêng (lỗi #13, sửa 2026-09-11).** `assistants` luôn là **siêu tập** của `drivers`: nó thiếu đúng bộ lọc trần 8h giờ lái, vì `validateStaffForTrip()` không áp trần đó cho vai trò phụ xe. Template phải đổ `drivers` vào dropdown Tài xế chính **và** các slot Tài xế phụ (hai vai trò này cầm lái nên *có* chịu trần), còn `assistants` chỉ vào dropdown Phụ xe. Dùng một danh sách cho cả ba chính là lỗi #13.
- DTO trả về cho bus: `id, licensePlate, typeName, capacity, brand`. DTO cho driver/assistant: `userId, fullName, licenseNumber, experienceYears` (cùng một `toDriverDto`).
- Nội bộ gọi `tripService.getAvailableBusesForTimeRange()`, `getAvailableDriversForTimeRange()` và `getAvailableAssistantsForTimeRange()` (xem 6.6).

### 6.4. Sửa chuyến (`updateTrip`)
- **Chính sách theo trạng thái (`editRefusalReason()`, lỗi #18):** chuyến ở `DEPARTED` hoặc `COMPLETED` **không sửa được trường nào** — soi gương đúng tập trạng thái mà `TripService.deleteTrip()` cấm xoá. `PENDING_APPROVAL`/`ACTIVE`/`CANCELLED` vẫn sửa bình thường (`deleteTrip` cũng cho xoá `CANCELLED`). Một câu: *chuyến sửa được cho tới khi xuất phát; sau đó nó là bản ghi, không còn là kế hoạch.* Luật nằm ở **một** method dùng chung cho cả GET lẫn POST, `switch` không có `default` nên thêm `TripStatus` mới sẽ vỡ biên dịch. Nút Sửa ở `trip-list.html` ẩn theo cùng tập — nhưng đó chỉ là lớp **không-mời**; lớp chặn thật là ở `POST /trips/update`.
- `GET /trips/edit/{id}`: từ chối + redirect nếu chuyến `DEPARTED`/`COMPLETED`; ngược lại load trip + dropdown route, xe đã lọc (`getAvailableBusesForTrip`), đồng thời gửi `driversForJs` (rút gọn) và `savedCoDriverIds` cho JS hiển thị sẵn lựa chọn cũ. **Người (🟣#3 trong `project_report.md`, sửa 2026-12-18):** ô Tài xế chính và các ô Tài xế phụ dùng `getAvailableDriversForTrip(id)`, ô Phụ xe dùng `getAvailableAssistantsForTrip(id)` — hai danh sách của màn Duyệt tay (lỗi #13: phụ xe không chịu trần 8h). Mỗi ô luôn kèm người **đang** giữ vai đó (`withAssigned`, so theo `userId`), kể cả khi nay không hợp lệ, giống ô Xe; người đó không được mời sang vai khác. Trước đó cả ba ô đổ `driverRepository.findAllWithUser()` — mọi hồ sơ, kể cả tài xế bị khoá, hết bằng. Danh sách tính theo giờ đã lưu của chuyến; Admin đổi giờ trên form thì danh sách không tính lại, bước lưu kiểm lại tất cả. **Select trạng thái chỉ liệt kê `TripService.allowedTransitionsFrom(trip.status)`** (lỗi #24, 2026-09-19) — trước đây liệt kê đủ `TripStatus.values()`.
  - **Đổi xe (lỗi #47, 2026-12-23):** ô số ghế tự theo số chỗ của xe mới (`data-capacity`), vẫn sửa được. Lưu mà vừa đổi xe vừa mở bán ít hơn số chỗ thì `updateManualTrip()` trả lời nhắc (`unsoldSeatsWarning`), không chặn.
- `POST /trips/update`: **tách rõ 2 bước** để giữ FSM:
  1. Cập nhật field thường (route, bus, driver, assistant, coDrivers, thời gian, giá, số ghế) qua `tripService.updateManualTrip(existingTrip, before)` — **không** set status ở bước này. `before` là `TripService.EditBaseline`, bản chụp tuyến, giờ, xe, kíp lúc nạp chuyến, chụp **trước** khi controller chép các ô của form vào entity.
  2. Nếu status mới khác status cũ → gọi `tripService.updateTripStatus(id, newStatus)` riêng để FSM `canTransition()` chạy và đồng bộ `BusStatus`.
  - **Pre-check trước bước 1 (lỗi #24):** vì hai bước là hai transaction, đích trạng thái được kiểm bằng `allowedTransitionsFrom()` **trước khi ghi gì** — đích không hợp lệ ⇒ flash *"…chưa có thay đổi nào được lưu. Các đích hợp lệ: […]"* và redirect, không field nào chạm DB. Trước đây bước 1 đã commit rồi bước 2 mới bị FSM từ chối, màn hình báo như thể chưa lưu.
  - Bắt riêng `IllegalStateException` (FSM reject ở bước 2 — nay chỉ còn khi trạng thái đổi giữa hai request; thông điệp nói rõ *"Thông tin chuyến ĐÃ được lưu, nhưng không đổi được trạng thái"*) và `Exception` chung, redirect lại form edit với flash error.
- **`TripService.updateManualTrip()`:** `validateTripInput()` (lỗi #28 — cùng luật với form Tạo: giờ bắt buộc, giờ đến sau hẳn giờ đi, `totalSeats ≥ 1` và `≥ ticketsSold` đếm dưới khoá dòng, giá khác null và `≥ 0`; **không** chặn giờ đi đã qua — chuyến đang bán bị trễ vẫn phải đổi được xe), gọi `validateBusForTrip`/`validateStaffForTrip` (loại trừ chính trip này khỏi check trùng lịch), save — **không đổi status**.
- **Chuyến bị ràng buộc (lỗi #37, #38, ruling 2026-12-18):** chuyến **đã có vé** (mỗi dòng `Booking` ghi tuyến và khung giờ lúc khách mua) hoặc là **một lượt của vòng dự báo** giữ nguyên tuyến, giờ đi, giờ đến — kể cả dời vài phút trong cùng khung. Giá và số ghế vẫn sửa được (ghế ≥ vé).
  - Lượt của vòng **chờ duyệt** khoá thêm xe, tài xế, phụ xe, tài xế phụ (máy chọn và kiểm cho cả vòng; muốn kíp khác thì Xóa cả vòng để job lập lại) và trạng thái (duyệt, từ chối cả vòng ở màn chờ phê duyệt).
  - Lượt của vòng **đã duyệt** đổi xe, kíp được; lưu xong thì hộp nhắc bên dưới hỏi có đổi lượt kia cho giống không (2026-12-23, thay lời cảnh báo cũ). Xuất phát, Hoàn thành từng lượt; không hủy riêng một lượt ở form Sửa.
  - Lớp hỏi: `TripService.routeTimeLockReason()`, `crewLockReason()`, `loopStatusRefusalReason()` — form hiện ô bị khoá ở dạng chỉ đọc (ô ẩn gửi giá trị cũ) kèm lý do, và select trạng thái bỏ đích bị cấm. Lớp chặn: `updateManualTrip(trip, before)` đếm vé dưới khoá dòng rồi so với `before`, ném `IllegalArgumentException` *"… Chưa có thay đổi nào được lưu."* **trước** khi ghi; `updateTrip()` kiểm `loopStatusRefusalReason()` trước bước 1 như các pre-check khác (lỗi #24).

- **Chuyến sau thiếu xe, thiếu người — `TripFollowUpService` (chủ dự án chốt 2026-12-23):** đổi xe hay đổi người ở một chuyến thì chiếc xe, người cũ không tới bến xa nữa, mà chuyến kế của họ từ bến đó vẫn ghi họ. Lưu xong, `updateTrip()` gọi `after(tripId, before)` và đưa các dòng (`TripFollowUpDto`) vào flash `followUps`; `trip-list.html` hiện mỗi dòng một hộp với **"Đổi ngay"** và **"Để sau"**.
  - **Xe và từng người xét riêng**, mỗi thứ một dòng, có thể chỉ vào hai chuyến khác nhau (tài xế Đà Lạt về hôm sau bằng xe khác). Lượt của vòng dự báo **đã duyệt** thì một dòng cho cả lượt kia (`Kind.LOOP`): đổi cho cùng xe, cùng kíp.
  - **Tìm chuyến nào:** chuyến kế của chính xe, người vừa bị thay, nếu theo lịch họ không ở bến đi của nó (`busStationAt` / `personStationAt`). Không có thì chuyến sớm nhất rời bến đến trong `LoopEconomics.COMPANION_SEARCH_DAYS` (2) ngày đang thiếu xe / thiếu người — nhờ vậy đổi A → B rồi B → C vẫn thấy chuyến về còn ghi A. Hai người chỉ đổi vai cho nhau, hay chỉ sửa giá, số ghế thì không hỏi.
  - **"Đổi ngay" được hay không (`refusal`):** các cổng của form Sửa (`TripService.saveRefusal`), rồi phần chặt hơn vì là máy đề xuất (QĐ-23): vị trí hai phía của chuỗi, và với xe là bảo trì của **cả khối hai chuyến** — km cộng cả hai, ngày bảo trì rơi vào lúc xe chờ ở bến xa cũng tính (`busFollowRefusal`, `personFollowRefusal`). Không được thì hiện lý do và nút "Chọn xe khác" / "Chọn người khác" mở lại form Sửa của chuyến vừa lưu.
  - `POST /trips/follow-up` → `apply(token)`: hỏi lại từ đầu, rồi lưu qua đúng `updateManualTrip(trip, before)`. Đổi xe: giữ kíp, giờ, giá; số ghế theo xe mới. Đổi người: người mới nhận đúng vai của người cũ trên chuyến đó. Không còn hợp lệ thì chuyến đó giữ nguyên.
  - Chỉ nhắc: không chặn lưu, không tự đổi, không thêm bảng. "Để sau" không ghi gì; chuyến đó mang nhãn **"⚠ Xe / Người không ở bến đi"** ở danh sách (`misplaced`, tính lại mỗi lần mở trang) tới khi được sửa.

### 6.5. Hủy chuyến (`cancelTrip`)
- `POST /trips/cancel/{id}`: gọi `tripService.cancelTripOrLoop(id)` (lỗi #37). Chuyến ngoài vòng dự báo → `updateTripStatus(id, CANCELLED)` như trước — đi qua FSM, và từ Phase 9 (ĐV-3) chuyến đang bán đã có vé bị từ chối (đếm vé dưới khoá). Bắt `IllegalStateException` riêng cho lỗi transition không hợp lệ (VD COMPLETED→CANCELLED).
- **Lượt của vòng dự báo hủy theo cả vòng:** vòng chờ duyệt → `rejectTrip()` (mọi lượt `CANCELLED`, khung không được đề xuất lại); vòng đã duyệt → kiểm mọi lượt chưa hủy dưới khoá rồi mới hủy, một giao dịch — một lượt bị từ chối (có vé, đã xuất phát) thì không lượt nào đổi. Câu báo liệt kê các lượt vừa hủy. Nút Hủy của Bảng điều hành (`DispatchController.changeStatus`) đi cùng lối này.
- Nút Hủy ở danh sách chuyến và Bảng điều hành chỉ hiện khi `cancelTripOrLoopRefusalReason(trip) == null`; hộp xác nhận nói rõ khi thao tác chạm cả vòng.

### 6.6. Xóa chuyến (`deleteTrip`) — Soft delete có điều kiện
- Chính sách theo trạng thái nằm ở **`TripService.deleteRefusalReason(trip)`** (câu từ chối hoặc `null`; lỗi #23, 2026-09-19) — `deleteTrip()` ném `IllegalStateException` khi khác `null`, và danh sách chuyến hỏi cùng hàm để quyết định có mời nút Xóa không. Switch không có `default`: thêm `TripStatus` mới là vỡ biên dịch.
- `POST /trips/delete/{id}` → `tripService.deleteTripOrLoop(id)` (lỗi #37) → `deleteTrip()` cho từng chuyến:
  - `DEPARTED` → **chặn cứng**, không cho xóa.
  - `COMPLETED` → **chặn cứng**, giữ lịch sử báo cáo tài chính.
  - `ACTIVE` + đã bán vé (`ticketsSold > 0`) → **chặn**; từ Phase 9 (ĐV-3) cũng không hủy được — chuyến có vé thì phải chạy.
  - `ACTIVE` chưa bán vé nào → cho xóa.
  - `PENDING_APPROVAL`, `CANCELLED` → cho xóa không điều kiện.
  - Khi đủ điều kiện: `tripRepository.delete(trip)` → trigger `@SQLDelete` → `UPDATE trips SET is_deleted=true`.
  - **Lượt của vòng dự báo xoá theo cả vòng:** mọi lượt chưa hủy được kiểm dưới khoá rồi mới xoá, một giao dịch — một lượt bị từ chối thì không lượt nào bị xoá. Với vòng chờ duyệt đây là "rút" như job đêm làm: khung còn được đề xuất lại. Lượt đã `CANCELLED` xoá riêng như mọi chuyến đã hủy. Nút Xóa hiện theo `deleteTripOrLoopRefusalReason(trip) == null`.
  - Bắt riêng 3 loại lỗi ở Controller: `IllegalStateException` (vi phạm rule), `EntityNotFoundException` (không tìm thấy), `Exception` (lỗi hệ thống khác).

### 6.7. Validate dùng chung cho Create/Update/Approve (`validateBusForTrip`, `validateStaffForTrip`)

**`validateBusForTrip(bus, trip, excludeTripId)`:**
- Chặn nếu `bus.status == REPAIRING`.
- Chặn nếu `bus.status == TRAVELING` **mà không có chuyến `DEPARTED` nào của xe đó giải thích cờ** (lỗi #19, 2026-08-12 — cờ được tôn trọng chỉ khi nó lệch với lịch chuyến; khi có chuyến đang chạy giải thích thì luật cửa sổ thời gian bên dưới quyết định).
- Chặn nếu `trip.totalSeats > bus.busType.capacity` — số ghế mở bán không được vượt sức chứa thật của xe (lỗi #22, 2026-09-19); bán ít hơn vẫn hợp lệ; xe chưa gán loại thì bỏ qua. Đây là chỗ **duy nhất** giữ luật này nên nó phủ cả Create/Update/Approve/Confirm lẫn cổng dry-run của Recommendation.
- Tính cửa sổ bận `[departure - BUS_PREP_BUFFER_HOURS(1h), arrival + 1h]`, gọi `isBusBusy()` (kiểm tra overlap với các trip khác có status `ACTIVE/DEPARTED/PENDING_APPROVAL`, exclude chính trip này nếu update) → chặn nếu bận.
- Chặn nếu xe **đã quá hạn** bảo trì (`needsMaintenance()`), và chặn nếu quãng đường chuyến này đẩy xe vào vùng **sắp đến hạn** (`isNearMaintenance(route.distanceKm)`, ≥ 90 % ngưỡng). *(Đính chính 2026-09-19: câu cũ ở đây — "không chặn, chỉ trả về warning" — mô tả hành vi đã bị thay từ trước Phase 0; kênh `warning` vẫn tồn tại trong chữ ký nhưng hiện luôn `null`, xem javadoc của method.)*

**`validateStaffForTrip(trip, excludeTripId)`:**
1. Tính `durationHours`, suy ra `requiredDrivers = ceil(durationHours / 8.0)` (tối thiểu 1).
2. Bắt buộc phải có `driver` (tài xế chính) — nếu null → throw.
3. Tổng số tài xế đã gán (`driver` + `coDrivers`) phải ≥ `requiredDrivers`, nếu không → throw.
4. Nếu `durationHours > 8.0` và `assistant == null` → throw ("chuyến >8h bắt buộc phải có phụ xe").
5. Check trùng lặp nhân sự: coDriver không được trùng driver chính, không trùng nhau, assistant không được trùng driver chính hoặc trùng coDriver nào.
6. Với mỗi người (driver chính, từng coDriver, assistant): check `isLicenseValid(ngày khởi hành)` — bằng lái phải còn hiệu lực VÀO NGÀY KHỞI HÀNH, không phải hôm nay (áp cho CẢ driver chính, từng coDriver VÀ phụ xe — phụ xe cũng là Driver nên cũng bắt buộc còn bằng), check không bận trong cửa sổ `[departure - 30p, arrival + 30p]` qua `isDriverBusyInWindow()` (gồm cả vai trò driver chính, coDriver, assistant ở các trip khác có status `PENDING_APPROVAL/ACTIVE/DEPARTED`).
7. Với driver chính và mỗi coDriver: tính `effectiveHours = min(durationHours / assignedDriversCount, 8.0)`, cộng với giờ đã lái trong ngày (`getDrivingHoursForDate`) — nếu tổng > 8.0 → throw.
   - **Lưu ý nghiệp vụ đã biết:** assistant (phụ xe) **không** bị áp ràng buộc giờ lái 8h/ngày trong `validateStaffForTrip` (đúng vì phụ xe không trực tiếp lái) nhưng **không nhất quán** với `findBestAvailableDriver()` (máy tự phân công) — hàm này áp dụng cùng filter giờ-lái cho cả vai trò driver và assistant, có thể loại nhầm một tài xế đủ điều kiện làm phụ xe.

### 6.8. Ngày nghỉ trong tháng — LD-13 (2026-12-25, lỗi #49)

Đề cương I.2.b: không gán người *"chưa nghỉ đủ 2 ngày/tháng"*; I.3.b: Dashboard hiện ai đủ, ai chưa đủ.

- **`domain/RestDayRule`** — nơi duy nhất biết cách đếm, hàm thuần. Ngày nghỉ = ngày dương lịch không có chuyến nào chạm vào, ở mọi vai (lái chính, lái phụ, phụ xe). Tới nơi đúng 00:00 thì hôm sau vẫn trọn ngày nghỉ. Các ngày chờ ở bến xa giữa hai lượt của một vòng là ngày làm. Ngày chưa xếp lịch là ngày nghỉ.
- **Luật cứng, như trần 8 giờ/ngày:** máy không chọn (`findBestAvailableDriver`, `personForBlock`), bốn ô chọn không mời (`RestLedger`), cổng `validateStaffForTrip` từ chối (`requireRestDays`, mọi vai).
- **Chỉ hỏi khi chuyến lấy đi một ngày nghỉ.** Chuyến thứ hai trong ngày đã có việc thì được. Sửa giá một chuyến mà giữ người và giữ ngày thì được, kể cả khi tháng đó đã thiếu từ trước khi có luật (`EditBaseline.peopleKeepingTheirDays`).
- **Xoay vòng:** bằng giờ lái trong ngày thì người đã làm ít ngày hơn trong tháng được chọn. Chỉ chặn mà không xoay vòng thì nhóm đứng đầu danh sách làm liền 29 ngày rồi nghỉ cùng lúc, mấy ngày cuối tháng không còn ai. Vai phụ xe thì ưu tiên người hôm đó đã có việc, để không lấy mất ngày nghỉ của người khác.
- **Dữ liệu:** context và ô chọn nạp ca làm cả đội một lần (`findCrewShifts`, `findCoDriverShifts`); cổng chỉ hỏi người trên chuyến.
- **`RestDayService`:** `overview` (bảng ở Dashboard và màn Lịch thường lệ) và `shareRestDays` (nút "Chia lại ngày nghỉ", mục 20.4c).
- **Test:** `RestDayRuleTest` (6), `TripServiceRestDayTest` (9), `RestDayServiceTest` (8), `RegularTimetableServiceTest.aWholeMonthIsStaffed_andTheRestDaysRotate`.

---

## 7. Module: Chuyến tăng cường tự động (Extra Trip Recommendation System) — trong `TripService`

### 7.1. Scheduled Job
- `scanAndSuggestExtraTrips()` — `@Scheduled(fixedRate = 10_000)` (chạy mỗi 10 giây), `@Transactional` (bắt buộc để giữ session Hibernate mở qua self-invocation `createExtraTrip()`).
- Lấy tất cả trip `ACTIVE` (kèm route, qua `findByStatusWithRoute`), với mỗi trip: nếu `isHotTrip(trip)` và `!hasAlreadySuggested(trip)` → `createExtraTrip(trip)`.

### 7.2. `isHotTrip(trip)` — 3 cổng thời gian (time-based gates) cộng với cổng occupancy gốc
1. **Occupancy gate (gốc):** `occupancyRate > 0.9` (90%), nếu không → false.
2. **Gate "đã khởi hành":** nếu `departureTime` null hoặc đã qua hiện tại → false (trip đã chạy, không tăng cường nữa).
3. **Gate "đủ thời gian bán vé":** `hoursUntilDeparture >= MIN_HOURS_BEFORE_DEPARTURE (72h)`, nếu ít hơn → false (không kịp mở bán vé mới có ý nghĩa).
4. **Gate "sale velocity" (chống spike ảo)**: nếu `occupancyRate < INSTANT_HOT_THRESHOLD (0.95)` thì yêu cầu `hoursOnSale >= MIN_SALE_OPEN_HOURS (48h)` mới được coi là hot; nếu occupancy ≥ 95% thì **bỏ qua** điều kiện này (fast-fill bypass — full ngay tức thì vẫn được tăng cường dù mới mở bán).

### 7.3. `hasAlreadySuggested(originalTrip)`
- Chặn tạo trùng nếu original trip đã có extra trip ở status `PENDING_APPROVAL`, `ACTIVE`, `DEPARTED`, hoặc `COMPLETED`.
- `CANCELLED` **không** nằm trong blocking list → cho phép máy đề xuất lại nếu extra trip cũ bị hủy (xe hỏng, tài xế ốm, v.v.).

### 7.4. `createExtraTrip(trip)`
- Departure mới = departure gốc + 30 phút.
- Arrival mới = departure mới + `route.estimatedDuration` (phút; fallback 240 phút nếu null).
- Trip mới: copy `route`, `price` từ gốc; `status = PENDING_APPROVAL`; `isExtraTrip = true`; `originalTrip` = trip gốc. `totalSeats` chỉ **tạm** chép từ gốc.
- Gọi `assignExtra(extraTrip, ctx)` (mục 7.4b, LD-12; trước 2026-12-25 là `autoAssignResources(extraTrip)`) — nếu thành công gán bus/driver/assistant/coDrivers vào trip mới **và đặt `totalSeats` = sức chứa của xe được gán** (`busType.capacity`; lỗi #22, 2026-09-19 — trước đây chép nguyên số ghế của chuyến gốc, vốn là số Admin gõ tay, nên đã sinh chuyến bán 40 ghế trên xe 22 chỗ); nếu fail, log lý do, giữ số ghế của gốc làm chỗ trống (`approveTrip()` đặt lại theo sức chứa xe Admin chọn — mục #26, 2026-09-24), **vẫn save trip** (ở trạng thái `PENDING_APPROVAL` không có resource — chờ Admin xử lý thủ công qua `AdminTripController`).

### 7.4b. Cả vòng đi và về — LD-12 (2026-12-25, lỗi #48), cuối lớp `TripService`
- `buildScanContext(slots)`: nạp lịch của cả đội **một lần cho mỗi lượt quét**, chỉ khi có khung cần chuyến thêm. Chuyến vừa lưu có xe thì được giữ chỗ (`ctx.reserve`), nên khung sau không chọn trùng.
- `assignExtra(extra, ctx)`: tuyến có đúng một tuyến chiều ngược và mỗi lượt ≤ 8 giờ → `LoopChooser.choose(...)` chọn một xe, một tài xế cho cả vòng, rồi mỗi lượt qua cổng dry-run (`LoopChooser.gate`). Không xếp được → chuyến không có xe. Vòng một lượt (xe đứng sẵn ở bến xa) và các tuyến còn lại → `autoAssignResources` (mục 7.5).
- `saveExtra(extra, result, ctx)`: lưu chuyến thêm; có lượt đi kèm thì lưu nó (`PENDING_APPROVAL`, tăng cường, gốc và giá theo chuyến chính của khung chiều ngược), nối hai lượt bằng `forecastLoopId` = id chuyến thêm và đánh dấu `loopByScan = true`.
- `cancelExpiredPending(tripId)`: job đêm gọi cho chuyến chờ duyệt đã qua giờ; vòng của job 10 giây thì hủy cả vòng.
- `LoopChooser` (package-private): `choose`, `gate`, `candidate`, `homeStations` — tách nguyên từ `RecommendationService`, nay màn Đề xuất, job đêm và job 10 giây dùng chung. Không có luật riêng: xe, tài xế vẫn do `TripService.selectLoop` / `selectBestAvailable…` chọn.
- `Trip.isScanLoop()`, `Trip.getLoopLabel()`: "vòng theo vé bán #id" hoặc "vòng dự báo #id".

### 7.5. `autoAssignResources(trip, ctx)` — Thuật toán phân công trung tâm
*(Tham số `ctx` thêm ở CT6, 2026-11-19: `null` thì mọi phép kiểm hỏi DB; job 10 giây truyền `null` tới LD-12, từ đó truyền context của lượt quét; lịch thường lệ (§20) truyền context lập lịch, qua `TripService.assignRegularTrip`.)*
1. Tính `tripDurationHours`.
2. `findBestAvailableBus()` — fail nếu null.
3. `requiredDrivers = ceil(tripDurationHours / 8.0)`, tối thiểu 1.
4. Tìm driver chính qua `findBestAvailableDriver()` — fail nếu null.
5. Lặp tìm thêm `requiredDrivers - 1` coDriver — fail nếu không đủ.
6. Tìm `assistant` (cùng hàm `findBestAvailableDriver`, loại trừ những người đã gán) — nếu null và `tripDurationHours > 8.0` → fail (phụ xe bắt buộc cho chuyến dài); nếu ≤8h thì assistant tùy chọn (null vẫn coi là success).
7. Trả `AutoAssignResult.success(bus, driver, assistant, coDrivers)` hoặc `.failure(reason)`.

### 7.6. `findBestAvailableBus(trip, departure, arrival)`
- Lấy candidate: mọi xe `READY`; xếp **xe đúng `route.suitableBusType` trước**, rồi theo `kmSinceLastMaintenance` — comparator `preferredTypeThenLeastWorn()`, dùng chung với dropdown Duyệt/Sửa. Hết xe đúng loại thì chọn xe loại khác, không trả null. *(Chủ dự án chốt 2026-09-24, mục #26. Câu dưới đây là trạng thái trước đó, giữ để thấy lịch sử:)* ~~nếu route có `suitableBusType` thì lọc theo đúng loại + `READY`; ngược lại lấy tất cả `READY`.~~ *(Ghi chú cũ, hết hiệu lực từ 2026-09-24 — Cố ý giữ sau Group C(a), 2026-09-23: loại xe là **gợi ý** — validator không kiểm, dropdown Duyệt/Sửa/Tạo mời mọi loại và xếp đúng loại lên đầu — nhưng đường tự động không có người xem lại lựa chọn lúc chọn nên áp gợi ý như bộ lọc; mời hẹp hơn validator là được phép.)*
- Cửa sổ bận mở rộng `±BUS_PREP_BUFFER_HOURS (1h)`.
- Lọc cứng: xe **không** bận trong cửa sổ, **chưa** `needsMaintenance()`, và **sau chuyến này vẫn chưa** `isNearMaintenance(quãng đường)`; trong số còn lại chọn theo `preferredTypeThenLeastWorn` (đúng loại trước, rồi `kmSinceLastMaintenance` nhỏ nhất). **Từ CT7d (2026-11-23)** hai bộ lọc bảo trì và thứ tự thay bằng luật bảo trì của máy (mục "BẢO TRÌ TRONG LỊCH" cuối `TripService`): không chạm ngày bảo trì dự kiến (R1); km = km tính từ lần bảo trì (0 sau ngày dự kiến, R2) + km mọi chuyến chưa xong của xe cùng phía ngày đó (R3, `kmTowardMaintenance`; context → `ctx.committedKm`, `ctx == null` → `TripRepository.sumCommittedKmOfBus`) + quãng đường chuyến + **quãng về** nếu chuyến kết thúc xa bến nhà (R4, `homewardKm`), phải dưới 90%; thứ tự đúng loại trước rồi km đó ít nhất (R5, `machineOrder`). Áp cho job 10 giây, màn Đề xuất và lịch thường lệ.
- **Vị trí (QĐ-23, CT5b, 2026-11-17), lọc cứng:** xe phải **vừa chuỗi** (`busFits` → `LocationRule.fits`, `TripService.java:327`): lúc khởi hành nó đứng ở bến đi của tuyến (bến cuối của chuyến gần nhất chưa huỷ, hoặc bến nhà), và chuyến kế tiếp đã nhận của nó, nếu có, xuất phát từ bến đến. Áp ở cả bản hỏi DB lẫn bản `AvailabilityContext` (màn Đề xuất); context nạp sẵn lượt gần nhất **trước** và lượt sớm nhất **sau** khoảng đã nạp cho từng xe. Tuyến chưa có bến thì không lọc.
- Dropdown chọn xe thủ công (Duyệt, Sửa, Tạo) **không** lọc theo vị trí: xe vừa chuỗi lên đầu, xe khác kèm ghi chú (`busLocationNotes`); validator không kiểm vị trí (CM-5 cách B).
- **Context lập lịch (CT6, CM-21, 2026-11-19), chỉ lịch thường lệ dùng** (`TripService.buildTimetableContext`): ứng viên là xe validator nhận theo trạng thái — `READY`, hoặc `TRAVELING` có chuyến `DEPARTED` giải thích (lỗi #19, `travelingFlagExplained`, dùng chung với `validateBusForTrip`) — thay cho "xe `READY` lúc này" (`TripService.java:318`); và luật sát bảo trì cộng thêm km mọi chuyến chưa xong của xe (`ctx.committedKm`, `:328-329`). Context thường (màn Đề xuất) và `ctx == null` (job) không có hai thứ này: hành vi không đổi. *(Từ CT7d: km đã cam kết nạp cho MỌI context — `buildAvailabilityContext` → `withCommittedKm` — và job hỏi DB; chỉ danh sách xe còn là riêng của context lập lịch.)*
- **Không có fallback bảo trì:** không xe nào qua ba bộ lọc thì trả `null` (`TripService.java:326-331`, kiểm 2026-10-23). ~~Fallback: nếu không có xe nào thỏa ngưỡng bảo trì, vẫn chọn xe ít km nhất trong số xe không bận, kèm log cảnh báo "SÁT/QUÁ NGƯỠNG BẢO TRÌ".~~ — câu cũ này lệch code; comment trong `validateBusForTrip()` (`TripService.java:1277`) vẫn còn nhắc "fallback cuối cùng" đó.

### 7.7. `findBestAvailableDriver(departure, arrival, tripDurationHours, totalDriversCount, excludeDrivers)`
- Cửa sổ bận: `±MIN_REST_BETWEEN_TRIPS_MINUTES (30 phút)`.
- `effectiveHours = min(tripDurationHours / totalDriversCount, 8.0)`.
- Filter: `isActive = true`, không thuộc `excludeDrivers`, `isLicenseValid(departure.toLocalDate())`, `getDrivingHoursForDate(d, departure) + effectiveHours <= 8.0`, không bận trong cửa sổ (cả vai trò driver chính và assistant ở chuyến khác), còn đủ ngày nghỉ trong tháng (LD-13, mục 6.8), và **vừa chuỗi vị trí** (CT5b, `personFits`, `TripService.java:499`) — cùng luật hai phía như xe ở §7.6. Vị trí của một người tính theo chuyến muộn nhất ở **mọi vai** trên xe. DB được hỏi riêng từng vai (tài xế, phụ xe, tài xế phụ) rồi lấy chuyến muộn nhất, vì một câu `OR` gộp ba vai quét cả bảng `trips` (0,46 s một lần trên DB thật).
- Ưu tiên 1: bằng lái còn hạn > 7 ngày tính từ ngày khởi hành, chọn người có giờ lái trong ngày thấp nhất, bằng nhau thì người đã làm ít ngày hơn trong tháng (LD-13).
- Fallback: nếu không ai thỏa "còn hạn >7 ngày", chọn người giờ lái thấp nhất trong số còn lại (bằng lái sắp hết hạn nhưng vẫn hợp lệ), kèm log cảnh báo.
- **Áp dụng chung cho cả vai trò driver chính, coDriver, và assistant** — đây là nguồn của vấn đề "phụ xe bị áp sai ràng buộc giờ lái" đã ghi nhận ở mục 6.7.

### 7.8. `getDrivingHoursForDate(driver, date, excludeTripId)`
- Lấy tất cả trip của driver trong ngày (vai trò driver chính, coDriver, hoặc assistant) ở status `PENDING_APPROVAL/ACTIVE/DEPARTED/COMPLETED`. Từ lỗi #35 (2026-11-17), mỗi vai là một câu riêng (`findTripsForDriverOnDate`, `findTripsForCoDriverOnDate`, `findTripsForAssistantOnDate`), và `TripService.tripsOfPersonOnDate` hợp lại, mỗi chuyến một lần. Câu gộp cũ quét cả bảng `trips`, và với tài xế phụ còn nạp `coDrivers` thiếu: lỗi #36, chuyến 12 giờ ba người lái bị tính 6 giờ thay vì 4.
- Nếu driver đóng vai **assistant** ở 1 trip nào đó trong ngày → giờ lái từ trip đó tính = 0.0 (phụ xe không lái).
- Nếu đóng vai driver chính hoặc coDriver → tính `durationHours / totalDriversOfThatTrip` (chia đều), cap tối đa 8.0/trip, cộng dồn.
- Cộng thêm `driver.totalDrivingHours24h` (baseline mock-seed) **chỉ khi** `date` là **hôm nay** — đây là design có chủ đích, ghi rõ trong code: field này là dữ liệu giả lập cho demo (từ 2026-12-26 để 0 cho mọi người, xem `data_cleanup/a4_data_cleanup.md`), dự kiến sẽ được thay bằng API cập nhật real-time từ thiết bị GPS/IoT trong tương lai.

### 7.9. `isDriverBusyInWindow(driver, windowStart, windowEnd, excludeTripId)`
- True nếu driver bận trong cửa sổ ở **bất kỳ vai nào**: driver chính (`existsOverlappingTripForDriver`), coDriver (`existsOverlappingTripForCoDriver`), hoặc assistant (`existsOverlappingTripForAssistant`). Mỗi vai một câu từ lỗi #35 (2026-11-17); trước đó driver chính và coDriver nằm chung một câu `OR`, quét cả bảng `trips`.
- Các dropdown xếp người theo giờ lái trong ngày bằng khoá `drivingHoursKey`, nhớ giờ của từng người trong một lần sắp xếp. Trước lỗi #35, mỗi lần so sánh lại hỏi DB.

---

## 8. Module: Phê duyệt chuyến tăng cường (Admin Approval Flow) — `AdminTripController` (`/admin/trips`)

### 8.1. Danh sách chờ duyệt
- `GET /pending`: liệt kê trip `PENDING_APPROVAL` (qua `tripService.getPendingTrips()`), tính số lượng đã được máy phân công đầy đủ (`bus != null && driver != null`) vs cần xử lý thủ công.

### 8.2. Xem chi tiết / chọn mode duyệt
- `GET /approve/{id}`: load trip, xác định `isAutoAssigned` (bus & driver đều có). Nếu **chưa** auto-assigned → load `availableBuses`/`availableDrivers` (đã lọc rảnh, hợp lệ) để Admin chọn thủ công.

### 8.3. Xác nhận 1-click (máy đã gán đầy đủ)
- `POST /confirm` (`tripId`) → `tripService.confirmAutoAssignedTrip(tripId)`:
  - Throw nếu thiếu `bus` hoặc thiếu `driver`.
  - Re-validate toàn bộ (`validateBusForTrip`, `validateStaffForTrip`) — đảm bảo tình trạng vẫn hợp lệ tại thời điểm duyệt (có thể đã thay đổi từ lúc máy gán tới lúc Admin click).
  - `changeStatusToActive()` + save.

### 8.4. Phê duyệt thủ công (máy không tự gán được)
- `POST /approve` (`tripId, busId, driverId, assistantId?, coDriverIds?`) → `tripService.approveTrip(...)`:
  - Resolve bus/driver/assistant/coDrivers theo ID Admin chọn.
  - **Đặt `totalSeats` = sức chứa xe được chọn** (mục #26, 2026-09-24 — cùng luật với đường tự động; số ghế đang lưu chỉ là chỗ trống chép từ chuyến gốc). Xe chưa gán loại: giữ số cũ. Xe nhỏ hơn số vé đã bán: từ chối.
  - `validateBusForTrip` + `validateStaffForTrip`.
  - `changeStatusToActive()` + save.
  - Bắt riêng `IllegalArgumentException` (lỗi vi phạm ràng buộc nghiệp vụ, hiển thị rõ cho Admin) và `Exception` chung.

### 8.5. Từ chối chuyến tăng cường
- `POST /reject/{id}` → `tripService.rejectTrip(id)` → `requirePendingApproval(trip, "từ chối")` → `updateTripStatus(id, CANCELLED)` (đi qua FSM: `PENDING_APPROVAL → CANCELLED`) → `cancelLoopPartners` (lượt của vòng dự báo: hủy cả vòng, CM-27).
- **Chỉ chuyến `PENDING_APPROVAL` (lỗi #41, sửa 2026-12-22):** cùng chốt với hai lối duyệt (#20). FSM còn cho `ACTIVE → CANCELLED`, nên trước bản sửa một tab cũ hay nút Back "từ chối" được một lượt của vòng ĐÃ duyệt: lượt đó hủy, lượt kia vẫn bán, câu báo nói cả vòng đã hủy. Chuyến đã mở bán muốn dừng thì Hủy ở danh sách chuyến hay Bảng điều hành (`cancelTripOrLoop`, cả vòng — #37).

---

## 9. Các hàm Query hỗ trợ Form (`TripService` — "QUERY METHODS")

| Method | Mục đích | Khác biệt |
|---|---|---|
| `getAvailableBusesForTrip(tripId)` | Lấy xe rảnh cho 1 trip **đã tồn tại** (dùng departure/arrival của chính trip đó) | Cần `tripId` có trước, loại trừ chính trip này khi check bận. **Mời mọi loại xe**, xe đúng `route.suitableBusType` xếp đầu rồi mới theo km (Group C(a), 2026-09-23 — loại xe là gợi ý; trước đó lọc cứng theo loại). Bỏ xe ít chỗ hơn số vé đã bán (lỗi #47, 2026-12-23) |
| `drivingHoursOnDepartureDay(trip, people)` | Giờ lái đã xếp của từng người trong ngày khởi hành của chuyến, cho màn Duyệt (lỗi #44, 2026-12-23) | Luật giờ là `sumDrivingHours`; lịch của ngày nạp bằng một câu SQL |
| `getAvailableDriversForTrip(tripId)` | Tương tự, cho driver | Cùng cơ chế loại trừ. Màn Phê Duyệt và form Sửa (ô Tài xế chính, Tài xế phụ — 🟣#3, 2026-12-18) |
| `getAvailableBusesForTimeRange(departure, arrival)` | Lấy xe rảnh theo khung giờ tự do (chưa có trip) | Không nhận tuyến: chỉ loại xe đã ở vùng cảnh báo bảo trì tại giờ đi. Không lọc theo loại xe (loại là gợi ý — Group C(a)) |
| `getAvailableBusesForTimeRange(departure, arrival, route)` | Bản cho Wizard tạo trip qua REST API (CT5b) | Trừ thêm xe mà km của tuyến đẩy vào vùng cảnh báo bảo trì — đúng luật `validateBusForTrip()` (lỗi #30, 2026-12-18) — rồi xe vừa chuỗi vị trí lên đầu. `route == null` → 0 km |
| `getAvailableDriversForTimeRange(departure, arrival)` | Tương tự cho driver | Dùng cho REST API `/api/admin/trips/available-resources`; CHỈ cho vai trò cầm lái (tài xế chính + tài xế phụ) |
| `getAvailableAssistantsForTrip(tripId)` | Lấy **phụ xe** khả dụng cho 1 trip đã tồn tại | Màn Phê Duyệt và form Sửa (ô Phụ xe — 🟣#3, 2026-12-18). **Không** áp trần 8h |
| `getAvailableAssistantsForTimeRange(departure, arrival)` | Lấy **phụ xe** khả dụng theo khung giờ tự do | Form TẠO chuyến qua REST API. **Không** áp trần 8h (lỗi #13) |

Bốn hàm cho vai trò **cầm lái** áp cùng bộ điều kiện cốt lõi: `isActive`, `isLicenseValid(ngày khởi hành)`, giờ lái trong ngày + effective hours ≤ 8h, không bận trong cửa sổ nghỉ tối thiểu.

Hai hàm `...Assistants...` áp **ba** điều kiện đầu trừ trần 8h — đúng bằng những gì `validateStaffForTrip()` kiểm cho vai trò phụ xe, vì phụ xe không cầm lái (quy ước "phụ xe = 0h" trong `sumDrivingHours()`). Hệ quả: tập phụ xe luôn là **siêu tập** của tập tài xế với cùng tham số, nên quy tắc một chiều của §8 (*dropdown không được mời người validator sẽ từ chối*) vẫn được giữ. Hai hàm này khác nhau ở hai điểm thuần cơ học, ghi rõ trong javadoc của hàm thứ hai: `excludeTripId` (`tripId` vs `null`) và cách nạp (`findAll()` vs `findAllWithUser()`, tránh N+1 khi dựng JSON).

---

## 10. Repository Layer — Query đáng chú ý

- **`TripRepository`**: nhiều query JOIN FETCH tránh N+1 (`findForTripList`, `findByStatusWithDetails`, `findByIdWithDetails`; `findAllWithDetails` đã xoá 2026-10-21 — QĐ-12); các query kiểm tra trùng lịch theo từng vai trò riêng (`existsOverlappingTripForDriver`, `existsOverlappingTripForAssistant`, `existsOverlappingTripForBus`); `findTripsForDriverOnDate` dùng để tính giờ lái/ngày; `existsByOriginalTripAndStatusIn` cho `hasAlreadySuggested`; `existsByBusId`/`existsByBusIdAndStatusIn` cho ràng buộc xóa/sửa bus.
- **Dead code đã ghi nhận:** `countBusyTripsAnyRole` và `findAllTripsByDriverOnDate` là một cặp query khác (dùng `Long driverId` thay vì `Driver` entity) **được định nghĩa nhưng không được gọi ở đâu trong TripService** — trùng lặp logic với cặp `existsOverlappingTripForDriver`/`findTripsForDriverOnDate` đang dùng thật.
- **`BusRepository`**: `findByStatus`, `findAllWithBusType` (JOIN FETCH busType). *(`findByStatusAndBusType` đã xoá 2026-09-24 — nơi gọi cuối cùng là bộ lọc cứng của máy, mục #26.)*
- **`DriverRepository`**: `findAllWithUser` (JOIN FETCH user).
- **`RouteStationRepository`**: `findByRouteIdOrderByStopOrderAsc`.
- **`StationRepository`**: `findByStationNameContainingIgnoreCase`.
- **Bổ sung cho Dashboard & Analytics (đọc-only, xem mục 14):**
  - `BusRepository.countByStatus(BusStatus)`.
  - `DriverRepository.countByIsActive(Boolean)`, `findAverageExperienceYears()`, `countActiveDriversWithLicenseExpiringBetween(from, to)`.
  - `TripRepository.countAiSuggestionsByStatus()`, `findSeatsAndSoldByStatus(status)`, `sumTicketsSoldAndRevenueByStatuses(statuses)`, `aggregateByRoute(statuses)`, `findDistinctRouteIdsWithTrips()`.
  - **Lưu ý kỹ thuật đã gặp thực tế khi triển khai:** khai báo 1 query aggregate đa cột (`SUM`, không `GROUP BY`) trả về `Object[]` trực tiếp bị Spring Data hiểu nhầm thành "ép cả result list thành mảng" thay vì "1 dòng kết quả duy nhất" → `ClassCastException` lúc runtime. Lỗi này **không** bị compile hay context-load test bắt được, chỉ lộ ra khi gọi qua HTTP thật. Đã sửa `sumTicketsSoldAndRevenueByStatuses` sang `List<Object[]>` + lấy phần tử đầu ở tầng service — đây là pattern chuẩn, không mơ hồ của Spring Data JPA cho loại query này.
- **Bổ sung cho Decision Support và bộ sinh dữ liệu (đọc-only trừ bộ sinh; đều là projection scalar, không nạp entity — Hidden Cost #4):**
  - `TripRepository.findDemandHistoryByStatus(status)` — (tuyến, giờ khởi hành, vé, ghế) cho Dự báo nhu cầu (mục 16).
  - `TripRepository.findPriceHistoryByStatus(status)` — giá vé lịch sử cho Đề xuất và What-if (mục 18, 19).
  - `TripRepository.findScheduleForAvailability(statuses, spanStart, spanEnd)` — nạp lịch một lần cho `AvailabilityContext` (mục 18.7); JOIN FETCH xe, tài xế, phụ xe.
  - `TripRepository.findDepartureTimesByRouteIdsBetween(...)`, `findResourceUseBetween(...)` — bộ sinh lịch sử biết ngày nào đã sinh và xe, người nào chuyến có sẵn đang giữ (`setup_guide.md` §4.3).
  - `IncidentRepository.countIncidentsPerBusAndType(...)` — Đề xuất thay xe (mục 17).

---

## 11. Giao diện (Thymeleaf Templates) hiện có

| Template | Chức năng |
|---|---|
| `admin/dashboard.html` | Trang chủ admin: 3 thẻ số (tổng users, tổng xe, số chuyến chờ duyệt — thẻ này bấm vào mở `/admin/trips/pending`); 11 ô chức năng chính chia 3 nhóm (Danh mục, Vận hành, Hỗ trợ quyết định & báo cáo), mỗi ô ghi chức năng phụ nằm bên trong; nút "Tạo Người Dùng" trên thanh tiêu đề. Chức năng phụ mở từ header trang chính của nó (sắp lại 2026-12-03, không đổi URL nào) |
| `admin/bus/bus-list.html`, `admin/bus/bus-form.html` | CRUD xe |
| `admin/station/station-list.html`, `admin/station/station-form.html` | CRUD bến xe |
| `admin/route/route-list.html`, `admin/route/route-form.html` | CRUD tuyến: lộ trình nhiều điểm dừng, loại xe phù hợp, hướng dòng khách dịp lễ |
| `admin/driver/driver-list.html`, `admin/driver/driver-form.html` | CRUD tài xế (form gộp `User` + `Driver`) |
| `admin/incident/incident-list.html`, `admin/incident/incident-form.html` | Ghi nhận sự cố |
| `admin/dispatch-board.html` | Bảng điều phối: quá giờ / đang chạy / sắp khởi hành 48h |
| `admin/user-form.html` | Tạo user |
| `admin/trip-list.html` | Danh sách + filter trip theo status, cửa sổ 7/30/90 ngày cho chuyến đã kết thúc (mục 6.1); chuyến đang mở bán hiện 7 ngày tới, chọn được 30 ngày hay tất cả (LD-10) |
| `admin/trip-create-form.html` | Form tạo trip thủ công (wizard, có gọi REST API `available-resources`) |
| `admin/trip-edit-form.html` | Form sửa trip, hiển thị sẵn coDrivers đã lưu |
| `admin/pending-trips.html` | Danh sách trip chờ duyệt, phân loại auto-assigned vs cần thủ công |
| `admin/approve-form.html` | Form duyệt trip (2 mode: auto-confirm 1-click hoặc chọn thủ công) |
| `admin/suggestions.html` | Tồn tại trong templates nhưng **không controller nào trả về nó** (grep `"suggestions"` trong `src/main/java` không có kết quả, kiểm 2026-10-23) — template chết |
| `admin/dashboard-analytics.html` | Dashboard & Analytics (xem mục 14): dải KPI vận hành cố định + 6 tab Strategic Analytics (Fleet/Trips/Routes/Drivers/Demand/Chuyến tăng cường), 6 chart Chart.js; tab "Nhu cầu" (trước là "Lấp đầy", LD-8) có số chuyến đã bán quá 90% ghế và lối vào Dự báo, Đề xuất tăng cường, What-if |
| `admin/driver-recommendation.html` | Đề xuất tài xế (mục 15) |
| `admin/demand-forecast.html` | Dự báo nhu cầu (mục 16): bảng 45 ngày xem từng tuần, biểu đồ 90 ngày, hệ số lễ, tự chấm điểm (Chart.js) |
| `admin/vehicle-replacement.html` | Đề xuất thay xe (mục 17) |
| `admin/recommendation.html` | Đề xuất tăng cường (mục 18): mỗi chuyến thêm một thẻ |
| `admin/cost-parameters.html` | Tham số chi phí (nhiên liệu/km, lương/giờ) dùng cho mục 18, 19 |
| `admin/what-if.html` | Mô phỏng kịch bản (mục 19) |
| `hello.html` | Trang chủ mặc định (`/`) qua `helloController` |

---

## 12. Các điểm chưa nhất quán / cần lưu ý khi kiểm tra logic (tổng hợp từ code + comment tự ghi nhận trong repo)

> **Đã đối soát TỪNG mục của §12 với code ngày 2026-09-22** (grep + đọc source, không đọc docs — `git log -S` để định ngày từng claim). Kết quả: **4 mục sai** (1, 3, 6, 9), **1 mục là câu hỏi chưa ai trả lời** (5), **1 mục đúng nửa** (11); **4 mục đúng và vẫn mở** (2, 4, 7, 8); mục 10 đã gạch từ trước. Mỗi mục nay tự khai trạng thái, nên danh sách này **không phải backlog** — chỉ mục 2/4/7/8 là việc còn nợ.
>
> **Nguyên nhân gốc, ghi ra để không tái diễn:** tiêu đề §12 nói *"tổng hợp từ code"*, nhưng danh sách được mang nguyên từ một bản phân tích CŨ vào repo mà không đối soát lại với code lúc đó. Bằng chứng theo ngày: mục 3 được sửa ở `a06b73a` **2026-07-14 08:30**, mục 6 ở `a3b0e63` **2026-06-27**, còn file này vào repo ở `07af949` **2026-07-14 09:52** — tức mục 3 đã sai **1 giờ 21 phút** trước khi được commit, mục 6 sai trước **17 ngày**. Mục 1 thì chưa bao giờ đúng. Đây đúng khuôn mà THESIS_ROADMAP §9 gọi là loại lỗi đắt nhất của project ("một câu sai trong tài liệu"), và cùng hình dạng với đính chính `project_report.md` 🟣 #3. **Bài học:** một danh sách "điểm chưa nhất quán" phải được đối soát lại với code **tại thời điểm commit nó**, không phải tại thời điểm viết nó.

1. ~~**2 luồng tạo Bus song song:** `AdminBusController`→`BusService` (có validate) vs `AdminController`→`AdminService` (không validate gì).~~ — **SAI, và chưa bao giờ đúng.** Đã kiểm 2026-09-22: `AdminController` chỉ có 3 mapping (`GET /dashboard`, `GET /users/new`, `POST /users/save`) và `AdminService` chỉ có `createNewUser()` + `requireUsernameAvailable()` — không một dòng nào về `Bus`. Mọi lối ghi `buses`: `BusService:73/147/210` (giao diện), `DataInitializer:311` + `HistoricalDataBackfill:635` (seeder), `TripService:660/672` (FSM đồng bộ `BusStatus`). `AdminController` **có** inject `BusRepository` nhưng chỉ để `count()` cho thẻ dashboard (`:35`) — đó là Warn #4 (controller inject repository), **không phải** một luồng tạo xe thứ hai.
   *(§3 của chính file này đã đính chính đúng câu đó ngày 2026-08-05 khi rà lối ghi cho bản sửa #16 — nhưng bản sao thứ hai ở đây bị bỏ sót, nên hai mục của cùng một file nói ngược nhau suốt 48 ngày. Đã sửa 2026-09-22.)*
2. **Tạo trip thủ công luôn ACTIVE ngay**, bỏ qua `PENDING_APPROVAL`, không nhất quán với flow chuyến máy đề xuất. — **ĐÚNG, CÒN MỞ** (kiểm 2026-09-22: `AdminTripManagementController:177` set `TripStatus.ACTIVE` trước khi gọi `createManualTrip()`). Đây là Warn #2 trong `project_report.md`, đang chờ một quyết định của chủ dự án.
3. ~~**Ràng buộc giờ lái áp dụng sai cho vai trò Assistant** trong `findBestAvailableDriver()` (máy tự phân công) — phụ xe không lái nhưng vẫn bị tính giờ lái như tài xế khi đang được xét chọn.~~ — **ĐÃ SỬA ở `a06b73a` (2026-07-14), trước khi mục này vào repo.** `findBestAvailableDriver()` nhận `boolean isAssistantRole` (`TripService:443/455`) và bộ lọc trần 8h bị bỏ qua cho vai trò phụ xe: `.filter(d -> isAssistantRole || getDrivingHoursForDate(...) + effectiveHours <= 8.0)` (`:478`); `autoAssignResources()` truyền `true` đúng một lần, cho phụ xe (`:271-272`). Luật này khớp `validateStaffForTrip()` — nơi cũng không áp trần giờ cho phụ xe — nên toàn hệ thống chỉ có một định nghĩa.
   *(`project_report.md` 🟣 #1 đã ghi "✅ ĐÃ FIX" cho đúng bản sửa này. Hai register nói ngược nhau từ ngày đầu; đã đồng bộ 2026-09-22.)*
4. ~~**`Route.getSuitableBusType()`** docstring nói có "AI logic" theo khoảng cách nhưng thực tế chỉ trả field, luôn trả `null` nếu Admin chưa gán tay.~~ — **ĐÃ SỬA 2026-09-23 cùng Group C(a):** lời hứa đã xoá, javadoc nay nói đúng — trả loại xe **gợi ý** Admin chọn, `null` = không quy định; thân hàm rút về `return this.suitableBusType`. Không cài luật gợi ý theo quãng đường. *(Trước đó:)* **ĐÚNG, CÒN MỞ** (kiểm 2026-09-22: `Route.java:53-66` — javadoc ghi *"hệ thống tự gợi ý dựa trên quãng đường"*, thân hàm `return null`). Chính là loại "câu tài liệu hứa một hành vi code không có" mà THESIS_ROADMAP §9 xếp là lỗi đắt nhất của project; ở đây nó nằm trong javadoc chứ không trong docs. Sửa là **xóa lời hứa trong javadoc**, không phải cài thêm luật gợi ý loại xe (luật đó chưa ai duyệt — xem mục ruling "loại xe ↔ `suitableBusType`" trong `current_bugs_found.md`).
5. ~~**`BusType` từng có field `suitableBusType` trùng lặp với `Route`** (… cần verify lại trong source thật).~~ — **ĐÃ VERIFY 2026-09-22: đã dọn sạch.** `BusType` chỉ còn 3 field: `id`, `typeName`, `capacity` (`BusType.java:18/21/24`); `suitableBusType` chỉ tồn tại ở `Route.java:51` (đúng chỗ của nó — loại xe phù hợp là thuộc tính của TUYẾN, không phải của loại xe). Mục này vốn là một câu hỏi tự đặt ra cho lần rà sau; nay đã có câu trả lời nên không còn là điểm cần lưu ý.
6. ~~**Route dùng String tự do cho điểm đi/đến**, không liên kết `Station` entity thật — dữ liệu seed 2 bên tên không khớp nhau.~~ — **ĐÃ SỬA ở `a3b0e63` (2026-06-27), trước khi mục này vào repo 17 ngày.** Hai field String đã bị xóa (`Route.java:31-32` chỉ còn comment `// ĐÃ XÓA:`); nguồn sự thật duy nhất là `RouteStation` sắp theo `stopOrder`, điểm đi/đến suy ra qua `getDepartureStation()`/`getDestinationStation()` và hiển thị qua `getDeparturePointDisplay()`/`getDestinationPointDisplay()`. Grep toàn bộ `src/`: **0** tham chiếu tới field cũ; 6 template dùng đúng hai getter hiển thị. Vế "dữ liệu seed 2 bên tên không khớp" cũng hết hiệu lực — cùng commit đó cho `DataInitializer` seed `RouteStation` (xem §4).
   *(`project_report.md` Incon #1 đã ghi "✅ ĐÃ FIX" cho đúng bản sửa này. Đã đồng bộ 2026-09-22.)*
7. **`countBusyTripsAnyRole`/`findAllTripsByDriverOnDate`** là dead code (định nghĩa nhưng không gọi), trùng chức năng với cặp query đang dùng thật. — **ĐÚNG, CÒN MỞ** (kiểm 2026-09-22: grep toàn `src/` — hai tên này chỉ xuất hiện tại chính chỗ khai báo, `TripRepository:220` và `:235`, không một call site nào). Cặp đang dùng thật là `existsOverlappingTripForDriver`/`findTripsForDriverOnDate`. Đây là Incon #3 trong `project_report.md`, vẫn mở.
8. **Password không được mã hóa** khi tạo User (`AdminService.createNewUser` có TODO comment nhưng chưa implement BCrypt). — **ĐÚNG, CÒN MỞ** (kiểm 2026-09-22: `AdminService:51` là dòng comment `// user.setPassword(passwordEncoder.encode(...));`, `DriverService:118` ghi thẳng `rawPassword`, `DataInitializer:284` seed `"123456"`). Không có bean `PasswordEncoder` nào trong project. Gắn với mục 9: chưa có đăng nhập thì mật khẩu chưa được dùng để xác thực ở đâu, nên đây là nợ đi kèm việc bật login — không phải lỗ hổng đang bị khai thác.
9. **Không có phân quyền thực tế** dù có enum `Role` với 3 cấp. Kiểm 2026-09-22, grep toàn `src/main`: **0** `@PreAuthorize`/`hasRole`/`hasAuthority`, **0** `SecurityContextHolder`, **0** bean `PasswordEncoder`, và **không có `UserDetailsService` của riêng project** (tên đó chỉ xuất hiện đúng một lần, ở vế `exclude` loại bỏ user in-memory mặc định của Boot — `BusManagementApplication:24`). `Role` hiện chỉ dùng để **phân loại bản ghi**, không để chặn request: `AdminService:44` từ chối `ROLE_DRIVER`, `DriverService:77` ép `ROLE_DRIVER`, `AdminController:48-49` ẩn `ROLE_DRIVER` khỏi select. **CÒN MỞ, và là Non-Goal có chủ đích** (THESIS_ROADMAP §4: bật Spring Security thật là task riêng cần chủ dự án duyệt; muốn bật thì phải tự cấp một bean `UserDetailsService`).
   *(Câu cũ ở đây viết **"Spring Security tắt hoàn toàn"** — **SAI**. Spring Security nằm trên classpath và auto-config của nó đang **BẬT**; trạng thái permit-all đến từ `SecurityConfig` (`anyRequest().permitAll()`, tắt CSRF/form-login/http-basic), không phải từ việc tắt security. Đây là bản sao thứ tư của đúng câu sai mà Group B(b) đã sửa ngày 2026-09-21 ở `setup_guide.md` §5/§7, `02_project_context.md` §3 và cả hai `application.properties` — file này bị bỏ sót khỏi lần quét đó. Xem `setup_guide.md` §5 là nguồn sự thật duy nhất cho trạng thái bảo mật. Đã sửa 2026-09-22.)*
10. ~~**`ddl-auto=create-drop` + xóa toàn bộ data mỗi lần start**~~ — **đã xử lý (Phase 0)**: mặc định giờ là `update` (giữ dữ liệu), việc wipe+seed phải opt-in qua profile `demo`. Vẫn còn hạn chế: chưa có công cụ migration (Flyway/Liquibase), schema tiến hóa dựa vào `update` của Hibernate.
11. **Khoảng cách lớn giữa spec (`03_functional_spec.md`) và code thực tế** — Ticket/Payment/Seat/QR-checkin/Review/Notification/JWT/Driver-app/Client-app đều chưa được lập trình. **Vế đầu ĐÚNG; nhưng phần lớn danh sách đó nay là Non-Goal có chủ đích, không phải việc còn nợ** (THESIS_ROADMAP §4 liệt kê tường minh: không cổng tài xế, không module giá vé, không hủy vé / đánh giá, không notification, không cron job, không bật login thật). Phần Client (tìm chuyến → đặt vé đơn giản → lịch sử) là **Phase 9**, phase cuối, chưa bắt đầu.
    *(Vế cuối của câu cũ — *"chỉ phần Admin Smart Scheduling được triển khai đầy đủ"* — đã **SAI** từ Phase 1: ngoài Smart Scheduling còn có CRUD Tài xế, CRUD Tuyến, Bảng Điều Hành (Phase 1), Quản Lý Sự Cố (Phase 2), API dry-run (Phase 3), bộ sinh dữ liệu lịch sử (Phase 5) và **5 màn Decision Support** (Phase 4/6/7/8). §13 của chính file này đã liệt kê đủ từ 2026-07-22 mà mục này không được cập nhật theo. Đã sửa 2026-09-22.)*

---

## 13. Tóm tắt nhanh: "Đã làm" vs "Chưa làm" so với spec gốc

**Đã làm (đầy đủ, có business logic thật):**
- CRUD Bus, Station, User (tối giản), Trip.
- FSM whitelist cho Trip.status, đồng bộ BusStatus theo lifecycle.
- Validate ràng buộc: giờ lái 8h/ngày, nghỉ giữa chuyến 30 phút, bằng lái còn hạn, xe không bận/không bảo trì, bus prep buffer 1h, yêu cầu phụ xe cho chuyến >8h, yêu cầu nhiều tài xế cho chuyến >8h.
- Máy tự phân công tài nguyên (bus + driver + coDrivers + assistant) cho chuyến tăng cường.
- Cơ chế phát hiện chuyến "hot" (occupancy >90%) với 3 cổng thời gian chống tạo trùng/tạo quá sớm/tạo theo spike ảo.
- Soft-delete Trip với rule theo từng status.
- REST API hỗ trợ form tạo trip lọc tài nguyên rảnh theo thời gian thực.
- Dashboard & Analytics (đọc-only, xem mục 14): Operational KPIs (Pending Approvals, Upcoming Trips, Active Trips, Maintenance Alerts, chuyến tăng cường chờ duyệt, Available Resources) + Strategic Analytics theo 6 tab (Fleet/Trips/Routes/Drivers/Demand/Chuyến tăng cường — tab Demand trước 2026-12-25 là Occupancy, LD-8), biểu đồ Chart.js. Không thêm entity/cột DB nào; không đổi business rule nào ngoài 1 method public wrapper tái sử dụng `TripService.getDrivingHoursForDate()`.
- **CRUD Tài xế** (Phase 1) — `DriverService`/`AdminDriverController`. Một form gộp tạo **cả `User` lẫn `Driver`** (role ép `ROLE_DRIVER`), vì `Driver` dùng `@MapsId` nên không thể tồn tại thiếu `User`. Guard: không cho vô hiệu hóa hoặc xóa tài xế đang còn chuyến chưa kết thúc. Hai trường `monthlyRestDays` và `totalDrivingHours24h` cố ý **không** đưa lên form: `monthlyRestDays` không được đọc ở bất kỳ đâu trong code (quy tắc "nghỉ đủ 2 ngày/tháng" của spec gốc cài ngày 2026-12-25, LD-13, đếm thẳng từ lịch chuyến — mục 6.8 — chứ không lưu), nên một ô nhập được sẽ ngụ ý một tác dụng không tồn tại; còn `totalDrivingHours24h` thì **có** tác dụng thật (`getDrivingHoursForDate()` cộng nó vào tổng giờ trong ngày) nhưng được ghi rõ trong `TripService` là dữ liệu mock seed, sau này sẽ do IoT/GPS bơm vào — nên cũng không phải trường cho Admin sửa.
- **CRUD Tuyến đường** (Phase 1) — `RouteService`/`AdminRouteController`, có trình sửa nhiều điểm dừng động; `stopOrder` được đánh lại 1..n theo thứ tự gửi lên. Sửa điểm dừng là **xóa rồi dựng lại** chứ không update, vì PK của `RouteStation` là cặp `(routeId, stationId)` — đổi trạm nghĩa là đổi khóa chính. Chặn xóa tuyến đang có chuyến; chặn một tuyến đi qua cùng một trạm hai lần (giới hạn mô hình, không phải lựa chọn nghiệp vụ).
 *(2026-09-19, lỗi #21: `saveRoute()` — một upsert chọn nhánh theo `route.getId()` — được tách thành `createRoute(route, stationIds)` (từ chối entity đã có id, tripwire khuôn `saveBus()`) và `updateRoute(id, form, stationIds)` (nạp bản ghi theo id từ URL, chép `distanceKm`/`estimatedDuration`/`suitableBusType`, rồi xoá-dựng-lại lộ trình như trước). Merge nguyên object form không còn — nên cột form không gửi cũng không còn bị ghi đè thành NULL.)*
 *(2026-09-23, Group C(c): `updateRoute()` nay trả về một câu **cảnh báo** — không chặn — khi `distanceKm` đổi trong lúc tuyến còn chuyến `DEPARTED`, vì FSM đọc km của tuyến lúc `COMPLETED` nên km mới sẽ vào odometer của các chuyến đó; controller đưa câu này ra flash `warning` trên danh sách tuyến. Đếm bằng `TripRepository.countByRouteIdAndStatus`.)*
 *(2026-12-23, lỗi #43: tuyến đã có chuyến thì **không đổi được lộ trình** — cùng điều kiện với guard xoá (`existsByRouteId`). `updateRoute()` so danh sách bến gửi lên với danh sách đang lưu (`stopsChanged()`), khác mà đã khoá thì ném và không lưu ô nào; y nguyên thì không đụng `route_stations`. Form hỏi `stopsLockReason()` để hiện các ô bến ở dạng chỉ đọc. Muốn chạy đường khác thì tạo tuyến mới.)*
- **Bảng Điều phối** (Phase 1) — `DispatchController` (`/admin/dispatch`), gom chuyến thành 3 nhóm: quá giờ khởi hành / đang trên đường / sắp khởi hành trong 48h. Mọi thao tác đổi trạng thái đều **ủy quyền cho `TripService.updateTripStatus()`**, không tự đổi, nên FSM và đồng bộ `BusStatus` vẫn là một đường duy nhất. Từ lỗi #29 (2026-12-18), chuyến mà xe chưa về từ chuyến trước không có nút "Xuất phát" mà có nhãn "Xe chưa về" (di chuột xem lý do) — `TripService.departRefusalReasons()` hỏi cả trang bằng một câu. Từ lỗi #51 (2026-12-26), chuyến chưa tới giờ bấm hiện "Xuất phát từ …" / "Hoàn thành từ …" thay cho nút, giờ lấy từ `domain/TripTimingRule` (30 phút trước giờ đi, giờ đến dự kiến). **Từ 2026-09-11 (lỗi #5) việc ĐỌC cũng đi qua service**: `TripService.getDispatchBoardTrips(until)` giữ tập trạng thái hiển thị (`ACTIVE`/`DEPARTED`), controller chỉ còn giữ cửa sổ 48h và việc chia 3 nhóm để hiển thị — nên controller này không còn inject `TripRepository`. Lưu ý vẫn còn hai controller inject thẳng Repository: `AdminController` (3 lời gọi `count()`) và `AdminTripManagementController` (Warn #4 trong `project_report.md`, **vẫn mở**) — #5 chỉ đóng trường hợp `DispatchController`.
- **Quản lý Sự cố** (Phase 2) — entity `Incident` + enum `IncidentType` (5 giá trị: `VEHICLE_BREAKDOWN`, `ACCIDENT`, `ROAD_ISSUE`, `STAFF_ISSUE`, `OTHER`) và `IncidentStatus` (`OPEN`/`IN_PROGRESS`/`RESOLVED`), `IncidentService`, `AdminIncidentController`. `bus` **bắt buộc** (mọi sự cố đều quy về một xe cụ thể), `trip` và `driver` tùy chọn (xe hỏng trong bãi thì không có chuyến; không có đăng nhập nên không suy ra được người báo). Xe của sự cố **không bắt buộc** trùng xe của chuyến (ruling 2026-09-21 — sau khi đổi xe giữa đường, `trip.bus` không sửa được nữa nên sự cố trên xe thay thế chỉ ghi đúng được nhờ trường `bus` độc lập). Dropdown "chuyến xe liên quan" là **phạm vi mời, không phải luật**: `TripService.getRunningAndRecentTrips(since)` — `ACTIVE`/`DEPARTED` mọi ngày + `COMPLETED`/`CANCELLED` khởi hành trong 7 ngày gần đây (`AdminIncidentController.RECENT_TRIP_DAYS`), mới nhất lên đầu; form sửa luôn thêm lại chuyến đang gắn dù đã ra khỏi cửa sổ. Thay cho `getAllTrips()` (2026-09-21) — đổ cả 2.222 chuyến vào một select là 353 KB / 1,2 s mỗi lần mở form và tăng theo mỗi lần backfill. **Không có FSM** cho `IncidentStatus` — Admin đi lại tự do, kể cả mở lại sự cố đã đóng nhầm; quy tắc duy nhất là `resolvedAt` tự đóng dấu khi vào `RESOLVED` và bị xóa khi rời khỏi. Ghi sự cố **không** tự đổi `Bus.status`; chuyển xe sang `REPAIRING` vẫn là thao tác tay có chủ đích. Xe hoặc tài xế còn bản ghi sự cố thì **không xóa cứng được** — kể cả khi sự cố đã `RESOLVED`, vì ràng buộc này bảo vệ toàn vẹn tham chiếu chứ không phải công việc đang mở.
- **API kiểm tra nghiệp vụ dạng dry-run** (Phase 3) — `ValidationResult` + `TripService.validateBusForTripDryRun()` / `validateStaffForTripDryRun()`: bọc `try`/`catch` quanh **chính hai validator sẵn có** (mục 6.7), trả về kết quả đạt/không đạt thay vì ném exception. Hai validator gốc và cả 4 nơi gọi kiểu ném exception **không bị sửa một dòng nào**. Chỉ bắt `IllegalArgumentException` — loại mà validator dùng để báo vi phạm nghiệp vụ; lỗi kỹ thuật (NPE, lỗi truy cập dữ liệu…) vẫn được ném lên chứ không bị biến thành "tài nguyên không hợp lệ". Giữ nguyên fail-fast nên mỗi kết quả chỉ mang **một** lý do — quy tắc đầu tiên bị vi phạm. Không có UI: đây là API để Decision Support (Phase 7) gọi.
- **Bộ sinh dữ liệu lịch sử** (Phase 5; viết lại ở GĐ2 của đợt thiết kế lại dự báo, 2026-10-21) — `HistoricalDataBackfill` + `HistorySimulation`, `@Profile("backfill")`: mô phỏng **nhu cầu** của từng khung từ 01/01/2023 tới hôm qua rồi cắt theo số ghế mà một "nhà xe quá khứ" thật sự chạy (vé = min(nhu cầu, ghế)), làm đầu vào cho Dự báo nhu cầu, vì dữ liệu vận hành thật không tích lũy kịp trong thời gian làm đồ án. Tất định theo từng ngày (mốc cố định, không phụ thuộc ngày chạy); chạy lại bỏ qua cả ngày đã có, không nhân đôi, không cần cột đánh dấu nào vào `Trip`; từ chối chạy khi DB còn dữ liệu của bộ sinh cũ. Chuyến có sẵn trong DB chưa hủy giữ xe, tài xế, phụ xe và tài xế phụ của nó trong mọi ngày nó chạm tới (GĐ3, lỗi #33, `TripRepository.findResourceUseBetween`); bằng lái còn hạn vào ngày chạy (xem `setup_guide.md` §4.3). **Từ CT3 của đợt cặp tuyến (2026-11-17, QĐ-21; có trên DB thật từ CT4 cùng ngày: 26.670 chuyến tới 16/11/2026, còn lịch sử GĐ3 được lưu trữ dạng xoá mềm, mở lại được):** chỉ sinh các tuyến trong `backfill.route-ids` (3 cặp quanh Miền Đông), hai chiều một cặp chung mức khách, khách về sau lễ = r × khách đi; bỏ luật "mỗi xe, mỗi tài xế một chuyến/ngày" — xe và tài xế chạy vòng qua `HistoricalDataBackfill.Dispatcher`: chuyến sau đi từ bến chuyến trước tới (lúc đầu ở bến nhà), xe nghỉ ≥ 1 giờ, tài xế nghỉ ≥ 30 phút và lái ≤ 8 giờ mỗi ngày lịch (luật vị trí `LocationRule`); chuyến tăng cường "về ngay"; chạy bổ sung đọc lại vị trí từ DB. Km của chuyến hoàn thành được cộng vào **cả** `odometer` **lẫn** `lastMaintenanceOdometer`, nên `kmSinceLastMaintenance` — và do đó mọi quy tắc bảo dưỡng — không đổi.
- **Đề xuất tài xế khả dụng** (Phase 4, đọc-only, xem mục 15) — deliverable trụ cột 2 đầu tiên: ai còn hạn mức giờ lái trong một ngày Admin chọn, lọc theo đúng ràng buộc mà `validateStaffForTrip()` sẽ áp.
- **Dự báo nhu cầu** (Phase 6, đọc-only, xem mục 16; viết lại ở GĐ5 của đợt thiết kế lại dự báo) — module duy nhất có tính dự đoán: số khách muốn đi của từng tuyến × khung giờ, 45 ngày cho thẻ và 90 ngày xem trước, kèm tự chấm điểm trên số vé thật.
- **Đề xuất thay thế phương tiện** (Phase 7 bước 1, đọc-only, xem mục 17) — xếp hạng cả đội xe theo km trọn đời và tần suất sự cố. Đây cũng là **đường đọc đầu tiên** của dữ liệu sự cố: trước đó `incidents` chỉ được ghi vào chứ chưa nuôi quyết định nào.
- **Đề xuất tăng cường** (Phase 7 bước 2–3, đọc-only, xem mục 18; chuyển sang đơn vị nhu cầu ở GĐ6) — người điều phối ghép Dự báo + Chọn tài nguyên + Cổng ràng buộc: mỗi chuyến thêm mà khung dự báo đông cần là một thẻ, kèm xe, tài xế, số khách tràn nó chở được, doanh thu, chi phí và lợi nhuận. Xe + tài xế được giữ chỗ giữa các thẻ. Tính lại mỗi lần xem, không tạo chuyến. Có `AvailabilityContext` nạp lịch một lần để chọn tài nguyên trên bộ nhớ (~19× nhanh hơn) mà luật vẫn nằm nguyên trong `TripService`.
- **Lịch thường lệ 45 ngày, chia ngày nghỉ, ngày bảo trì dự kiến** (route pairs CT6–CT7d, LD-1…LD-13, xem mục 20) và **Kế hoạch cặp tuyến** (CT7, mục 21).
- **Đặt vé** (Phase 9): `BookingService` là cửa duy nhất bán vé; màn Bán vé tại quầy (`BookingCounterController`), khách mô phỏng (`config/SimulatedCustomers`), màn Khung Đã Chạy (`SlotOutcomeController`). Khóa bi quan các chuyến của khung nên hai quầy không bán trùng chỗ cuối; nhóm hết chỗ được ghi là "bị từ chối" để dự báo học.
- **Job đêm** (`NightlyDispatchService`, 01:00 và một lần khi mở app): khách mô phỏng đặt vé → đóng chuyến đã chạy → nối lịch đủ 45 ngày → tạo hoặc rút vòng dự báo chờ duyệt.
- **Mô phỏng kịch bản (What-if)** (Phase 8, đọc-only, xem mục 19) — thêm/bớt xe, tài xế, đổi nhu cầu hay chi phí thì phục vụ được bao nhiêu chuyến thêm cần thiết, với chi phí và lãi bao nhiêu. Số học tổng hợp, không chạy lại engine phân công.

**Chưa làm (có trong spec nhưng không có code):**
- Khách tự tìm chuyến, đặt vé, chọn ghế, thanh toán online, xem lịch sử, hủy vé (Client/User module — toàn bộ). Bán vé tại quầy thì đã có.
- Màn quản lý loại xe (`BusType`) và màn quản lý giá vé.
- QR check-in, app/trang riêng cho Driver (lịch trình cá nhân, nhật ký lái xe, tài xế tự báo sự cố). Toàn bộ nhóm này giả định có phiên đăng nhập của tài xế, mà bật đăng nhập thật lại nằm ngoài phạm vi — nên đây là **Non-Goal có chủ đích**, không phải việc còn nợ. ⚠️ Đừng đọc dòng này thành "chưa có quản lý sự cố": việc **Admin ghi nhận sự cố thay tài xế** thì đã có (Phase 2, xem phần "Đã làm"). Đó là một **diễn giải lại có chủ đích** của yêu cầu gốc, và phải được nói rõ như vậy khi bảo vệ.
- Biểu đồ doanh thu theo ngày/tháng/năm, báo cáo hiệu suất tài xế, đánh giá khách hàng. *(Doanh thu đã có ở mức tổng hợp trên Dashboard — mục 14.3, tab Trips/Routes; thứ chưa có là báo cáo doanh thu chuyên biệt.)*
- JWT, phân quyền thực tế theo Role.
- Notification (Email/SMS).
- Cron job reset giờ lái 00:00 hàng ngày: không cần, vì giờ lái được cộng từ các chuyến của đúng ngày đang xét.

> **Đã đối soát lại toàn bộ mục 13 ngày 2026-07-22.** Trước lần đối soát này, danh sách "Đã làm" phản ánh trạng thái *trước Phase 1* — thiếu CRUD Tài xế, CRUD Tuyến đường, Bảng Điều phối (Phase 1), Quản lý Sự cố (Phase 2), API dry-run (Phase 3), bộ sinh dữ liệu lịch sử (Phase 5), Đề xuất tài xế (Phase 4) và Dự báo nhu cầu (Phase 6). Tất cả đã được bổ sung, và dòng "app/trang riêng cho Driver" ở phần "Chưa làm" đã được làm rõ để không bị đọc nhầm thành "chưa có quản lý sự cố".
>
> **Còn nợ, không phải nợ tính năng mà là nợ tài liệu:** trong số các module vừa bổ sung, Phase 4, 6, 7 và 8 đã có mục chi tiết riêng (mục 15–19; mục 16, 18, 19 viết lại theo đợt thiết kế lại dự báo, 2026-10-22 → 23). Phase 1, 2, 3, 5 hiện chỉ có mô tả gọn ở danh sách trên; nếu cần mức chi tiết như mục 14–19 thì phải viết thêm mục riêng cho từng module — riêng bộ sinh dữ liệu (Phase 5) đã có mô tả đầy đủ ở `docs/architecture/setup_guide.md` §4.3. Nguồn tham chiếu đầy đủ nhất cho chúng lúc này là `THESIS_ROADMAP.md` mục 5 (phần "As delivered" của từng phase) và mục 8 (Session Log).

---

## 14. Module: Dashboard & Analytics (đọc-only reporting) — `DashboardController` (`/admin/analytics`)

Bổ sung sau khi phần tự động lập chuyến đã ổn định. Toàn bộ module này **chỉ đọc dữ liệu hiện có** — không thêm entity, không thêm cột DB, không thay đổi business rule nào trong `TripService`/FSM (ngoại trừ 1 method public wrapper thuần tái sử dụng, xem mục 14.4).

### 14.1. Cấu trúc
- **Controller:** `DashboardController` (`/admin/analytics`) — duy nhất 1 `GET`, gọi `dashboardService.getOverview()`, render `admin/dashboard-analytics.html`. Tách riêng khỏi `AdminController` (vốn chỉ là trang chủ/shortcut đơn giản), theo đúng quy ước 1 controller/1 mối quan tâm đã có trong package `controller.admin`.
- **Service:** `DashboardService` — `@Transactional(readOnly = true)`, constructor-inject `TripRepository`, `BusRepository`, `DriverRepository`, `RouteRepository`, và `TripService` (chỉ để tái sử dụng `getDrivingHoursForDate()`).
- **DTO package mới:** `giang.com.BusManagement.dto` (14 class) — `DashboardOverviewDto` là view-model gốc, gồm `OperationalKpisDto` (dải KPI cố định) và `StrategicAnalyticsDto` (nội dung 6 tab: `FleetStatsDto`, `TripStatsDto`, `RouteStatsDto`, `DriverStatsDto`, `AiStatsDto`, và số `hotTripsCount`; `OccupancyStatsDto` đã xoá ở LD-8), cộng các DTO phụ trợ (`TripPreviewDto`, `BusAlertDto`, `RoutePerformanceDto`, `DriverWorkloadDto`, `ChartSeriesDto` dùng chung cho mọi chart).

### 14.2. Operational KPIs (luôn hiển thị, không nằm trong tab)
- **Pending Approvals** (tổng + số máy đã phân công vs cần thủ công) — tái sử dụng `TripService.getPendingTrips()`.
- **Upcoming Trips** (48h tới, status ACTIVE) — tái sử dụng `TripRepository.findByDepartureTimeBetweenAndStatus()` (đã tồn tại sẵn trong repo nhưng trước đó chưa nơi nào gọi tới).
- **Active Trips** — tái sử dụng `TripRepository.countByStatus()`.
- **Maintenance Alerts** (quá hạn / sắp đến hạn) — dùng lại `Bus.needsMaintenance()`/`Bus.isNearMaintenance(0)` nguyên vẹn, không tính lại ngưỡng bảo trì ở tầng khác.
- **Chuyến tăng cường chờ duyệt** — lấy bucket `PENDING_APPROVAL` từ `countAiSuggestionsByStatus()`. Truy vấn này (dùng chung với tab Chuyến tăng cường) chỉ đếm chuyến tăng cường có `createdAt < departureTime`: đề xuất thật, không tính lịch sử mô phỏng (lỗi #45, 2026-12-23).
- **Available Resources** — số xe `READY` + số tài xế `isActive`.

### 14.3. Strategic Analytics (6 tab Bootstrap)
Fleet, Trips, Routes, Drivers, Nhu cầu (trước LD-8 là Occupancy), Chuyến tăng cường — mỗi tab có card số liệu + bảng + 1 chart Chart.js (Bar hoặc Doughnut, load qua CDN), riêng tab Nhu cầu không có chart, dữ liệu lấy từ các query repository mới thêm (mục 10) hoặc tổng hợp trong `DashboardService` (không tính toán business rule mới, chỉ nhóm/đếm số liệu đã có).

**Ngưỡng dùng lại nguyên vẹn từ `TripService`, không định nghĩa lại:**
- "Hot trip" = `occupancyRate > 0.90`, đúng ngưỡng `Trip.needsReinforcement()`.
- "Bằng lái sắp hết hạn" = trong vòng 7 ngày, đúng ngưỡng `findBestAvailableDriver()` đang dùng.

Tab Drivers có thêm bảng ngày nghỉ tháng này và tháng sau của từng người, "Đủ" / "Chưa đủ" (LD-13, `RestDayService.overview`).

Bootstrap tabs dùng `data-bs-toggle="tab"` thuần client-side (không gọi lại server) — toàn bộ dữ liệu 6 tab được nạp 1 lần trong cùng response HTML. Có xử lý riêng: canvas Chart.js nằm trong tab đang ẩn (`display:none`) bị đo kích thước 0x0 lúc khởi tạo, nên có listener `shown.bs.tab` gọi `chart.resize()` mỗi khi chuyển tab.

### 14.4. Thay đổi kỹ thuật nhỏ để hỗ trợ Dashboard
- `TripService`: thêm 1 method `public double getDrivingHoursForDate(Driver driver, LocalDateTime date)` — thuần delegate sang method `private` đã có sẵn (`excludeTripId = null`), không đổi logic nghiệp vụ nào của method gốc.
- Không có thay đổi nào khác trong `TripService`, `BusService`, `StationService`, FSM, hay job quét chuyến.
- 1 shortcut link mới trong `admin/dashboard.html` trỏ tới `/admin/analytics`, không đổi 6 shortcut cũ.

### 14.5. Giới hạn có chủ đích (đã thống nhất với người dùng khi thiết kế, không phải thiếu sót)
- **Không có "Recent Activity" feed:** việc thêm cột mới chỉ để phục vụ Dashboard đã bị từ chối có chủ đích khi thiết kế, và quyết định đó vẫn giữ nguyên. *(Lý do ghi ban đầu — "không có cột `createdAt`/`updatedAt` nào" — nay đã lỗi thời: `Trip.createdAt` có từ Phase 0 và `Incident.reportedAt` có từ Phase 2. Nhưng chỉ hai cột đó thì vẫn không đủ phủ cho một feed hoạt động chung, và không entity nào có `updatedAt`.)* Nếu sau này cần lịch sử hoạt động thật, nên thiết kế Audit Log riêng, không sửa từng entity hiện có.
- **Tỉ lệ xe có chuyến hôm nay / kết quả chuyến tăng cường chỉ là số của hiện tại**, không phải xu hướng lịch sử. *(Từ lỗi #54, 2026-12-26, tỉ lệ xe đếm xe có chuyến hôm nay — `TripRepository.countBusesWithTripBetween` — thay cho xe mang cờ `TRAVELING` lúc mở trang.)*
- **Không có entity Ticket/Assistant/MaintenanceRecord riêng** — Dashboard suy ra toàn bộ số liệu liên quan từ field có sẵn trên `Trip`/`Bus`/`Driver` (assistant vẫn là `Driver` qua FK `Trip.assistant`, không phải entity riêng).

---

## 15. Module: Đề xuất tài xế khả dụng (Driver Recommendation) — `DriverRecommendationController` (`/admin/analytics/driver-recommendation`)

Deliverable **trụ cột 2 (Hỗ trợ ra quyết định)** đầu tiên của hệ thống. Trả lời câu hỏi *"ngày này ai còn nhận thêm chuyến được?"* — **chiều ngược lại** của bảng "Tài xế có tải cao nhất hôm nay" đã có ở tab Drivers của Dashboard (mục 14.3).

Toàn bộ module **chỉ đọc**: không tạo chuyến, không gán ai vào đâu. Đây là ĐỀ XUẤT để Admin tự quyết, không phải phân công tự động.

### 15.1. Cấu trúc
- **Controller:** `DriverRecommendationController` — 1 `GET` duy nhất, nhận tham số tùy chọn `?date=yyyy-MM-dd` (bỏ trống thì mặc định hôm nay, để link từ trang Quản lý tài xế và Dashboard & Analytics không cần mang sẵn tham số). Chỉ inject Service, theo mẫu `AdminBusController`.
- **Service:** `DriverRecommendationService` — `@Transactional(readOnly = true)`, inject `DriverRepository` và `TripService`.
- **DTO:** `DriverRecommendationDto` (một tài xế được đề xuất) và `DriverRecommendationViewDto` (toàn bộ màn hình).
- **Template:** `admin/driver-recommendation.html`.

### 15.2. Bộ lọc — soi gương đúng những gì `validateStaffForTrip()` sẽ áp
Danh sách không bao giờ đề xuất một người mà hệ thống sẽ từ chối ngay sau đó, vì dùng đúng bốn ràng buộc của validator:
- `isActive` — validator chặn tài xế đã bị khóa;
- `isLicenseValid(date)` — bằng lái còn hiệu lực **vào ngày được chọn**, đúng hàm và đúng ngữ nghĩa ngày mà validator dùng với ngày khởi hành;
- còn hạn mức giờ trong ngày — validator chặn "vượt 8h/ngày";
- ngày đó đã có việc, hoặc nhận thêm ngày đó vẫn đủ 2 ngày nghỉ trong tháng (LD-13).

Sắp xếp **tăng dần** theo số giờ đã phân công (rảnh nhất lên đầu), tie-break theo tên.

### 15.3. Giờ lái lấy từ đâu
100% từ `TripService.getDrivingHoursForDate(driver, date.atStartOfDay())`. Service này **tuyệt đối không tự cộng giờ**: quy tắc chia giờ cho tài xế phụ, quy ước phụ xe tính 0 giờ, và phần giờ nền mock `totalDrivingHours24h` đều nằm trong method đó — chỉ được phép tồn tại một cách tính duy nhất trong hệ thống.

### 15.4. Bốn con số giải thích vì sao danh sách ngắn
`activeDriversConsidered`, `noCapacityCount` (hết hạn mức giờ), `licenseBlockedCount` (bằng hết hạn), `restBlockedCount` (cần giữ ngày nghỉ, LD-13). Không có chúng, Admin nhìn 27 dòng trên 36 tài xế sẽ tưởng hệ thống lỗi.

### 15.5. Quyết định thiết kế đáng ghi
- **Hằng số 8.0 khai báo lại tại chỗ** (`MAX_DAILY_DRIVING_HOURS`) thay vì rút ra hằng số dùng chung từ `TripService`. Lý do: trong `TripService` số 8.0 xuất hiện 14 lần với **ba ý nghĩa nghiệp vụ khác nhau** (hạn mức giờ/ngày; trần quy đổi giờ cho một chuyến khi chia cho tài xế phụ; ngưỡng "chuyến dài" bắt buộc thêm người). Gom thành một hằng số sẽ **sai về nghiệp vụ** dù giá trị giống nhau, và khiến sửa một quy tắc vô tình đổi cả ba.
- **`DriverWorkloadDto` đã được cân nhắc tái sử dụng và bị loại**: nó chỉ có 3 trường (`userId`/`fullName`/`drivingHoursToday`), không mang nổi hạn mức còn lại, tình trạng bằng lái, nhãn tình trạng hay lý do đề xuất. Mở rộng nó sẽ kéo 6 trường thừa vào đường `topLoadedDrivers` đã chạy ổn.
- **Trang riêng, không phải tab thứ 7** của `dashboard-analytics.html`: `DashboardService.getOverview()` không nhận tham số nào, nên một màn hình theo ngày không có chỗ đứng trong đó nếu không sửa chữ ký đã ship; và đây là deliverable trụ cột 2, cần trông khác biệt rõ với thống kê trụ cột 1.

### 15.6. Giới hạn có chủ đích
- Chỉ **đề xuất**, không phân công. Màn hình không có action ghi nào.
- Không xét kinh nghiệm hay loại bằng khi xếp hạng — chỉ xếp theo tải, vì đó là câu hỏi module này đặt ra. Kinh nghiệm và hạn bằng được **hiển thị** thành cột để Admin tự cân nhắc.

---

## 16. Module: Dự báo nhu cầu (Demand Forecast) — `ForecastController` (`/admin/analytics/forecast`)

Thành phần **dự báo thống kê**, và là module **duy nhất có tính dự đoán** trong hệ thống — mọi module khác đều báo cáo chuyện đã xảy ra. Chỉ đọc. Viết lại ở GĐ5 của đợt thiết kế lại dự báo (2026-10-22, QĐ-16 trong `forecast_decisions.md`); mô hình cũ (tỉ lệ lấp đầy, hồi quy tuyến tính) không còn trong code.

### 16.1. Cấu trúc
- **Controller:** `ForecastController` — 1 `GET`, không tham số, gọi `buildForecastPage()`. Chỉ inject Service. Từ CT7 (route pairs) inject thêm `PairPlanService` để đưa bảng 45 ngày **gom theo cặp tuyến** vào Model (`pairGroups`: hai chiều liền nhau, chiều rời bến nhà trước; cặp có đỉnh cao nhất lên trước; tuyến không có cặp ở cuối). Chỉ đổi thứ tự hiển thị.
- **Service:** `ForecastService` — `@Transactional(readOnly = true)`, inject `TripRepository`, `RouteRepository`, `BusRepository`.
  - Hai cửa công khai: `buildForecast()` cho Recommendation, What-if và phần chính của màn; `buildForecastPage()` thêm phần tự chấm điểm, chỉ màn Dự báo dùng.
  - Hai hàm tĩnh package-private dùng chung cho hai màn kia: `tripsNeeded()` (số chuyến cần) và `extraTripPassengers()` (số khách một chuyến thêm chở được, mục 18.4).
- **Lõi toán:** `SlotDemandModel` (mô hình) và `ArrowSolver` (đại số), package-private trong `service`, viết ở GĐ4 (QĐ-15), khớp bản Python đã đo tới 10⁻⁸. `ForecastService` chỉ gom dữ liệu, gọi mô hình và dựng màn hình.
- **DTO:**
  - `ForecastPointDto`: một ngày-khung;
  - `ForecastSeriesDto`: một chuỗi;
  - `ForecastAccuracyDto`: tự chấm điểm, kèm khối Tết;
  - `DemandForecastViewDto`: toàn màn hình, gồm cả hệ số lễ, dữ liệu biểu đồ và thông tin lần khớp.
- **Template:** `admin/demand-forecast.html` — Bootstrap; biểu đồ dùng Chart.js 4.4.1 như màn Analytics.

### 16.2. Đơn vị dự báo: khung
Một **khung** = một tuyến, một giờ khởi hành, một ngày; một **chuỗi** = một tuyến ở một giờ.
- Cộng mọi chuyến `COMPLETED` của khung, kể cả chuyến tăng cường (khởi hành phút 30/40/50, cùng giờ với chuyến gốc). Khung **bán hết vé** khi tổng vé ≥ tổng ghế.
- Khung không có chuyến hoàn thành (bão, hủy) là **không quan sát được**, không phải "0 khách". Chuyến bị hủy hay chưa kết thúc không được tính.
- Chuỗi chỉ được dự báo khi có **≥ 28 ngày quan sát** (4 tuần trọn). Nhóm dưới ngưỡng, ví dụ chuyến lẻ Admin tự tạo lúc 13h hay 21h, bị đếm và báo ra chứ không âm thầm biến mất.
- Dùng **ngưỡng** chứ không dùng danh sách khung giờ cứng: danh sách cứng sẽ lạc hậu ngay khi có thêm một chuyến giờ lạ.
- Bỏ các dòng ngoài lịch ngày lễ (trước 2023, sau 2032) và các dòng sau hôm nay.

### 16.3. Dự báo cái gì
**Nhu cầu**: số khách muốn đi cả khung, không kẹp ở số ghế (QĐ-2). Tỉ lệ lấp đầy của mô hình cũ kẹp ở 100%, nên không thấy được nhu cầu vượt một xe: Tết làm nhu cầu gấp đôi cũng chỉ hiện ra là "100%".
- **Cần tăng cường** khi nhu cầu > 90% số ghế **xe chuẩn** của tuyến. Đây đúng là ngưỡng `Trip.needsReinforcement()`, chỉ thay số vé thật bằng nhu cầu dự báo. Xe chuẩn là `Route.suitableBusType`; tuyến chưa có loại xe thì lấy sức chứa trung bình đội xe, như What-if.
- **Số chuyến cần** = 1 nếu khung không nóng; max(2, ⌈nhu cầu ÷ ghế xe chuẩn⌉) nếu nóng (QĐ-18, 2026-11-16; trước đó chia cho 0,9 × ghế). Số này ≥ 2 đúng khi cần tăng cường, nên vẫn chỉ một định nghĩa "chuyến nóng".
- **Recommendation và What-if đọc thẳng nhu cầu** (GĐ6, QĐ-17): mỗi khung cần (số chuyến cần − 1) chuyến thêm, và một chuyến thêm chở **khách tràn kỳ vọng** rơi vào ghế của nó, theo phân phối nhị thức âm mà mô hình học được (mục 18.4). Trường cầu nối `predictedOccupancy` của GĐ5 đã bỏ.

### 16.4. Mô hình
Hồi quy Poisson theo lịch, khớp chung mọi chuỗi (QĐ-1, QĐ-3):
- mức, hệ số thứ trong tuần riêng từng chuỗi, xu hướng gấp khúc; khi dự báo, xu hướng đóng băng tại ngày cuối có dữ liệu;
- hệ số lễ (dịp, ngày lệch) gộp theo nhóm chiều `Route.holidayFlow`, kéo về ×1 bằng ridge λ = 2, cộng phần lệch riêng của từng chuỗi;
- **EM 5 vòng:** khung bán hết chỉ cho biết "nhu cầu ≥ số ghế"; bước E thay số vé bằng E[nhu cầu | nhu cầu ≥ ghế] theo phân phối nhị thức âm;
- nhân hệ số chỉnh mức = Σ thực tế / Σ mô hình trên 28 ngày không lễ gần nhất.

Ngày gốc là ngày cuối có dữ liệu. Dự báo bắt đầu từ ngày mai: 45 ngày cho thẻ, What-if, Kế hoạch cặp tuyến và vòng dự báo (`FORECAST_HORIZON_DAYS`, LD-2), 90 ngày xem trước (`PREVIEW_DAYS`, LD-3); trước 2026-12-25 là 7 và 35 (QĐ-5). Bảng dựng đủ 45 cột, mỗi lúc hiện một tuần. Dự báo không vượt quá lịch ngày lễ (31/12/2032); quá thì màn hình cảnh báo.

### 16.5. Tự chấm điểm (chỉ màn Dự báo)
- **Cách làm:** lùi về 8 ngày gốc, mỗi tuần một ngày, trong 8 tuần cuối. Ở mỗi ngày gốc, mô hình chỉ học dữ liệu **cắt tại** ngày đó, rồi dự báo 7 ngày sau (`SCORING_DAYS`, giữ nguyên khi tầm lên lịch đổi — LD-4).
- **Mốc đối chứng SN4 sạch:** trung bình 4 ngày cùng thứ gần nhất, bỏ ngày lễ.
- **Chỉ chấm trên cái app thấy được:** WAPE của min(dự báo; số ghế đã chạy) so với số vé thật, vì khung bán hết chỉ cho biết "nhu cầu ≥ số ghế". So thẳng nhu cầu với số vé sẽ phạt mô hình đúng lúc nó đúng. Ví dụ Tết: dự báo 54 khách, xe 22 chỗ bán hết 22 vé.
- **Kèm thước đo quyết định:** % khung bán hết được báo trước; cờ tăng cường bắt được và báo đúng, so với các khung có số vé > 90% ghế xe chuẩn.
- **Khối "Tết vừa qua":** học tới Chủ nhật gần nhất cách Tết ít nhất 3 tuần, dự báo 35 ngày (`TET_BLOCK_DAYS`), chấm cùng cách; có biểu đồ theo từng chuỗi.
- **Kết quả trên DB thật ngày 2026-10-22:**
  - 8 tuần cuối: sai số số vé 16,06%, SN4 sạch 17,54%;
  - Tết 2026: 19,83%, SN4 sạch 35,92%.
  - Nếu mô hình **thua**, màn hình cũng nói thẳng.

### 16.6. Hiệu năng và bộ nhớ
- Đọc qua projection 4 cột `TripRepository.findDemandHistoryByStatus(...)`, không nạp entity `Trip`.
- Một lần khớp (15 chuỗi × ~1.400 ngày) mất ~0,2–0,6 s; phần tự chấm điểm (9 lần khớp) mất ~2–3 s.
- **Nhớ trong bộ nhớ:** mỗi lần gọi vẫn đọc lại lịch sử. Đầu vào của mô hình giống hệt lần trước thì dùng lại kết quả; khác dù một vé thì khớp lại. Không cron, không bảng mới. Lần mở đầu tiên sau khi khởi động app, hoặc sau khi dữ liệu đổi, là lần chậm nhất.

### 16.7. Giới hạn phải nói rõ
- **Dữ liệu lịch sử là MÔ PHỎNG** (sinh bằng profile `backfill`, xem `setup_guide.md` §4.3). Trang tự hiển thị cảnh báo này. Số liệu minh họa *phương pháp*, không phải kết quả kinh doanh thật.
- Bộ dữ liệu **cũ dần** nếu không chạy bổ sung; trang hiển thị nó đã cũ bao nhiêu ngày.
- Đây là **thống kê, không phải máy học**: hồi quy Poisson viết tay bằng Java, không thêm thư viện (Non-Goal §4).
- Chỉ dự báo theo tuyến × khung giờ; không có chiều theo trạm, loại xe hay độ nhạy giá.
- Lịch ngày lễ chỉ phủ tới **31/12/2032**; dự báo dừng ở đó và màn hình cảnh báo khi 90 ngày xem trước chạm mốc này.
- **So với LightGBM và Prophet** (chỉ bằng Python, ngoài app — `forecast_discussion.md` §17): trên dữ liệu của app mô hình tốt hơn cả hai ở mọi tầm và mọi dịp Tết, vì chỉ nó xử lý khung bán hết; trên dữ liệu thật Hồng Kông, LightGBM tốt hơn ở ngày thường và ở Tết thứ ba. Phải nói đủ cả hai vế.

---

## 17. Module: Đề xuất thay thế phương tiện (Vehicle Replacement) — `VehicleReplacementController` (`/admin/analytics/vehicle-replacement`)

Bước 1 của Phase 7. Trả lời *"chiếc nào trong đội đáng cân nhắc thay trước?"* — **khác hẳn** câu mà dải "Cảnh báo bảo dưỡng" trên Dashboard (mục 14.2) đang trả lời. Chỉ đọc: không đổi trạng thái xe, không loại xe nào khỏi điều phối.

### 17.1. Cấu trúc
- **Controller:** `VehicleReplacementController` — 1 `GET`, không tham số. Chỉ inject Service.
- **Service:** `VehicleReplacementService` — `@Transactional(readOnly = true)`, inject `BusRepository` và `IncidentRepository`.
- **DTO:** `VehicleReplacementDto` (một xe trong bảng xếp hạng), `VehicleReplacementViewDto` (toàn màn hình, kèm các số mô tả chất lượng tín hiệu).
- **Template:** `admin/vehicle-replacement.html`.
- Một truy vấn projection mới: `IncidentRepository.countIncidentsPerBusAndType(...)` trả `(busId, loại, số lượng)`.

### 17.2. Vì sao KHÔNG chấm điểm trên `kmSinceLastMaintenance`
Đây là chỗ dễ làm sai nhất. Trường đó là hiệu `odometer - lastMaintenanceOdometer` nên **reset sau mỗi lần bảo dưỡng**: xe chạy 800.000 km đã bảo dưỡng 50 lần vẫn đọc ra số nhỏ. Nó trả lời *"tới hạn bảo dưỡng chưa?"*, không phải *"đã cũ chưa?"*. Và câu hỏi thứ nhất **đã được trả lời rồi** bởi `DashboardService.buildMaintenanceAlerts()`. Dùng lại nó ở đây sẽ là giao lại một tính năng cũ dưới tên mới.

Module này vì thế dùng `odometer` — con số **không bao giờ reset** — và cố ý **không hiển thị lại** cột `kmSinceLastMaintenance`, để hai câu hỏi không bị trộn vào nhau.

*Bằng chứng hai màn khác nhau thật:* lúc kiểm chứng, Cảnh báo bảo dưỡng liệt kê đúng **2** xe, còn màn này xếp hạng cả **20**; hai xe hạng 2–3 ở đây không hề có mặt bên kia, và chiếc đứng thứ 2 về mức cấp bách bảo dưỡng chỉ đứng thứ **4** về ưu tiên thay thế.

### 17.3. Chỉ đếm sự cố nói lên tình trạng chiếc xe
Trong 5 giá trị `IncidentType`, chỉ **`VEHICLE_BREAKDOWN`** và **`ACCIDENT`** được tính. `ROAD_ISSUE` (kẹt xe, ngập, cấm đường) và `STAFF_ISSUE` (tài xế ốm) không nói gì về phương tiện — đếm chúng nghĩa là xe tốt bị trừ điểm vì hôm đó tắc đường.

Danh sách loại nằm ở tầng service chứ không nhúng vào câu truy vấn, vì "loại nào nói lên tình trạng xe" là quy tắc nghiệp vụ.

### 17.4. Công thức
```
hao mòn    = (odometer - min đội) / (max đội - min đội)      → 0..1
độ tin cậy = số sự cố xe / số sự cố cao nhất đội             → 0..1
điểm       = (0,7 × hao mòn + 0,3 × độ tin cậy) × 100
```
Trọng số 70/30 phản ánh **chất lượng tín hiệu**, không phải tầm quan trọng: odometer là số đo liên tục, có trên mọi xe và phân biệt được từng chiếc; số sự cố thì thưa và rời rạc. Cả hai mẫu số đều có lưới chặn chia cho 0.

### 17.5. Tự khai báo chất lượng tín hiệu
Service tự tính số xe chưa có sự cố nào; khi con số đó chiếm từ một nửa đội trở lên, giao diện hiện cảnh báo rằng nửa "độ tin cậy" không phân biệt được ai với ai và thứ hạng thực chất do số km quyết định. Đây là số liệu tính ra, không phải câu chữ viết cứng.

### 17.6. Giới hạn có chủ đích
- **Điểm là tương đối trong đội xe hiện tại**, nên xe đứng đầu luôn đạt điểm cao nhất kể cả khi cả đội còn mới. Đây là **thứ tự ưu tiên xem xét**, không phải phán quyết phải thay.
- **Không có ngưỡng tuyệt đối** ("trên X km thì thay") vì hệ thống không có dữ liệu nào biện minh cho một con số như vậy — `Bus` không có năm sản xuất, ngày mua, hay lịch sử chi phí sửa chữa.
- **Không tính được tổng chi phí sở hữu**: cần entity `MaintenanceRecord` (ngày, chi phí, hạng mục), là stretch goal cố ý để ngoài Phase 7 nhằm không phải đổi schema.
- Xe đang sửa chữa **vẫn được xếp hạng**: đang phải sửa là thông tin đáng cân nhắc khi bàn thay xe, không phải lý do loại khỏi danh sách.

---

## 18. Module: Đề xuất tăng cường (Recommendation Engine) — `RecommendationController` (`/admin/analytics/recommendation`)

Bước 2–3 của Phase 7; chuyển sang đơn vị nhu cầu ở GĐ6 của đợt thiết kế lại dự báo (2026-10-23, QĐ-17 trong `forecast_decisions.md`). Trả lời *"khung giờ nào sắp tới được dự báo đông, cần thêm mấy chuyến, mỗi chuyến thêm chạy bằng xe + tài xế nào, chở thêm được bao nhiêu khách, lãi hay lỗ bao nhiêu?"*. Là **người điều phối**, không phải bộ dự báo hay bộ luật: nó ghép nối Dự báo (mục 16) + Chọn tài nguyên (`TripService`) + Cổng ràng buộc (Phase 3). Chỉ đọc: không tạo chuyến, không phân công ai.

### 18.1. Cấu trúc
- **Controller:** `RecommendationController` — 1 `GET`, không tham số. Chỉ inject Service.
- **Service:** `RecommendationService` — `@Transactional(readOnly = true)`, inject `ForecastService`, `TripService`, `RouteRepository`, `TripRepository`, `CostParameterService`, `BusRepository` (bến nhà của đội xe, CT7).
- **Phép tính tiền:** `service/LoopEconomics` (route pairs CT7, package-private, không đọc DB) — chi phí một lượt, giá vé lịch sử, chuyến đã có theo khung, tiền của lượt đi kèm. Dùng chung với What-if (mục 19).
- **DTO:**
  - `RecommendationCardDto`: một chuyến thêm — khung, nhu cầu và xe chuẩn, "chuyến thêm k/(N − 1)", số chuyến và số ghế khung đã có (hay "giả định 1 xe chuẩn"), xe, tài xế, số khách, giá vé, tiền riêng của chuyến thêm (`tripRevenue`, `tripCost`), **lượt đi kèm** (`CompanionLeg`: loại `LoopLegKind`, tuyến, giờ, xe, tài xế, khách, tiền), doanh thu / chi phí / lợi nhuận **cả vòng**;
  - `RecommendationViewDto`: toàn màn hình — số khung đông, số chuyến thêm còn thiếu, số chuyến thêm đã có trong hệ thống (`alreadyInSlotCount`), số thẻ đủ điều kiện / thiếu tài nguyên / có lãi / lỗ dự kiến, độ tươi dữ liệu dự báo, tham số chi phí đang dùng;
  - `RecommendationStatus`: `RECOMMENDED` (màn hình ghi "Đủ điều kiện") / `STALE` / `NO_RESOURCE`.
- **`AvailabilityContext`:** lịch nạp sẵn một lần (mục 18.7), có `reserve()` để giữ chỗ tạm (mục 18.5). ~~`release()` để trả một lượt giữ chỗ thử (CT7)~~ — bỏ ở CT7c, vì cả vòng được kiểm một lần trước khi giữ chỗ. Từ CT7d context giữ cả sổ km đã cam kết (chuyến chưa xong trong DB + chuyến giữ chỗ), `committedKm(xe, từ, tới)`.
- **Template:** `admin/recommendation.html`.
- Truy vấn projection trên `TripRepository`: `findPriceHistoryByStatus(...)` (giá vé lịch sử), `findScheduleForAvailability(...)` (nạp lịch một lần cho preload), `findSlotSeatsBetween(...)` (tuyến, giờ đi, số ghế của chuyến chưa hủy — CT7).

### 18.2. Dây chuyền
```
buildForecast() [gọi ĐÚNG 1 lần]
   → mỗi ForecastPointDto có needsReinforcement: (tripsNeeded − số chuyến đã có trong khung) chuyến thêm
        (khung chưa có chuyến nào = 1 xe chuẩn giả định — CT7, cách 2a)
   → mỗi chuyến thêm: lãi CẢ VÒNG kỳ vọng nếu chạy xe chuẩn, với lượt đi kèm theo kế hoạch
        (khách tràn × giá vé, cộng lượt đi kèm, trừ chi phí hai lượt — CT7, PA-B)
   → xét lần lượt theo lãi cả vòng kỳ vọng giảm dần:
        dựng Trip TẠM (tuyến + ngày + khung giờ, giống createExtraTrip())
        → chọn CẢ VÒNG một lần, một xe + một tài xế (CT7c, TripService.selectLoop) trên AvailabilityContext:
          rời bến nhà → "về ngay" (khung chiều ngược sớm nhất cả vòng chạy được);
          về bến nhà → xe đứng sẵn ở bến xa thì "không cần" (một lượt), không thì "đưa xe tới trước";
          tuyến không có chiều ngược → chỉ chuyến thêm, "tính như về rỗng"
        → số khách = khách tràn rơi vào ghế của xe được chọn, sau ghế thật đã có của khung
        → không xếp được cả vòng → NO_RESOURCE; được → cổng dry-run (Phase 3) cho TỪNG lượt
        → qua cổng: giữ chỗ cả vòng (xe, tài xế, km)
   → thẻ RECOMMENDED / STALE / NO_RESOURCE, hiển thị theo lãi cả vòng giảm dần
```

### 18.3. Không biết ngưỡng 0,90
Engine đọc `needsReinforcement` và `tripsNeeded` của dự báo (mục 16.3), và hỏi `ForecastService.extraTripPassengers()` một chuyến thêm chở được bao nhiêu khách. Ngưỡng 0,90 và phân phối nhu cầu đều thuộc về dự báo; engine không giữ con số nào của riêng nó. Đây là cách "dùng lại ngưỡng" đúng nghĩa: tiêu thụ **quyết định**, không tiêu thụ **con số**.

### 18.4. Một chuyến thêm chở bao nhiêu khách (G6-1)
Chuyến thêm chỉ chở khách **tràn**: phần nhu cầu mà xe chuẩn và các chuyến thêm trước nó không chở hết. Nhu cầu của một ngày là một phân phối — nhị thức âm quanh con số dự báo, với độ phân tán mà mô hình học được ở bước EM — nên số khách tràn là một **kỳ vọng**:
- EO(c) = E[(nhu cầu − c)⁺]: số khách kỳ vọng không có chỗ khi khung chỉ có c ghế (`SlotDemandModel.expectedOverflow`, đối chiếu với scipy);
- chuyến thêm thứ k chở EO(ghế trước nó) − EO(ghế trước nó + ghế của nó), với ghế trước nó = xe chuẩn + các chuyến thêm trước nó trong khung;
- ghế của một chuyến = sức chứa xe được chọn; chưa chọn được xe thì tính bằng xe chuẩn, để thẻ vẫn cho biết chuyến đó đáng giá bao nhiêu.

Ví dụ tuyến 1, 06:00, 23/10/2026: dự báo 20,1 khách, xe chuẩn 22 chỗ. Phép trừ "nhu cầu − ghế" ra 0; cầu nối cũ của GĐ5 coi như chuyến thêm chở đầy 20 khách; tính theo phân phối thì có ngày tới 25 người, và trung bình chuyến thêm chở khoảng 1,2 khách.

Tiền:
- doanh thu = số khách × giá vé của chuyến `COMPLETED` gần nhất cùng (tuyến, giờ khởi hành), lấy qua projection scalar, không nạp entity `Trip`;
- chi phí = nhiên liệu/km × quãng đường + lương/giờ × thời lượng × số tài xế, theo `CostParameters` (Admin cấu hình);
- lợi nhuận = doanh thu − chi phí, **có thể âm**. Với giá và chi phí hiện tại, một chuyến thêm cần khoảng 7 khách tràn mới hòa vốn **một chiều**, và khoảng **14** khách mới hòa vốn **cả vòng** (từ CT7).

### 18.4b. Mỗi thẻ là một vòng (route pairs CT7, QĐ-22, PA-B)
Xe tăng cường rời bến nhà thì phải về; xe ở đầu kia thì phải được đưa tới. Thẻ = chuyến thêm + **lượt đi kèm** trên tuyến chiều ngược (suy bằng đảo bến, đúng một tuyến), đi cùng giờ một chuyến thường lệ (06/12/18), chở phần khách còn tràn của khung đó **sau khi** khung đã đủ số chuyến nó cần (nên thường gần 0 khách):
- **Từ CT7c (2026-11-23, CM-24 cách PA-A) cả vòng chọn MỘT LẦN cho MỘT xe và MỘT tài xế** (`TripService.selectLoop`), bằng chính các luật của hai hàm chọn một chuyến áp cho cả khối: xe rảnh từ 1 giờ trước lượt đầu tới 1 giờ sau lượt cuối, tài xế ±30 phút (xe và kíp chờ nhau ở bến xa); vị trí xét cả khối như một lượt bến nhà → bến nhà; giờ lái mỗi lượt cộng vào ngày khởi hành của nó, ≤ 8 giờ/ngày; bảo trì tính km mọi lượt. Không xếp được cả vòng → thẻ "thiếu tài nguyên". Trước CT7c mỗi lượt chọn riêng, nên người ở bến nhà mà chuyến kế tiếp cũng đi từ bến nhà bị loại khỏi chuyến thêm rời bến nhà (CM-24: bản sao DB thật sau "Tạo lịch" cả tuần chỉ 2/25 thẻ đủ điều kiện).
- **Về ngay:** chuyến thêm rời bến nhà → về bằng khung chiều ngược **sớm nhất** trong 2 ngày mà **cùng xe và cùng tài xế** chạy được cả vòng. Ví dụ Miền Đông → Đà Lạt 06:00, tới 12:00; tài xế duy nhất đã lái 6 giờ nên 18:00 bị luật 8 giờ loại, xe về lúc 06:00 sáng hôm sau.
- **Đưa xe tới trước:** chuyến thêm về bến nhà mà bến đi không có xe rảnh → xe và tài xế lên trước bằng khung chiều đi **muộn nhất** còn kịp (trong 2 ngày trước, không trước lúc xem), rồi chạy chuyến thêm về. Trước CT7 các thẻ này "thiếu tài nguyên".
- **Không cần:** xe đang ở bến xa, chuyến thêm đưa nó về đúng bến nhà → cả vòng một lượt.
- **Tính như về rỗng:** chỉ còn khi tuyến không có đúng một chiều ngược → cộng chi phí một lượt, 0 tiền vé. *(Trước CT7c: cả khi trong 2 ngày không xếp được lượt về.)*
- Hai thẻ ngược chiều không được ghép thành một vòng (để CT9). ~~Xe của lượt về do máy chọn (thường chính là xe vừa tới).~~ Từ CT7c lượt về luôn là chính xe và chính tài xế đó.
- **Trên DB thật ngày 2026-11-22** (chân trời 23–29/11): 25 thẻ — 22 đủ điều kiện (trước CT7, cùng dữ liệu: 19), 3 thiếu (6); 3 có lãi · 22 lỗ dự kiến (trước: 7 · 18). Lượt đi kèm: 10 về ngay, 10 đưa xe tới, 3 không cần, 2 về rỗng. Phép kiểm độc lập 41 lượt giữ chỗ: 0 trùng giờ, 0 đứt chuỗi vị trí, 0 ngày quá 8 giờ; chi phí cả vòng khớp phép tính tay ở 22/22 thẻ.

### 18.5. Mỗi chuyến thêm một thẻ, giữ chỗ giữa các thẻ (G6-2, G6-3, G6-4)
- Khung cần N chuyến có N − 1 thẻ, ghi "chuyến thêm k/(N − 1)", mỗi thẻ có doanh thu biên của riêng nó. Dịp Tết, chuyến thêm thứ hai của một khung có thể lỗ trong khi chuyến thứ nhất lãi.
- **Thứ tự xét:** lãi kỳ vọng tính với xe chuẩn, giảm dần — lúc đó chưa chọn xe. Từ CT7 là lãi **cả vòng** với lượt đi kèm theo kế hoạch (xe dự phòng giả định ở bến nhà). Trong một khung, chuyến thêm sau chở ít khách tràn hơn chuyến trước, nên các chuyến của một khung luôn được xét theo thứ tự 1, 2, …
- **Khung đã có chuyến** (CT7, cách 2a): khung cần N chuyến và đã có M chuyến chưa hủy (thường lệ, tăng cường của job, tạo tay; 06:30 thuộc khung 06:00) thì chỉ có N − M thẻ, đánh số tiếp ("chuyến thêm 2/2" khi đã có một chuyến thêm); khách tính sau ghế thật của M chuyến đó. Khung chưa có chuyến nào coi như 1 xe chuẩn.
- **Giữ chỗ tạm:** thẻ qua cổng thì xe + tài xế của nó được thêm vào `AvailabilityContext` như một chuyến `PENDING_APPROVAL` (trạng thái của chuyến tăng cường mới tạo). Các luật sẵn có của `TripService` coi xe, tài xế đó là bận và cộng giờ lái của chuyến, nên thẻ sau không chọn trùng xe, trùng tài xế hay vượt 8 giờ lái. `TripService` không đổi một dòng. Chuyến xét trước được giữ xe trước, nên khi thiếu xe, chuyến đáng chạy nhất có xe.
- **Mọi chuyến thêm đều có thẻ**, kể cả chuyến lỗ: thẻ lỗ mang nhãn "lỗ dự kiến", phần tóm tắt ghi "X chuyến có lãi · Y chuyến lỗ dự kiến". Ngưỡng 90% vẫn là định nghĩa duy nhất của "cần tăng cường"; chạy hay không do Admin quyết. Trạng thái `RECOMMENDED` hiện là "Đủ điều kiện" — nó nói chuyến **chạy được**, không nói chuyến có lãi.
- **Hiển thị** theo lợi nhuận giảm dần (với xe được chọn), rồi ngày, tuyến, giờ, thứ tự chuyến thêm.
- Trước GĐ6 mỗi thẻ chọn độc lập: 41 thẻ của tuần 23–29/10/2026 dùng chung 2 xe và 1 tài xế, người này có 4 chuyến cùng khởi hành 06:00 ngày 23/10. Màn hình chỉ cảnh báo "trùng khung"; cảnh báo đó đã bỏ.
- **Trên DB thật ngày 2026-10-23** (chân trời 24–30/10): 41 khung đông, 41 thẻ, cả 41 đủ điều kiện, dùng 5 xe và 9 tài xế, không trùng xe, không trùng tài xế, nhiều nhất 6 giờ lái/người/ngày; 4 chuyến có lãi · 37 lỗ dự kiến. Số khách và tiền của từng thẻ khớp phép tính Python độc lập tới từng đồng.

### 18.6. Thẻ tính lại mỗi lần xem, không lưu DB (chốt của chủ dự án)
Không entity mới, không ghi, không tạo chuyến — nhất quán với các màn Decision Support khác. Chuyến giữ chỗ chỉ sống trong `AvailabilityContext` của một lần xem. Hệ quả đã ghi rõ: `STALE` gần như không xuất hiện trong mô hình này (chọn và cổng chạy sát nhau trên cùng một ảnh chụp), nhưng vẫn giữ để trung thực khi cổng thật sự trượt và làm lưới an toàn nếu logic chọn/validate về sau lệch nhau. Cổng validation cuối chạy **SQL trực tiếp** (độc lập với dữ liệu preload) — tái xác nhận đúng khuôn `confirmAutoAssignedTrip`; vì vậy nó không thấy chuyến giữ chỗ, và việc tránh trùng giữa các thẻ là của bước chọn.

### 18.7. Tối ưu hiệu năng bằng preload — luật vẫn một nguồn
Tái dùng `findBestAvailableDriver` cho từng thẻ khiến trang mất ~18,7s (mỗi thẻ quét N tài xế × truy vấn giờ/bận). Thêm `AvailabilityContext` (class **chỉ chứa dữ liệu**) nạp toàn bộ lịch liên quan **một lần**, cùng các overload nhận `ctx` trên `findBestAvailableBus/Driver` và ba leaf (`isBusBusy`, `isDriverBusyInWindow`, `getDrivingHoursForDate`): `ctx == null` → SQL như cũ (đường phân công **không đụng tới**); `ctx != null` → xét trên dữ liệu preload. Kết quả lúc ship Phase 7 **~0,97s (≈19×)**, nội dung **byte-identical**. Luật tính giờ tách vào `sumDrivingHours(...)` (một chỗ); predicate giao-khoảng/vai-trò là phép toán nền tảng, có test `TripServiceAvailabilityContextTest` chốt Java ≡ SQL ở các ca biên, và (từ GĐ6) chốt rằng một chuyến giữ chỗ được chính các luật đó nhìn thấy.

### 18.8. Giới hạn có chủ đích
- ~~**Lịch chạy thường lệ của những ngày tới chưa có trong DB** (dữ liệu mô phỏng dừng ở ngày cuối có dữ liệu), nên xe và tài xế của chuyến chính không bị trừ: một thẻ có thể chọn đúng chiếc xe sẽ chạy chuyến chính. Có từ Phase 7, GĐ6 giữ nguyên.~~ **Từ CT6 (2026-11-19)** lịch thường lệ được tạo ở `/admin/timetable` (§20); context của màn này nạp chuyến chính như mọi chuyến khác, nên xe và kíp của chúng là bận (DB thật: 18 thẻ đủ điều kiện / 7 thiếu → 17 / 8). Ngày nào chưa bấm "Tạo lịch" thì vẫn như cũ. Từ CT7 số ghế của chuyến chính cũng được trừ (mục 18.5).
- ~~**Lịch phủ cả tuần thì hết tài xế cho chuyến thêm** (CM-24, mở):~~ **Đã sửa ở CT7c (2026-11-23):** chọn cả vòng một lần (mục 18.4b). Ghi chép cũ: trên bản sao DB thật sau "Tạo lịch" 27/11–03/12 chỉ còn 1/25 thẻ đủ điều kiện, cả bản trước CT7. Lịch gán phụ xe cho mọi chuyến, và luật vị trí hai phía xét riêng chuyến thêm, nên người rảnh ở Miền Đông mà chuyến kế tiếp lại đi từ Miền Đông bị loại — dù lượt về của vòng sẽ đưa họ về kịp. Đề xuất "chọn cả vòng một lần", chưa làm.
- ~~Chờ ở bến xa chưa tốn đồng nào.~~ Từ CT9 (2026-11-25) vòng giữ xe có tiền chờ = (lương chờ × số tài xế + phí xe nằm bến) × giờ chờ thêm ÷ 24 (CM-8). Vòng tăng cường không có phụ xe (QĐ-24) nên không có lương phụ xe.
- **Chậm theo số thẻ:** mỗi thẻ chọn xe, chọn tài xế và qua cổng SQL (~0,1 giây mỗi thẻ). Đo ngày 2026-10-23: 4,9–6,0 giây với 41 thẻ; tuần Tết số thẻ có thể gấp đôi.
- Luật "sắp tới hạn bảo dưỡng" xét km của **từng chuyến riêng lẻ**, không cộng dồn các chuyến giữ chỗ của cùng một xe — giống hệt khi Admin tự xếp nhiều chuyến tương lai cho một xe.
- MVP một tài xế chính: mọi tuyến dự báo được đều ≤ 8 giờ; chuyến dài cần tài xế phụ / phụ xe nằm ngoài bước này.
- `STALE` gần như không xuất hiện (mục 18.6).

---

## 19. Module: Mô phỏng kịch bản (What-if) — `WhatIfController` (`/admin/analytics/what-if`)

Phase 8; chuyển sang đơn vị nhu cầu ở GĐ6 của đợt thiết kế lại dự báo (2026-10-23, QĐ-17). Trả lời *"nếu thêm/bớt xe hay tài xế, nhu cầu tăng hay giảm, giá nhiên liệu hay lương đổi, thì đội xe phục vụ được bao nhiêu chuyến thêm cần thiết, với chi phí và lãi bao nhiêu?"*. Thành phần Decision Support cuối cùng: Dự báo (mục 16) → Đề xuất (mục 18) → What-if. Chỉ đọc.

### 19.1. Cấu trúc
- **Controller:** `WhatIfController` — 1 `GET`, nhận năm cần gạt qua query param: `deltaBuses`, `deltaDrivers` (có thể âm), `demandFactorPercent` (%, kẹp 50–300), `fuelCostPerKm`, `driverWagePerHour` (để trống = dùng cấu hình). Chỉ inject Service.
- **Service:** `WhatIfSimulationService` — `@Transactional(readOnly = true)`, inject `ForecastService`, `BusRepository`, `DriverRepository`, `RouteRepository`, `CostParameterService`, `TripRepository`.
- **DTO:** `WhatIfScenarioDto` (cần gạt), `WhatIfOutcomeDto` (một cột kết quả), `WhatIfViewDto` (hai cột + cách suy năng lực + độ tươi dữ liệu), `WhatIfBottleneck` (nút thắt: không / xe / tài xế / cân bằng).
- **Template:** `admin/what-if.html`.

### 19.2. Hai cột cạnh nhau
- **Hiện trạng:** xe `READY` thật, tài xế đang hoạt động, nhu cầu 100%, chi phí đang cấu hình.
- **Kịch bản:** áp các cần gạt. Ghi đè chi phí **chỉ sống trong phiên mô phỏng**, không bao giờ lưu (màn `/admin/cost-parameters` vẫn là nơi cấu hình duy nhất).

### 19.3. Năng lực: mô hình đếm, không phải phân công
- Số chuyến một xe chạy được mỗi ngày = cửa sổ vận hành ÷ (thời lượng chuyến trung bình + 1 giờ chuẩn bị xe). Cửa sổ và thời lượng lấy từ chính các tuyến trong dự báo; 1 giờ chuẩn bị là `BUS_PREP_BUFFER_HOURS` của `TripService`, khai báo lại kèm chú thích trỏ nguồn. Trên DB thật: 15 giờ ÷ (3 + 1) giờ = 3,75 chuyến/xe/ngày.
- Trần theo tài xế = số tài xế × 8 giờ ÷ thời lượng chuyến trung bình. Năng lực mỗi ngày = cái nhỏ hơn trong hai trần; bên nhỏ hơn là nút thắt.
- **Trừ lịch đã có (LD-14, 2026-12-25, lỗi #50):** năng lực cho chuyến thêm của một ngày = max(0, năng lực mỗi ngày − số chuyến đã có trong lịch ngày đó). Khung dự báo chưa có chuyến tính là một. Có ngày không chạy nổi cả lịch đã có thì màn báo thẳng và nêu nút thắt.
- **Không** gọi `selectBestAvailableBus/Driver`, không giữ chỗ, không kiểm trùng lịch hay bảo trì từng xe — tính khả thi cụ thể chỉ được xác nhận ở màn Đề xuất (mục 18). Màn hình nói rõ điều này.

### 19.4. Nhu cầu tính bằng số khách (G6-5)
- Nhu cầu kịch bản = nhu cầu dự báo × hệ số, **không kẹp**.
- Số chuyến thêm cần = Σ (số chuyến cần − số chuyến đã có trong khung), với số chuyến cần tính bằng chính `ForecastService.tripsNeeded()` của màn Dự báo — lớp này không khai báo lại ngưỡng 0,90 — và số chuyến đã có đọc từ DB như màn Đề xuất (CT7, cách 2a; khung chưa có chuyến nào = 1 xe chuẩn). Ở 100%, số chuyến thêm bằng số thẻ màn Đề xuất.
- Trước GĐ6 hệ số nhân vào tỉ lệ lấp đầy **đã kẹp** ở 100%, nên một khung cần 1,5 xe thành "100% × 0,7 = 70%": ở 70% nhu cầu màn báo 0 khung đông, trong khi tính theo số khách còn 2 chuyến thêm.

### 19.5. Độ phủ đối chiếu theo từng ngày (lỗi #7)
Số chuyến thêm phủ được = ⌊Σ theo ngày của min(số chuyến thêm cần trong ngày, năng lực còn lại của ngày đó)⌋. Năng lực nhàn rỗi của ngày vắng không chuyển sang ngày cao điểm được — một xe rảnh hôm thứ Ba không chạy hộ chuyến thứ Bảy. Đây là sửa chữa của lỗi #7 (`current_bugs_found.md`); công thức gộp cũ báo "đủ năng lực" cả khi đội xe chỉ còn một tài xế.

### 19.6. Tiền của kế hoạch phủ được
- Mỗi chuyến thêm (xe chuẩn của tuyến) chở khách tràn rơi vào ghế của nó, như mục 18.4; doanh thu và chi phí làm tròn tới đồng **từng chuyến**, cùng cách màn Đề xuất, nên ở 100% nhu cầu và khi các thẻ đều chạy xe chuẩn thì tiền của hai màn bằng nhau.
- **Tiền cả vòng** (CT7, CM-7 = W1): mỗi chuyến thêm cộng lượt đi kèm **theo kế hoạch** — xe dự phòng giả định ở bến nhà, nên chuyến thêm rời bến nhà thì về ngay bằng khung chiều ngược sớm nhất, chuyến thêm tới bến nhà thì xe được đưa tới bằng khung muộn nhất còn kịp — cùng `LoopEconomics` với màn Đề xuất. Khi xe thật đi đúng kế hoạch, tiền hai màn bằng nhau (`RecommendationLoopTest`). DB thật ngày 2026-11-22: chi phí 44,05 → 88,1 triệu, lãi −8,46 → −51,44 triệu; "chỉ chạy chuyến có lãi" 7 → 1 chuyến.
- Kế hoạch phủ được chọn theo từng ngày: trong mỗi ngày lấy chuyến có lãi kỳ vọng cao trước — cùng thứ tự màn Đề xuất dùng để giữ xe.
- Dòng **"Nếu chỉ chạy chuyến có lãi"**: trong kế hoạch phủ được, bao nhiêu chuyến có lãi và tổng lãi của riêng chúng. Không có dòng này, một con số "lỗ" của cả kế hoạch dễ bị đọc thành "tăng cường là lỗ".
- **Trên DB thật ngày 2026-10-23** (13 xe, 33 tài xế, 48,8 chuyến/ngày): ở 100% cần 41 chuyến thêm, phủ cả 41, lỗ 19,1 triệu, còn nếu chỉ chạy 4 chuyến có lãi thì lãi 1,75 triệu; ở 70% cần 2 chuyến (trước GĐ6 màn báo 0); ở 150% cần 103 chuyến cho 100 khung, lãi 28,6 triệu. Mọi con số khớp phép tính độc lập tới từng đồng.

### 19.7. Giới hạn có chủ đích
- Mô hình **tổng hợp**: không phân công, không kiểm trùng lịch, loại xe, bằng lái hay bảo trì từng xe.
- Năng lực đếm theo ngày nên vẫn lạc quan: không thấy xe đang ở bến khác hay bận đúng giờ đó; màn hình ghi rõ. *(Tới 2026-12-25 nó còn chưa trừ lịch thường lệ — LD-14.)*
- Tiền tính với **xe chuẩn** và lượt đi kèm **theo kế hoạch**; màn Đề xuất tính với xe thật được chọn và lượt đi kèm thật, nên hai màn chỉ bằng nhau khi các thẻ đều chạy xe chuẩn và đi đúng kế hoạch (không bằng khi có xe rảnh đang ở bến xa, hay luật 8 giờ đẩy lượt về sang hôm sau).
- Độ phủ vẫn tính mỗi chuyến thêm là **một** lượt xe, dù vòng của nó chạy hai lượt (W1 giữ nguyên năng lực); màn ghi rõ.
- Δxe quy ra ghế bằng sức chứa trung bình đội xe; không chọn được loại xe thêm vào.

---

## 20. Module: Lịch thường lệ (route pairs CT6, 2026-11-19) — `AdminTimetableController` (`/admin/timetable`)

Quyết định: QĐ-20, QĐ-22, CM-4, CM-6, CM-14, CM-17…CM-22 (`route_pairs_decisions.md`).

### 20.1. Thành phần
- `domain/RegularTimetable`: `DEPARTURE_HOURS = [6, 12, 18]`, `DEFAULT_ROUTE_IDS = "2,12,5,13,10,11"`, `ROUTE_IDS_PROPERTY` (khoá `backfill.route-ids`). Bộ sinh lịch sử dùng lại cả hai (`HistorySimulation.DEPARTURE_HOURS`, `HistoricalDataBackfill.routeIds`) — một nguồn cho lịch sử và lịch thật (CM-4).
- `RouteService.reverseRoutesOf(route, routes)` (static, không đọc DB): tuyến đi từ bến đến của route về bến đi của nó, suy từ trạm dừng (CM-6).
- `service/RegularTimetableService`: `overview()` (trang), `generate(from, days)` (nút "Tạo lịch") và `generateWaiting(from, days)` (bước lịch của job đêm) — một transaction mỗi lần, một lần một lúc (§20.3, lỗi #42); `unplannedDays(from, days)`: các ngày chưa có chuyến chính nào, để job đêm xếp bù từng ngày cùng `ForecastLoopService.addLoops(now, lastDay)` (LD-11).
- `TripService`, mục "LỊCH THƯỜNG LỆ": `buildTimetableContext`, `assignRegularTrip` (= `autoAssignResources(trip, ctx)`), `reserveRegularTrip`, `travelingFlagExplained` (dùng chung với `validateBusForTrip`); mục cuối "BẢO TRÌ TRONG LỊCH" (CT7d): `planDueMaintenance`, luật R1–R5.
- `dto/MaintenancePlanDto` (CT7d): một ngày bảo trì dự kiến của một xe, cho kết quả lần bấm và danh sách trên trang.
- `TripRepository.findMainTripDeparturesBetween(routeIds, from, to)`: (tuyến, giờ đi) của mọi chuyến **không** tăng cường, mọi trạng thái.
- `RecommendationService.loadLatestPrices()` mở từ `private` thành package-private để lịch dùng **cùng** giá với màn Đề xuất (CM-20).
- `dto/RegularTimetableViewDto`, `dto/RegularTimetableRunDto`; `templates/admin/timetable.html`; nút "Lịch Thường Lệ" trên trang Quản lý chuyến (`trip-list.html`; trước 2026-12-03 là một ô trên `dashboard.html`).

### 20.2. Chọn tuyến (`plan()`)
- Lượt 1, từng tuyến trong cấu hình: có trong DB; có `estimatedDuration`; có **đúng một** tuyến chiều ngược; tuyến đó cũng trong cấu hình.
- Lượt 2: giữ tuyến khi tuyến chiều ngược của nó cũng qua lượt 1 — lịch theo cặp, không chạy một chiều.
- Tuyến bị loại hiện trên trang kèm lý do.

### 20.3. `generate(from, days)`
- Đầu vào: `from` ≥ hôm nay; `1 ≤ days ≤ MAX_DAYS (46 = hôm nay cộng 45 ngày)`; mặc định 45 (= `ForecastService.FORECAST_HORIZON_DAYS`); trước LD-1 là 14 và 7. Sai → `IllegalArgumentException`, controller hiện flash "Lỗi: …".
- Mọi khung (tuyến × ngày × giờ) xếp theo giờ đi, cùng giờ thì theo id tuyến (CM-19). Mỗi khung:
  1. đã qua giờ → bỏ qua (`skippedPast`);
  2. đã có chuyến chính — không tăng cường, cùng tuyến, cùng ngày, cùng giờ (06:xx), mọi trạng thái kể cả `CANCELLED` → bỏ qua (`skippedExisting`, CM-18);
  3. chưa có giá vé lịch sử của (tuyến, giờ) → bỏ qua (`skippedNoPrice`, CM-20);
  4. (CT7d) `planDueMaintenance`: đặt ngày bảo trì cho xe tới hạn theo lịch (§20.4b);
  5. `assignRegularTrip` trên context lập lịch → nếu được: số ghế = sức chứa xe (`TripService.seatCapacityOf`), cổng dry-run xe rồi nhân sự, qua thì `createManualTrip` (`ACTIVE`, `saleOpenedAt`) và `reserveRegularTrip` (context thấy chuyến này: bận, giờ lái, vị trí, km);
  6. không được (không xe/kíp đứng ở bến đi, hay cổng từ chối) → lưu chuyến `PENDING_APPROVAL` không xe, số ghế tạm = xe chuẩn của tuyến, kèm lý do trong kết quả (CM-17).
- Cổng chạy bản dry-run trước vì `createManualTrip` ném exception khi từ chối, mà exception đi qua proxy giao dịch sẽ đánh dấu cả lần bấm phải rollback.
- **Một lần xếp một lúc (lỗi #42, sửa 2026-12-22):** mỗi lần xếp đọc một lần, ở đầu, khung đã có chuyến chính và xe, kíp đang rảnh. Hai lần chồng nhau cùng thấy khung trống, nên mỗi khung có hai chuyến chính cùng xe, cùng tài xế (bản sao DB thật 18/12: 36/36 khung). Nay cả hai lối dùng chung khoá `generating` (`ReentrantLock`, app chạy một instance):
  - `generate` (nút): khoá đang bị giữ thì `IllegalStateException` ngay, không tạo gì; controller hiện "Lỗi: Đang có một lần xếp lịch khác…".
  - `generateWaiting` (job đêm): chờ lần kia xong rồi mới xếp, và bỏ qua các khung lần đó đã tạo.
  - Transaction mở và commit TRONG khoá (`TransactionTemplate` ở `generateInTransaction`, không `@Transactional`): proxy commit sau khi hàm trả về, tức sau khi nhả khoá, nên lần chờ kế tiếp có thể đọc trước lúc commit.
  - `timetable.html` khoá nút sau lần bấm đầu ("Đang xếp lịch…"). Đây chỉ là lớp phụ: nó không chặn được nút và job chạy cùng lúc.

### 20.4. Context lập lịch (CM-21)
- `buildTimetableContext(spanStart, spanEnd)` = `buildAvailabilityContext` + `lookAhead(xe được xếp)`. Khoảng nạp dư một ngày sau ngày cuối. *(Trước CT7d: `lookAhead(xe, km đã cam kết)`; nay sổ km nạp ở `buildAvailabilityContext` cho mọi context.)*
- Xe được xếp: `READY`, hoặc `TRAVELING` có chuyến `DEPARTED` giải thích; `REPAIRING` không.
- Km đã cam kết: tổng `route.distanceKm` của các chuyến `PENDING_APPROVAL`/`ACTIVE`/`DEPARTED` của xe, cộng thêm mỗi chuyến vừa xếp (`reserve`). `findBestAvailableBus` cộng nó vào luật bảo trì; từ CT7d tách trước / sau ngày bảo trì dự kiến, cộng quãng về bến nhà (§7.6).

### 20.4b. Ngày bảo trì (CT7d, CM-25 cách M1, 2026-11-23)
- Trước mỗi khung, `TripService.planDueMaintenance(trip, ngày cuối, ctx)` đặt ngày bảo trì cho xe đủ cả năm điều kiện: đúng loại gợi ý của tuyến; đang ở bến nhà = bến đi của khung; chưa có ngày dự kiến nào từ ngày của khung trở đi (LD-5; trước là mỗi xe một ngày); km thật chưa vào vùng cảnh báo, trừ khi trước khung này xe đã có một ngày bảo trì dự kiến; mọi luật khác của máy cho chạy, chỉ luật km chặn.
- Ngày = ngày đầu tiên từ ngày của khung tới hết lần bấm mà xe không chạy chuyến nào và nằm trọn ở bến nhà. Ghi vào xe trong cùng transaction. Ngày đó xe không chạy; từ hôm sau km tính từ 0 (máy, ô chọn, validator). Nhiều ngày M1 < M2 < M3 thì km tính lại sau **mỗi** ngày: km của một chuyến là km các chuyến nằm giữa hai ngày bảo trì quanh nó.
- Xe đang sát / quá hạn theo km thật (xe mẫu 51B-001.16, 51B-001.17) không được đặt: Admin bảo trì và ghi nhận như cũ.
- Trang: bảng "ngày bảo trì vừa xếp" (km tính cả lịch tới hôm đó) trong kết quả lần bấm; thẻ "Ngày bảo trì dự kiến" (mọi ngày đang ghi trên xe, ngày đã qua gắn nhãn); cột "🔧 bảo trì" ở bảng "Đã có lịch".

### 20.4c. Nút "Chia lại ngày nghỉ" (LD-13, 2026-12-25)
- `POST /admin/timetable/share-rest-days` → `shareRestDays()`: dưới khoá `generating`, trong một transaction, gọi `RestDayService.shareRestDays(now, lastDay)`.
- Từng tháng, từng người còn thiếu: tìm những ngày nghỉ thêm được với ít ngày công phải nhường nhất, ưu tiên nghỉ liền, không được thì từng ngày một.
- Nhường theo **lượt đi–về** (rời bến nhà tới lúc về lại bến nhà), nên cả hai người bắt đầu và kết thúc ở bến nhà. Đổi từng chuyến lẻ thì hỏng: ai đã có vòng tăng cường cuối tháng đều mang "chuyến kế tiếp đi từ bến nhà", và luật vị trí loại họ khỏi mọi chuyến lẻ.
- Người thay do `TripService.standInFor` chọn: cùng luật với tài xế của cả vòng, giữ đúng vai, và chính họ cũng phải còn đủ 2 ngày nghỉ.
- Không đụng chuyến trong 72 giờ tới, chuyến tăng cường, chuyến chờ duyệt. Cuối cùng mọi chuyến đã đổi qua lại cổng; hỏng một chuyến thì rollback hết.

### 20.5. Màn hàng chờ và màn Duyệt
- `pending-trips.html`: chuyến không tăng cường mang nhãn "📅 Chuyến thường lệ".
- `approve-form.html`: tiêu đề "Phê duyệt chuyến thường lệ" cho chuyến không tăng cường. Duyệt, từ chối không đổi; từ chối = `CANCELLED`, nên khung đó không bị bấm lại dựng lên.

### 20.6. Test
- `RegularTimetableServiceTest` (11, thêm ca trọn 45 ngày của LD-13): một ngày của cặp ra vòng 2 xe, khung đầu ở bến xa chờ duyệt; bấm lại không tạo gì; chuyến tạo tay / đã hủy giữ khung, chuyến tăng cường thì không; khung không có giá; km cam kết; xe đang chạy hôm nay được xếp, cờ TRAVELING lệch thì không, màn Đề xuất vẫn chỉ xe READY; ghép cặp (không có / hai tuyến ngược / thiếu chiều); trang; đầu vào và khung đã qua giờ.
- `RouteServiceReverseRouteTest` (3, JUnit thuần).
- `TripServiceMaintenancePlanTest` (9, CT7d): lịch đặt ngày bảo trì, xe nghỉ đúng ngày đó, hôm sau chạy lại và qua cổng; xe sát hạn theo km thật không được đặt; quãng về bến nhà; màn Đề xuất cộng km đã xếp; ngày bảo trì chặn cổng và ô chọn, ghi nhận bảo trì xoá ngày; ngày đã qua hết tác dụng; xe vừa bảo trì được máy lấy trước; tạo xe không nhận ngày từ form; km qua context bằng km hỏi DB, trước và sau ngày bảo trì. Test "km cam kết" của `RegularTimetableServiceTest` viết lại theo luật quãng về (xe C 8.800 km nay được đặt ngày bảo trì thay vì đi rồi kẹt ở bến xa).

---

## 21. Module: Kế hoạch cặp tuyến (route pairs CT7, 2026-11-22) — `PairPlanController` (`/admin/analytics/pair-plan`)

Quyết định: QĐ-22 (mức M2), CM-9 (trang mới trong nhóm phân tích) — `route_pairs_decisions.md`. Trả lời ý thầy hướng dẫn: *"nhìn vào là thấy chiều nào được tăng cường, xe lấy từ đâu, đi rồi về thế nào, cả vòng lãi bao nhiêu"*. Chỉ đọc, không tạo chuyến. Khác "Bảng điều hành" (`/admin/dispatch`) — màn chuyển trạng thái chuyến.

### 21.1. Thành phần
- `PairPlanController` — 1 `GET`, tham số `date` (ISO, tùy chọn; ngoài chân trời thì về ngày đầu). Chỉ inject Service.
- `PairPlanService` — `build(date)`: gọi `RecommendationService.buildRecommendations()` **một lần** (cùng thẻ, cùng xe, cùng lượt đi kèm đã giữ chỗ), `ForecastService.buildForecast()` (có cache) và `TripRepository.findPlanTrips(...)` (chuyến chưa hủy của các tuyến có lịch trong ngày, kèm xe). `forecastByPair(series)`: nhóm bảng của màn Dự báo.
- Cặp: các tuyến của `RegularTimetable` (cùng khoá cấu hình với lịch thường lệ và bộ sinh), ghép bằng đảo bến (CM-6); chiều "đi" là chiều rời bến nhà của đội xe.
- `dto/PairPlanViewDto` (tổng quan, bảng từng cặp, khung, hàng xe, ô giờ, lượt), `dto/ForecastPairGroupDto`; `templates/admin/pair-plan.html`; nút ở màn Đề xuất (trước 2026-12-03 còn một ô trên `dashboard.html`), liên kết dưới bảng Dự báo.

### 21.2. Trang
- **Tổng quan 45 ngày, xem từng tuần:** mỗi cặp, mỗi ngày — số chuyến thêm ★ đủ điều kiện, số chuyến thêm chưa xếp được, tổng lãi cả vòng; bấm ngày để xem chi tiết.
- **Bảng một cặp, một ngày:** hai dòng khung (chiều đi / chiều về) ở mỗi giờ 06/12/18 — dự báo, ghế đã có (hay xe chuẩn), "cần N" nếu nóng, số ★; rồi mỗi xe một hàng — các lượt xếp vào cột giờ ("→ đi" / "← về"; thường lệ, tăng cường đã có, ★ chuyến thêm, lượt về, đưa xe tới), "tối ngủ ở" (bến cuối của lượt cuối trong ngày của xe, xét mọi cặp); chuyến chưa có xe đứng riêng một hàng; hàng ★ có ghi chú (khung, dự báo so với ghế, lượt đi kèm, lãi cả vòng). Dưới bảng: chuyến thêm chưa xếp được, kèm lý do của màn Đề xuất. Dòng tóm tắt: số xe, số ★, km lượt đi kèm (gần như rỗng), lãi cả vòng.
- Ngày cặp chưa có chuyến nào thì ghi "chưa có lịch", trỏ về trang Lịch thường lệ.
- (CT7d) Xe nằm bảo trì ngày đang xem được liệt kê trên các bảng của ngày đó.
- **DB thật ngày 2026-11-22:** ví dụ 23/11, cặp Vũng Tàu: 29A-001.10 đi 06:00 / về 12:00 / đi 18:00, ngủ ở Vũng Tàu; 11A-111.11 ngược lại, ngủ ở Miền Đông. Ngày 26/11, cặp Đà Lạt: 6 xe, một ★ 06:00 về ngay 06:00 hôm sau, một xe được đưa tới lúc 18:00 cho chuyến thêm hôm sau.

### 21.3. Test
- `PairPlanServiceTest` (4): một ngày của cặp (hàng xe thường lệ, hàng ★ có chuyến thêm và lượt về, ngủ ở bến nhà, tóm tắt 2 xe / 1 ★ / 100 km); tổng quan 7 ngày và ngày ngoài chân trời; chuyến thêm thiếu tài nguyên nằm ở phần "chưa xếp được"; bảng Dự báo gom hai chiều, chiều rời bến nhà trước dù id lớn hơn, tuyến không có cặp ở cuối.
- Phép tính tiền: `LoopEconomicsTest` (9, không Spring); vòng của màn Đề xuất: `RecommendationLoopTest` (8; +2 ở CT7c: tài xế có chuyến kế tiếp đi từ bến nhà vẫn chạy được cả vòng — đúng ca CM-24; không xếp được cả vòng thì thiếu tài nguyên).
