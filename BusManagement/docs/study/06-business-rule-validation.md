# Bài 06 — Business Rule Validation (Kiểm tra ràng buộc nghiệp vụ: xe, tài xế, phụ xe)

> Bài chức năng thứ sáu, sinh từ `docs/ai/03_defense_study_prompt.md` (PHẦN B), ngày 2026-10-06.
> Học sau Bài 00a, 00b, 01–05. Số dòng là ảnh chụp ngày viết — lệch thì grep lại.
>
> Nhãn: [CODE] đọc thẳng từ code · [SPRING] hành vi chuẩn của Spring/Hibernate mà code không viết
> ra · [SUY LUẬN] suy luận của người viết ("chưa kiểm chứng" nếu chưa chạy thử).
>
> Viết tắt: `…/` = `src/main/java/giang/com/BusManagement/`, `test/` =
> `src/test/java/giang/com/BusManagement/`, `tpl/` = `src/main/resources/templates/`,
> `TS` = `…/service/TripService.java`, `TR` = `…/repository/TripRepository.java`.
>
> **Phạm vi.** Giống Bài 05, chức năng này **không có màn hình riêng**: nó là hai method private
> trong `TripService` — `validateBusForTrip()` (`TS:1195-1304`) và `validateStaffForTrip()`
> (`TS:1319-1460`) — cùng hai "vỏ bọc" public không ném lỗi (`TS:1500-1536`, Phase 3). Năm nơi gọi
> vào chúng thuộc Bài 07 (tạo/sửa), Bài 09 (duyệt) và Bài 17 (Recommendation). Bài này có 🧮: §8
> bắt buộc tính tay.

---

## §1. Chức năng này là gì — nói kiểu đời thường

**Vấn đề thật của nhà xe.** Mỗi lần xếp một chuyến, có những điều **không được sai**: xe đang sửa
thì không chạy được; một xe không thể ở hai chuyến cùng lúc; xe sắp tới hạn bảo dưỡng thì không nên
nhận chuyến đường dài; tài xế đã nghỉ việc hoặc bằng lái hết hạn vào ngày chạy thì không được cầm
lái; một người không được lái quá 8 tiếng một ngày; chuyến dài hơn 8 tiếng phải có đủ người thay ca
và một phụ xe. Bán nhiều vé hơn số ghế thật của xe cũng là sai.

Đây là **ràng buộc nghiệp vụ** (*business rule* — "luật của nghề, không phải của máy"). Chức năng
này gom **mọi** luật đó vào **hai** method và bắt mọi lối lưu chuyến đi qua chúng. Không có nó thì
mỗi màn hình tự kiểm một kiểu, và chỉ cần một màn quên là có chuyến chạy bằng xe đang sửa.

Phase 3 thêm một cách hỏi thứ hai: **dry-run** (*"chạy thử — hỏi xem có hợp lệ không, nhưng không
báo lỗi ầm ĩ"*). Màn Gợi ý tăng cường (Bài 17) cần hỏi "phương án này còn hợp lệ không?" cho hàng
chục ứng viên; với nó, "không hợp lệ" là **kết quả bình thường**, không phải sự cố.

**Một kịch bản cụ thể** (minh hoạ). Chị admin tạo chuyến Hà Nội → Vinh ngày mai, 06:00–16:00 (10
tiếng). Chị chọn xe 29A-001.05, tài xế chính anh An, tài xế phụ anh Bình, phụ xe chị Chi. Bấm Lưu →
*"Lỗi: Tài xế phụ Bình đã được phân công lái 4.0h trong ngày …, thêm chuyến này (5.0h) sẽ vượt
8h/ngày!"*. Chị đổi chuyến tối của anh Bình ngắn đi 1 tiếng, lưu lại → *"Tạo chuyến xe thành công!"*.
Hôm sau chị duyệt một chuyến tăng cường, chọn một xe đã chạy gần đủ km bảo dưỡng → *"⛔ Vi phạm ràng
buộc: Xe … sẽ SẮP/QUÁ ngưỡng bảo trì (5000km) sau chuyến này…"*. Chị chọn xe khác.

---

## §2. Bản đồ tổng quan

### 2.1. Các mảnh ghép

| Loại | File | Trách nhiệm (1 dòng) |
|---|---|---|
| Service — luật xe | `TS:1195-1304` `validateBusForTrip()` | 6 luật xe, ném `IllegalArgumentException` ở luật đầu tiên bị vi phạm; trả `String` cảnh báo (luôn `null`) |
| Service — luật người | `TS:1319-1460` `validateStaffForTrip()` | Số tài xế, phụ xe, trùng vai, rồi từng người: hoạt động / bằng lái / bận / giờ lái |
| Service — dry-run | `TS:1500-1506`, `:1529-1536` | Bọc hai validator trong `try/catch (IllegalArgumentException)`, trả `ValidationResult` |
| Kết quả | `…/service/ValidationResult.java` | Bất biến: `valid`, `failureReason` (tối đa **một**), `warning`; tạo qua `pass()` / `pass(w)` / `fail(r)` |
| Service — hàm phụ | `TS:352-377` `isBusBusy()`; `:777-811` `isDriverBusyInWindow()`; `:816-924` `getDrivingHoursForDate()` + `sumDrivingHours()`; `:397-434` ba predicate | Xe bận? người bận? giờ lái trong ngày? |
| Service — hằng số | `TS:33` `MIN_REST_BETWEEN_TRIPS_MINUTES = 30`; `:39` `BUS_PREP_BUFFER_HOURS = 1` | Đệm 30 phút cho người, 1 giờ cho xe |
| Repository | `TR:131-142`, `:150-160`, `:171-179`, `:186-197`; `:400` | 3 câu "có trùng lịch không", 1 câu "chuyến của tài xế trong ngày", 1 câu "xe có chuyến DEPARTED không" |
| Entity | `…/domain/Bus.java:42-76`; `…/domain/Driver.java:47-61` | `getKmSinceLastMaintenance()`, `needsMaintenance()`, `isNearMaintenance(km)`; `isLicenseValid(LocalDate)` |
| Lớp "không-mời" | `TS:1576-1778` (dropdown), `:308-332` + `:472-523` (AI), `TripRestController.java:47-88` (API form Tạo) | Lọc trước những gì validator sẽ từ chối |
| Người gọi (throw) | `TS:1018-1019`, `:1096-1097`, `:1140-1141`, `:1165-1166` | `confirmAutoAssignedTrip`, `approveTrip`, `createManualTrip`, `updateManualTrip` |
| Người gọi (dry-run) | `…/service/LoopChooser.java` `gate()` (từ LD-12, 2026-12-25; gọi cho từng lượt của vòng bởi `RecommendationService` và job 10 giây `TripService.assignExtra`) | Cổng xác nhận cuối của thẻ gợi ý và của vòng do job 10 giây xếp |
| Test | `test/service/TripServiceValidationDryRunTest.java` (12), `TripServiceSeatCapacityTest` (9), `TripServiceDriverShareTest` (9), `TripServiceAssistantAvailabilityTest` (4), `TripServiceAvailabilityContextTest` (4) | §9.4 |

### 2.2. Bảng endpoint — đủ mọi điểm bắt đầu

Validator không có endpoint riêng. Đây là mọi lối **dẫn tới** nó. `ATM` =
`AdminTripManagementController.java`, `ATC` = `AdminTripController.java`.

| HTTP / trigger | URL | Controller method | Được gọi từ đâu | Service chính | Kết quả |
|---|---|---|---|---|---|
| POST | `/admin/trip-management/trips/create` | `ATM.createTrip()` `:160-225` | nút Lưu ở `trip-create-form.html` (Bài 07) | `createManualTrip()` → cả hai validator, `excludeTripId = null` (`TS:1140-1141`) | thành công: redirect danh sách + `success`; lỗi: redirect `/trips/create` + `error` "Lỗi: …" |
| POST | `/admin/trip-management/trips/update` | `ATM.updateTrip()` `:419-556` | nút Lưu ở `trip-edit-form.html` (Bài 07) | `updateManualTrip()` → cả hai, `excludeTripId = id chuyến` (`TS:1165-1166`) | lỗi: redirect form sửa + "Lỗi: …" |
| POST | `/admin/trips/approve` | `ATC.processManualApproval()` `:166-201` | MANUAL MODE ở `approve-form.html` (Bài 09) | `approveTrip()` → cả hai, `excludeTripId = tripId` (`TS:1096-1097`) | lỗi: `catch (IllegalArgumentException)` → "⛔ Vi phạm ràng buộc: …" → `/admin/trips/approve/{id}` |
| POST | `/admin/trips/confirm` | `ATC.confirmAutoAssigned()` `:135-156` | nút Xác nhận AUTO MODE (Bài 09) | `confirmAutoAssignedTrip()` → cả hai (`TS:1018-1019`) | lỗi validator: `catch (Exception)` → "Lỗi xác nhận: …" → `/admin/trips/approve/{id}` |
| GET | `/admin/analytics/recommendation` | `RecommendationController` `:35-38` | menu Analytics (Bài 17) | `buildRecommendations()` → `buildCard()` → **hai bản dry-run** (`LoopChooser.gate()`) | thẻ `RECOMMENDED` (màn ghi "Đủ điều kiện") hoặc `STALE` kèm lý do (`recommendation.html:218`, `:283`) |
| GET (`fetch`) | `/api/admin/trips/available-resources` | `TripRestController.getAvailableResources()` `:47-86` | JS form Tạo (`trip-create-form.html:482-484`) | 3 bộ lọc `…ForTimeRange` — **lớp không-mời**, không gọi validator | JSON `buses`, `drivers`, `assistants` |
| `@Scheduled` | — | `TS.scanAndSuggestExtraTrips()` `:76-78` | job 10 giây (Bài 08) | Từ LD-12 (2026-12-25): chọn xe và tài xế cho **cả vòng** bằng `LoopChooser`, mỗi lượt qua **hai bản dry-run**; chuyến một lượt vẫn chọn bằng `findBestAvailableBus/Driver`, không gọi validator. Validator chạy lại lúc Admin xác nhận | chuyến `PENDING_APPROVAL` |

### 2.3. Sơ đồ toàn cảnh

```mermaid
flowchart LR
    subgraph OFFER["Lớp không-mời - lọc trước"]
        API["API form Tạo<br/>...ForTimeRange"]
        DD["Dropdown Duyệt, Sửa<br/>getAvailable...ForTrip"]
        AI["AI tự phân công<br/>findBestAvailableBus, Driver"]
    end
    subgraph GATE["Lớp chặn thật - TripService"]
        VB["validateBusForTrip<br/>6 luật xe"]
        VS["validateStaffForTrip<br/>luật người"]
    end
    subgraph CALL["Người gọi"]
        CM["createManualTrip"]
        UM["updateManualTrip"]
        AP["approveTrip"]
        CF["confirmAutoAssignedTrip"]
        DRY["validate...DryRun<br/>Phase 3"]
    end
    REC["RecommendationService<br/>cổng cuối của thẻ"]
    H["isBusBusy, isDriverBusyInWindow,<br/>getDrivingHoursForDate"]
    R["TripRepository<br/>3 câu trùng lịch, 1 câu giờ lái"]
    CM & UM & AP & CF --> VB & VS
    REC --> DRY --> VB & VS
    VB & VS --> H --> R
    API -.->|cùng luật, chạy trước| H
    DD -.-> H
    AI -.-> H
```

Thứ tự kiểm (**fail-fast** — *"gặp lỗi đầu tiên là dừng, không kiểm tiếp"*):

```mermaid
flowchart TD
    B1["Xe REPAIRING?"] --> B2["Xe TRAVELING mà không chuyến DEPARTED nào giải thích?"]
    B2 --> B3["Xe trùng lịch trong cửa sổ trừ 1h, cộng 1h?"]
    B3 --> B4["Xe đã quá hạn bảo trì?"]
    B4 --> B5["Cộng km tuyến thì chạm 90 phần trăm ngưỡng?"]
    B5 --> B6["Số ghế mở bán lớn hơn sức chứa xe?"]
    B6 --> S1["Có tài xế chính?"]
    S1 --> S2["Đủ ceil của thời lượng chia 8 tài xế?"]
    S2 --> S3["Trên 8h mà thiếu phụ xe?"]
    S3 --> S4["Một người giữ hai vai?"]
    S4 --> S5["Tài xế chính: hoạt động, bằng lái, bận, giờ lái"]
    S5 --> S6["Từng tài xế phụ: hoạt động, bằng lái, bận, giờ lái"]
    S6 --> S7["Phụ xe: hoạt động, bằng lái, bận - KHÔNG xét giờ lái"]
    S7 --> OK["Hợp lệ"]
```

Mỗi ô là một chỗ có thể ném `IllegalArgumentException`. Mọi người gọi đều chạy **xe trước, người
sau** (`TS:1018-1019`, `:1096-1097`, `:1140-1141`, `:1165-1166`).

### 2.4. Điều cốt lõi cần nhớ

1. **Một nơi giữ luật, nhiều nơi hỏi.** Bốn lối lưu chuyến cùng gọi hai validator; màn Gợi ý gọi
   qua bản dry-run — bản này **không chép** luật, chỉ bắt exception (`TS:1500-1506`). Đổi luật ở
   validator thì mọi lối đổi theo.
2. **Ném `IllegalArgumentException` ở luật đầu tiên bị vi phạm.** Nên mỗi lần chỉ báo **một** lý do,
   kể cả bản dry-run (chủ dự án duyệt, roadmap §9).
3. **Hai cửa sổ thời gian**: xe bận khi có chuyến giao khoảng `[khởi hành − 1h, đến + 1h]`; người
   bận khi giao `[khởi hành − 30', đến + 30']`. "Giao" là **giao thật** — chạm đúng mép không tính.
4. **Luật 8 giờ tính theo phần chia**: chuyến dài chia đều cho số người lái, mỗi phần tối đa 8h;
   cộng với giờ của các chuyến **khởi hành cùng ngày lịch**; phụ xe tính 0h. Giờ nền mock
   `totalDrivingHours24h` chỉ cộng khi ngày đó là **hôm nay**.
   Từ 2026-12-25 (LD-13) còn một luật nữa cho **mọi vai**, kể cả phụ xe: nhận chuyến xong vẫn phải còn
   **2 ngày nghỉ trong tháng** (`requireRestDays()`, cách đếm ở `RestDayRule`). Chỉ hỏi khi chuyến lấy
   đi một ngày nghỉ. Ví dụ: tháng 1 có 31 ngày, đã làm 29 ngày thì nhận thêm chuyến vào một trong 29
   ngày đó được, vào ngày thứ 30 thì không.
5. **Hai lớp bảo vệ.** Dropdown, API form Tạo và AI lọc trước (lớp không-mời) — nguyên tắc "một
   chiều": lớp mời **không được rộng hơn** validator. Validator là lớp chặn thật duy nhất.

---

## §3. Trace chi tiết các luồng chính

**Chọn luồng nào và vì sao.**

- **Luồng A — Tạo chuyến 10 tiếng có tài xế phụ và phụ xe, đi qua đủ mọi luật và qua ở biên 8h.**
  Đây là đường throw đầy đủ nhất: đi qua cả 6 luật xe, mọi luật người, với **4 loại truy vấn** khác
  nhau, và dừng đúng ở biên `8.0 ≤ 8.0` của luật giờ lái.
- **Luồng B — Cổng dry-run của màn Gợi ý tăng cường.** Đây là sản phẩm của Phase 3: cùng validator
  nhưng hỏi bằng dữ liệu thay vì exception. Cho thấy vì sao chỉ bắt `IllegalArgumentException`.

### 3.1. Luồng A — Tạo chuyến 10 tiếng

**Số liệu minh hoạ.** Ngày mai, 06:00 → 16:00 (10h), tuyến 450 km. Xe #5 `READY`, loại 40 chỗ,
`odometer = 9000`, `lastMaintenanceOdometer = 5000` (⇒ đã chạy 4000 km kể từ lần bảo dưỡng), ngưỡng
5000 km; `totalSeats = 40`. Tài xế chính An: ngày mai chưa có chuyến. Tài xế phụ Bình: ngày mai có
chuyến 18:00–21:00 một mình lái. Phụ xe Chi: rảnh. Cả ba đang hoạt động, bằng lái còn hạn.

**(a) Sơ đồ**

```mermaid
sequenceDiagram
    autonumber
    actor A as Admin
    participant C as AdminTripManagementController
    participant P as Proxy Transactional
    participant S as TripService
    participant R as TripRepository
    participant DB as MySQL
    A->>C: POST /admin/trip-management/trips/create
    C->>C: nạp route, bus, driver, co-driver, assistant theo id, đặt status ACTIVE, ghim 0 vé
    C->>P: createTripFromForm(trip)
    P->>S: mở transaction, giờ đi sau lúc này, gọi createManualTrip
    S->>S: tripwire id, validateTripInput - giờ đến sau giờ đi, ghế, giá
    Note over S: validateBusForTrip - REPAIRING, TRAVELING bỏ qua vì xe READY
    S->>R: existsOverlappingTripForBus - cửa sổ 05:00 đến 17:00
    R->>DB: SELECT COUNT trips cùng xe giao cửa sổ
    DB-->>S: false
    S->>S: needsMaintenance 4000 lớn hơn hoặc bằng 5000? không
    S->>S: isNearMaintenance(450) 4450 lớn hơn hoặc bằng 4500? không
    S->>S: 40 ghế lớn hơn 40 chỗ? không
    Note over S: validateStaffForTrip - 10h, cần 2 tài xế, có 2, có phụ xe, không trùng vai
    loop An rồi Bình
        S->>R: existsOverlappingTripForDriver, ForCoDriver, ForAssistant - cửa sổ 05:30 đến 16:30
        S->>R: findTripsForDriverOnDate, ForCoDriverOnDate, ForAssistantOnDate - cả ngày mai
        R->>DB: SELECT chuyến của người đó khởi hành ngày mai
        S->>S: giờ đã có cộng 5.0 lớn hơn 8.0?
    end
    S->>R: Chi - chỉ hai câu kiểm bận, không xét giờ lái
    S->>S: changeStatusToActive, đóng dấu saleOpenedAt
    S->>R: save(trip)
    R->>DB: INSERT trips, rồi INSERT trip_co_drivers lúc commit
    P-->>C: commit
    C-->>A: flash Tạo chuyến xe thành công, redirect danh sách
```

**(b) Bảng từng bước**

| # | Tầng | Vị trí | Method / thành phần | Nhận vào | Làm gì | Trả về / gọi tiếp | Nhãn |
|---|---|---|---|---|---|---|---|
| 1 | Controller | `ATM:160-198` | `createTrip()` | `@ModelAttribute Trip` + `routeId`, `busId`, `driverId`, `assistantId`, `coDriverIds` | nạp từng entity bằng `findById` của **repository** (controller inject thẳng repository — anti-pattern đã biết, roadmap §3); gắn vào `trip`; `coDrivers = [Bình]` | `trip` chưa có id | [CODE] |
| 2 | Controller | `ATM:200-212` | đặt trạng thái, ghim trường của chuyến mới + gọi service | — | `setStatus(ACTIVE)`, `setExtraTrip(false)`; ghim `ticketsSold = 0`, `saleOpenedAt`, `forecastLoopId`, `forecastLoopHold`, `originalTrip` = `null` (lỗi #28 — `@ModelAttribute` bind mọi setter); rồi `tripService.createTripFromForm(trip)` trong `try` | → proxy | [CODE] |
| 3 | Proxy → Service | `TS:3224-3233` | `@Transactional` của `createTripFromForm` | — | mở transaction; giờ khởi hành 06:00 ngày mai **sau** lúc này ⇒ qua (giờ đã qua ⇒ ném — ruling 2026-12-18, chỉ ở lối Tạo); rồi gọi `createManualTrip(trip)` — tự gọi trong lớp nên không qua proxy lần nữa, cùng transaction | — | [SPRING]+[CODE] |
| 4 | Service | `TS:1205-1213` | tripwire + `validateTripInput` | — | `id != null` ⇒ ném (lỗi #21); `validateTripInput` (`TS:3241`, lỗi #28, sửa 2026-12-18): giờ đi, giờ đến bắt buộc, giờ đến **sau hẳn** giờ đi, ghế ≥ 1 và ≥ vé, giá có và ≥ 0. 16:00 sau 06:00, 40 ghế, 0 vé ⇒ qua | — | [CODE] |
| 5 | Service | `TS:1140` → `:1195-1199` | `validateBusForTrip(bus, trip, null)` — luật 1 | `status = READY` | không phải `REPAIRING` | — | [CODE] |
| 6 | Service | `TS:1316-1325` | luật 2 — cờ `TRAVELING` | `READY` | không phải `TRAVELING` ⇒ **bỏ qua cả nhánh**, không truy vấn | — | [CODE] |
| 7 | Service | `TS:1246-1252` | cửa sổ xe | 06:00, 16:00 | giờ đến `null` thì lấy `departure + 5h`; `windowStart = 05:00`, `windowEnd = 17:00` (`BUS_PREP_BUFFER_HOURS = 1`, `TS:39`) | — | [CODE] |
| 8 | Service → DB | `TS:1254` → `:352-371` → `TR:171-179` | luật 3 — `isBusBusy` → `existsOverlappingTripForBus` | xe #5, trạng thái bận `ACTIVE, DEPARTED, PENDING_APPROVAL` | [SUY LUẬN — SQL tương đương] `SELECT COUNT(t.id) > 0 FROM trips t WHERE t.bus_id = 5 AND t.status IN ('ACTIVE','DEPARTED','PENDING_APPROVAL') AND t.departure_time < '…17:00' AND t.arrival_time_expected > '…05:00' AND t.is_deleted = false` (vế `excludeTripId` luôn đúng vì tham số `null`) | `false` | [CODE]+[SPRING] |
| 9 | Service | `TS:1262-1267` → `Bus.java:48-52` | luật 4 — `needsMaintenance()` (CT7d: trừ chuyến sau ngày bảo trì dự kiến) | kmSince = 9000 − 5000 = 4000 | 4000 ≥ 5000? Không | — | [CODE] |
| 10 | Service | `TS:1279-1287` → `Bus.java:72-76` | luật 5 — `isNearMaintenance(450)` | — | 4000 + 450 = 4450 ≥ 5000 × 0,9 = 4500? Không | — | [CODE] |
| 11 | Service | `TS:1296-1301` → `:1312-1314` | luật 6 — sức chứa | `capacity = 40` | 40 > 40? Không (lỗi #22). Xe chưa gán loại ⇒ `capacity = null` ⇒ bỏ qua | `return null` | [CODE] |
| 12 | Service | `TS:1141` → `:1320-1328` | `validateStaffForTrip(trip, null)` | — | `durationHours = 600 phút / 60 = 10.0`; `requiredDrivers = ceil(10/8) = 2` | — | [CODE] |
| 13 | Service | `TS:1331-1346` | có tài xế chính? đủ người? | — | `driver != null`; `assigned = 1 + coDrivers.size() = 2` ≥ 2 | — | [CODE] |
| 14 | Service | `TS:1349-1352` | phụ xe cho chuyến dài | — | `10.0 > 8.0` và có Chi ⇒ qua | — | [CODE] |
| 15 | Service | `TS:1355-1385` | trùng vai | — | `HashSet` id: An; Bình khác An và chưa có ⇒ thêm; Chi khác An và chưa có ⇒ thêm. Chỉ ghi vào biến cục bộ | — | [CODE] |
| 16 | Service | `TS:1389-1392` | cửa sổ người + phần chia | — | `windowStart = 05:30`, `windowEnd = 16:30` (`TS:33`); `shareDuration = 10/2 = 5.0`; `effectiveHours = min(5.0, 8.0) = 5.0` | — | [CODE] |
| 17 | Service | `TS:1395-1403` → `Driver.java:47-49` | An: hoạt động, bằng lái | — | `Boolean.TRUE.equals(isActive)`; `isLicenseValid(ngày mai)` = hạn bằng **sau hẳn** ngày khởi hành (Bài 04 §8.1) | — | [CODE] |
| 18 | Service → DB | `TS:1404` → `:790-804` → `TR:131-142`, `:150-160` | An bận? | trạng thái bận `PENDING_APPROVAL, ACTIVE, DEPARTED` | hai câu: [SUY LUẬN — SQL tương đương] `SELECT COUNT(t.id) > 0 FROM trips t LEFT JOIN trip_co_drivers cd ON cd.trip_id = t.id WHERE (t.driver_id = An OR cd.user_id = An) AND t.status IN (…) AND t.departure_time < '…16:30' AND t.arrival_time_expected > '…05:30' AND t.is_deleted = false`, rồi câu tương tự với `t.assistant_id = An` | `false`, `false` | [CODE]+[SPRING] |
| 19 | Service → DB | `TS:1408` → `:836-861` → `TR:186-197` | giờ lái của An ngày mai | thêm `COMPLETED` vào tập trạng thái (`TS:845-846`) | [SUY LUẬN — SQL tương đương] `SELECT DISTINCT t.*, cd.* FROM trips t LEFT JOIN trip_co_drivers cd … WHERE (t.driver_id = An OR cd.user_id = An OR t.assistant_id = An) AND t.status IN (4 trạng thái) AND t.departure_time >= 'mai 00:00' AND t.departure_time < 'mốt 00:00' AND t.is_deleted = false` | danh sách rỗng | [CODE]+[SPRING] |
| 20 | Service | `TS:871-923` `sumDrivingHours()` | — | rỗng | tổng 0; ngày mai ≠ hôm nay ⇒ **không** cộng giờ nền mock | `0.0` | [CODE] |
| 21 | Service | `TS:1409` | luật 8h của An | 0.0 + 5.0 | `> 8.0`? Không | — | [CODE] |
| 22 | Service | `TS:1417-1439` | Bình: như bước 17–21 | — | bận? chuyến 18:00–21:00: `18:00 < 16:30`? **Không** ⇒ không giao ⇒ không bận. Giờ lái: chuyến đó khởi hành ngày mai, Bình lái một mình ⇒ `min(3/1, 8) = 3.0` | 3.0 + 5.0 = **8.0** `> 8.0`? **Không** ⇒ qua đúng ở biên | [CODE] |
| 23 | Service | `TS:1442-1459` | Chi (phụ xe) | — | hoạt động, bằng lái, hai câu kiểm bận; **không** có luật giờ lái | — | [CODE] |
| 24 | Service | `TS:1143` → `:2022-2027` | `changeStatusToActive()` | — | `ACTIVE` + `saleOpenedAt = now()` (Bài 05) | — | [CODE] |
| 25 | Service → DB | `TS:1144` | `tripRepository.save(trip)` | `id = null` | `persist`; `IDENTITY` ⇒ `INSERT INTO trips …` chạy **ngay**; dòng `trip_co_drivers (trip_id, user_id = Bình)` ghi khi flush/commit | — | [SPRING] |
| 26 | Proxy | — | commit | — | đóng transaction | `warning = null` | [SPRING] |
| 27 | Controller | `ATM:215-219` | flash + redirect | — | `success` = "Tạo chuyến xe thành công!"; `warning` chỉ thêm khi khác `null` (không bao giờ, §9.3) → `redirect:/admin/trip-management/trips` | 302 | [CODE] |

**Ranh giới transaction:** một transaction (bước 3 → 26). Toàn bộ validator **chỉ đọc**: không
setter, không `save()` trên entity nào, chỉ ghi vào một `HashSet` cục bộ (roadmap §9 "dry-run
wrappers are genuinely side-effect free", đã kiểm). Số truy vấn của luồng này [SUY LUẬN]: 1 (xe) +
3 × 2 (An, Bình) + 2 (Chi) = **9 SELECT** trước câu `INSERT`.

**Nếu chuyến tối của Bình là 17:00–21:00** (4h): bước 22 thành 4.0 + 5.0 = 9.0 > 8.0 ⇒ ném
*"Tài xế phụ Bình đã được phân công lái 4.0h trong ngày …, thêm chuyến này (5.0h) sẽ vượt 8h/ngày!"*
(`TS:1433-1438`) → rollback (chưa ghi gì) → `catch (Exception)` `ATM:221-223` → flash "Lỗi: …" →
`redirect:/admin/trip-management/trips/create` → khung đỏ `trip-create-form.html:93-94`. Form trở về
**trống** — dữ liệu vừa gõ mất (cùng hạn chế Bài 03, 04). Để ý: 17:00 vẫn **không** đụng cửa sổ bận
(`17:00 < 16:30` sai) — Bình không bận, chỉ quá giờ.

**(c) Code then chốt**

`TS:1389-1414` — phần quan trọng nhất của luật người:

```java
LocalDateTime windowStart = departure.minusMinutes(MIN_REST_BETWEEN_TRIPS_MINUTES); // −30 phút
LocalDateTime windowEnd = arrival.plusMinutes(MIN_REST_BETWEEN_TRIPS_MINUTES);      // +30 phút
double shareDuration = durationHours / assignedDriversCount;   // chia đều cho số người lái
double effectiveHours = Math.min(shareDuration, 8.0);          // mỗi phần tối đa 8h

if (!Boolean.TRUE.equals(driver.getIsActive())) {              // đã khoá (Bài 04)
    throw new IllegalArgumentException("Tài xế chính ... đã bị khóa (ngừng hoạt động)!");
}
if (!driver.isLicenseValid(departure.toLocalDate())) {         // bằng lái xét NGÀY KHỞI HÀNH
    throw new IllegalArgumentException(String.format("Bằng lái của tài xế chính %s hết hạn ngày %s ...", ...));
}
if (isDriverBusyInWindow(driver, windowStart, windowEnd, excludeTripId)) {  // trùng lịch, mọi vai
    throw new IllegalArgumentException("Tài xế chính ... đang bận ở chuyến khác!");
}
double driverAssignedHours = getDrivingHoursForDate(driver, departure, excludeTripId); // giờ đã có trong ngày
if (driverAssignedHours + effectiveHours > 8.0) {              // > chứ không >= : đúng 8.0 là được
    throw new IllegalArgumentException(String.format("Tài xế chính %s đã được phân công lái %.1fh ...", ...));
}
```

`TS:871-902` — luật tính giờ duy nhất của hệ thống (Stream + lambda):

```java
double hoursFromTrips = trips.stream()
        .mapToDouble(t -> {
            if (t.getAssistant() != null && t.getAssistant().getUserId().equals(driver.getUserId())) {
                return 0.0;                                   // làm phụ xe ở chuyến này: 0h
            }
            boolean isDriving = (driver chính) || (nằm trong coDrivers);
            if (!isDriving) return 0.0;
            LocalDateTime arr = (giờ đến != null) ? giờ đến : giờ đi + 5h;
            double dur = phút giữa giờ đi và arr / 60.0;
            int totalDrivers = 1 + số coDrivers;
            return Math.min(dur / totalDrivers, 8.0);         // phần chia, trần 8h
        })
        .sum();
```

Viết lại bằng vòng `for`:

```java
double hoursFromTrips = 0.0;
for (Trip t : trips) {                                        // các chuyến khởi hành cùng ngày
    if (t.getAssistant() != null && t.getAssistant().getUserId().equals(driver.getUserId())) {
        continue;                                             // phụ xe: cộng 0
    }
    boolean isDriving = t.getDriver() != null && t.getDriver().getUserId().equals(driver.getUserId());
    if (!isDriving && t.getCoDrivers() != null) {
        for (Driver cd : t.getCoDrivers()) {
            if (cd.getUserId().equals(driver.getUserId())) { isDriving = true; break; }
        }
    }
    if (!isDriving) continue;
    LocalDateTime arr = t.getArrivalTimeExpected() != null ? t.getArrivalTimeExpected()
                                                           : t.getDepartureTime().plusHours(5);
    double dur = Duration.between(t.getDepartureTime(), arr).toMinutes() / 60.0;
    int totalDrivers = 1 + (t.getCoDrivers() != null ? t.getCoDrivers().size() : 0);
    hoursFromTrips += Math.min(dur / totalDrivers, 8.0);
}
if (date.toLocalDate().equals(LocalDateTime.now().toLocalDate()) && driver.getTotalDrivingHours24h() != null) {
    hoursFromTrips += driver.getTotalDrivingHours24h();      // giờ nền mock — CHỈ khi xét hôm nay
}
```

### 3.2. Luồng B — Cổng dry-run của màn Gợi ý tăng cường

Tình huống: Admin mở `/admin/analytics/recommendation`. Dự báo nói khung 07:00 thứ Bảy của một tuyến
sẽ đông; bộ chọn đã tìm được xe và tài xế cho một chuyến **tạm** (không lưu). Trước khi gắn nhãn
`RECOMMENDED`, thẻ đi qua cổng xác nhận cuối.

**(a) Sơ đồ**

```mermaid
sequenceDiagram
    autonumber
    actor A as Admin
    participant RC as RecommendationController
    participant P as Proxy Transactional readOnly
    participant RS as RecommendationService
    participant TS as TripService
    participant DB as MySQL
    A->>RC: GET /admin/analytics/recommendation
    RC->>P: buildRecommendations()
    P->>RS: mở transaction chỉ đọc
    loop mỗi chuyến thêm, theo lãi kỳ vọng giảm dần
        RS->>RS: dựng Trip tạm - route, giờ đi, giờ đến
        RS->>TS: selectBestAvailableBus, selectBestAvailableDriver
        RS->>RS: gắn bus, driver, totalSeats = sức chứa
        RS->>TS: validateBusForTripDryRun(bus, candidate, null)
        TS->>TS: try validateBusForTrip
        TS->>DB: các câu kiểm như Luồng A
        alt không ném gì
            TS-->>RS: ValidationResult.pass(warning)
        else ném IllegalArgumentException
            TS-->>RS: ValidationResult.fail(thông điệp gốc)
        end
        RS->>TS: validateStaffForTripDryRun(candidate, null)
        TS-->>RS: pass hoặc fail
        RS->>RS: cả hai valid thì RECOMMENDED và giữ chỗ xe, tài xế trong context; không thì STALE kèm lý do
    end
    P-->>RC: RecommendationViewDto
    RC-->>A: recommendation.html - thẻ và lý do
```

**(b) Bảng từng bước**

| # | Tầng | Vị trí | Method / thành phần | Nhận vào | Làm gì | Trả về / gọi tiếp | Nhãn |
|---|---|---|---|---|---|---|---|
| 1 | Controller | `RecommendationController.java:35-38` | GET | — | gọi `buildRecommendations()`, đưa kết quả vào Model key `view` | view `admin/recommendation` | [CODE] |
| 2 | Proxy | `RecommendationService.java:172` | `@Transactional(readOnly = true)` | — | mở transaction **chỉ đọc** — bắt buộc, vì validator đọc quan hệ LAZY (javadoc `TS:1490-1491`) | — | [SPRING] |
| 3 | Service | `RecommendationService.java:338-339`, `:533-538` | dựng `candidate` | một chuyến thêm của khung dự báo đông | `new Trip()`: route, giờ đi, giờ đến = giờ đi + `estimatedDuration`. **Không lưu** | Trip tạm, `id = null` | [CODE] |
| 4 | Service | `:288-301`, `:313-324` | chọn tài nguyên | — | `selectBestAvailableBus/Driver` (lớp không-mời, dùng `AvailabilityContext` nạp sẵn, kể cả các chuyến đã giữ chỗ). Không có ⇒ thẻ `NO_RESOURCE`, **không** tới cổng. Giữa hai bước, `:303-311` ước tính khách tràn, doanh thu, lợi nhuận (GĐ6) | `bus`, `driver` | [CODE] |
| 5 | Service | `:327-329` | gắn tài nguyên | — | `setBus`, `setDriver`, `setTotalSeats(capacity)` — để luật #22 có số mà so | — | [CODE] |
| 6 | Service | `:330` → `TS:1500-1506` | `validateBusForTripDryRun(bus, candidate, null)` | — | `try { return ValidationResult.pass(validateBusForTrip(...)); }` — gọi **đúng** validator gốc, **đi đường DB** (không dùng context nạp sẵn) | — | [CODE] |
| 7 | Service | `TS:1503-1504` | `catch (IllegalArgumentException e)` | — | vi phạm luật ⇒ `ValidationResult.fail(e.getMessage())` — **nguyên văn** câu của validator | `busGate` | [CODE] |
| 8 | — | — | exception loại khác | vd `bus == null` | **không** bắt: `NullPointerException` bay ra ngoài, làm hỏng cả request — có chủ đích (§9.1) | ↑ | [CODE] |
| 9 | Service | `:321` → `TS:1529-1536` | `validateStaffForTripDryRun(candidate, null)` | — | như trên; validator trả `void` nên hợp lệ là `pass()` rỗng | `staffGate` | [CODE] |
| 10 | Service | `:323-333` | quyết định thẻ | hai kết quả | cả hai `isValid()` ⇒ `RECOMMENDED`, note "Đủ điều kiện phân công…", và chuyến tạm được giữ chỗ (`availability.reserve`, trạng thái `PENDING_APPROVAL`) — cổng chạy SQL nên không thấy chỗ giữ này, việc tránh trùng là của bước 4; ngược lại `STALE`, note = lý do của **cổng xe** nếu xe hỏng, không thì của cổng người | thẻ | [CODE] |
| 11 | Proxy | — | kết thúc transaction chỉ đọc | — | không có gì để ghi | — | [SPRING] |
| 12 | View | `recommendation.html:218`, `:283` | nhãn + ghi chú | `view` | `STALE` hiện badge vàng; cột ghi chú in `c.note` — chính câu tiếng Việt của validator | HTML | [CODE] |

**Vì sao cổng này cần thiết dù bộ chọn đã lọc?** Roadmap §9 (*"Why the Recommendation Engine's final
Business Rule Validation gate reuses validateBusForTrip/validateStaffForTrip…"*): cùng khuôn đã có ở
`confirmAutoAssignedTrip()` — chọn bằng bộ lọc, rồi **xác nhận lại** bằng validator ngay trước khi
dùng, vì trạng thái có thể đổi giữa lúc chọn và lúc dùng; một thẻ gợi ý có thể nằm đó nhiều giờ.
Ngoài ra bộ chọn **không** kiểm sức chứa (#22) — chỉ validator có luật đó.

**(c) Code then chốt** — `TS:1500-1506`, `:1529-1536`:

```java
public ValidationResult validateBusForTripDryRun(Bus bus, Trip trip, Long excludeTripId) {
    try {
        return ValidationResult.pass(validateBusForTrip(bus, trip, excludeTripId)); // chuyển tiếp warning
    } catch (IllegalArgumentException e) {        // CHỈ loại báo vi phạm nghiệp vụ
        return ValidationResult.fail(e.getMessage()); // giữ nguyên văn câu báo
    }                                             // NPE, lỗi DB... không bắt: bay ra ngoài
}

public ValidationResult validateStaffForTripDryRun(Trip trip, Long excludeTripId) {
    try {
        validateStaffForTrip(trip, excludeTripId);   // void
        return ValidationResult.pass();
    } catch (IllegalArgumentException e) {
        return ValidationResult.fail(e.getMessage());
    }
}
```

`ValidationResult.java:22-58` — constructor `private`, chỉ tạo được qua ba "cửa" có tên:
`pass()`, `pass(warning)`, `fail(reason)`. Gọi là *static factory* — nôm na "hàm tạo có tên, nói rõ
mình tạo cái gì". Các field `final` nên tạo xong không ai sửa được (*immutable* — bất biến).

---

## §4. Luồng lỗi — Duyệt thủ công với xe sắp tới hạn bảo dưỡng

Chọn luồng này vì nó cho thấy **rollback thật sự cứu dữ liệu**: `approveTrip()` sửa entity đang được
quản lý **trước** khi validator chạy.

Tình huống minh hoạ: chuyến tăng cường #50 `PENDING_APPROVAL`, tuyến 520 km. Admin chọn xe #9 có
kmSince = 4000, ngưỡng 5000.

| Bước | Chuyện gì xảy ra | Vị trí | Nhãn |
|---|---|---|---|
| 1 | `POST /admin/trips/approve` `tripId=50&busId=9&driverId=…` → `approveTrip(...)` trong `try` | `ATC:166-174` | [CODE] |
| 2 | Proxy mở transaction; `findById(50)` ⇒ `trip` **managed**; `requirePendingApproval` qua | `TS:1044-1050` | [SPRING]+[CODE] |
| 3 | Nạp xe, tài xế; **sửa entity**: `setBus(xe 9)`, `setDriver`, `setTotalSeats(sức chứa xe 9)`, xoá rồi gắn lại `coDrivers`, đặt `assistant` | `TS:1052-1094` | [CODE] |
| 4 | `validateBusForTrip(xe 9, trip, 50)`: không `REPAIRING`, không `TRAVELING`, không bận, `needsMaintenance` 4000 ≥ 5000? không | `TS:1096` → `:1195-1271` | [CODE] |
| 5 | `reachesNearMaintenance(4000 + 520)` (CT7d; trước đó `isNearMaintenance(520)`): 4520 ≥ 4500 ⇒ **ném** `IllegalArgumentException("Xe … (Odo: 4000km) sẽ SẮP/QUÁ ngưỡng bảo trì (5000km) sau chuyến này — vui lòng chọn xe khác hoặc đưa xe đi bảo trì trước!")` | `TS:1282-1287` | [CODE] |
| 6 | Exception unchecked ⇒ proxy **rollback**: mọi thay đổi ở bước 3 không xuống DB. [SUY LUẬN — chưa kiểm chứng] Trước câu truy vấn ở bước 4, Hibernate có thể đã *auto-flush* (tự đẩy) `UPDATE trips SET bus_id = 9 …` vì câu truy vấn đụng bảng `trips`; rollback hoàn tác cả câu đó | — | [SPRING] |
| 7 | `catch (IllegalArgumentException e)` ⇒ flash `error` = "⛔ Vi phạm ràng buộc: " + câu bước 5 | `ATC:180-183` | [CODE] |
| 8 | `redirect:/admin/trips/approve/50` → khung đỏ `approve-form.html:56-57`; chuyến vẫn `PENDING_APPROVAL`, xe cũ (hoặc chưa có xe) | `ATC:183` | [CODE] |

Để ý chữ "**Odo**" trong câu báo thật ra in km kể từ lần bảo dưỡng (`kmSinceMaintenanceAt` — từ CT7d bằng 0
cho chuyến sau ngày bảo trì dự kiến), **không** phải đồng hồ tổng (`TS:1284`) — dễ hiểu nhầm khi đọc.

**Các lỗi khác và đường về:**

| Nguyên nhân | Ném ở | Loại | Quay về đâu |
|---|---|---|---|
| Bất kỳ luật nào khi **tạo** | `TS:1195-1459` | `IllegalArgumentException` | `ATM:221-223` "Lỗi: …" → form Tạo trống |
| Bất kỳ luật nào khi **sửa** | như trên | như trên | `ATM:530-532` "Lỗi: …" → form Sửa nạp lại từ DB. Bước sửa là transaction 1; chưa chạm bước đổi trạng thái (Bài 05 §5) |
| Bất kỳ luật nào khi **xác nhận AUTO** | như trên | như trên | `ATC:151-153` gộp chung `catch (Exception)`: "Lỗi xác nhận: …" → `/approve/{id}` |
| Chuyến AUTO chưa có xe / tài xế | `TS:1009-1015` — kiểm **trước** validator | `IllegalStateException` | `ATC:145-150` "⛔ …" → `/admin/trips/pending` |
| Dry-run được gọi với `bus = null` | `TS:1196` (`bus.getStatus()`) | `NullPointerException` | **không** bắt — lỗi kỹ thuật bay ra, có test chốt (§9.4) |
| Xe chưa gán loại | — | không lỗi | luật sức chứa **bỏ qua** (`TS:1296-1297`) |
| Xe không có ngưỡng bảo dưỡng | — | không lỗi | `needsMaintenance()`/`isNearMaintenance()` trả `false` (`Bus.java:49`, `:73`) |

---

## §5. Các luồng còn lại — trace rút gọn

- **Sửa chuyến** — `[trip-edit-form.html]` → `ATM.updateTrip()` (pre-check FSM, chép field) →
  `updateManualTrip()` `TS:1229-1252`: đếm vé dưới khoá → `validateTripInput` (`:1243`, lỗi #28 — giờ, ghế ≥ vé,
  giá; **không** chặn giờ đi đã qua) → `validateBusForTrip(…, existing.getId())` → `validateStaffForTrip(…, existing.getId())`
  → `save`. Khác Luồng A ở **`excludeTripId` = id của chính chuyến**: mọi câu kiểm bận và câu giờ lái
  có vế `t.id <> :excludeTripId`, nên chuyến không tự đụng lịch của chính nó.
- **Hộp nhắc sau khi sửa** (2026-12-23) — lưu form Sửa xong mà xe hay người vừa đổi, `TripFollowUpService.after()` tìm
  chuyến kế nay thiếu xe, thiếu người và trang danh sách hỏi "Đổi ngay" / "Để sau". Ví dụ: chuyến đi Vũng Tàu đổi xe A → B
  thì chuyến về vẫn ghi A, mà A không tới Vũng Tàu. Nút "Đổi ngay" chỉ hiện khi qua được hai validator ở trên **và** phần
  chặt hơn của máy: vị trí hai phía, km và ngày bảo trì của cả hai chuyến. Bấm nút thì hỏi lại từ đầu rồi gọi đúng
  `updateManualTrip()`. Validator không đổi: người vẫn lưu được chuyến có xe đang ở bến khác (CM-5 B — mềm cho người).
- **Xác nhận AUTO** — `[approve-form.html, nút Xác nhận]` → `ATC.confirmAutoAssigned()` →
  `confirmAutoAssignedTrip()` `TS:999-1037`: `requirePendingApproval` → xe/tài xế khác `null` →
  hai validator **trên chính tài nguyên AI đã chọn** (`:1018-1019`) → kích hoạt. Đây là "double-check":
  AI chọn bằng bộ lọc lúc tạo đề xuất, validator kiểm lại lúc Admin bấm — có thể cách nhau nhiều ngày.
- **Duyệt thủ công thành công** — như §4 nhưng qua hết luật ⇒ `changeStatusToActive` → `save` →
  "✅ Chuyến xe #… đã được phân công và kích hoạt thành công!" → `/admin/trips/pending`.
- **Lấy danh sách cho form Tạo** — `[JS trip-create-form.html:482-484, fetch GET
  /api/admin/trips/available-resources?departure=…&arrival=…]` → `TripRestController` `:47-86`: giờ
  đến ≤ giờ đi ⇒ 400 JSON `error` → ba bộ lọc `getAvailable…ForTimeRange` (`TS:1683-1778`) → Jackson
  trả JSON `buses`/`drivers`/`assistants` → JS đổ vào dropdown. **Không** gọi validator; dùng lại
  `isBusBusy`, `isDriverBusyInWindow`, `getDrivingHoursForDate`, `driverShareHours` (Bài 07).
- **Dropdown màn Duyệt / Sửa** — `getAvailableBusesForTrip`, `…DriversForTrip`, `…AssistantsForTrip`
  (`TS:1576-1658`), có `excludeTripId = tripId`. Màn Sửa **cưỡng bức thêm** xe đang gán vào danh sách
  dù nó không còn hợp lệ (`ATM:314-318`) — để Admin thấy mình đang dùng xe nào. Từ 🟣#3 (2026-12-18) ô người của màn Sửa cũng dùng hai danh sách này, cộng người đang giữ đúng vai đó (`withAssigned`, `ATM:327-331`); trước đó nó đổ mọi hồ sơ tài xế, kể cả người bị khoá. Từ lỗi #47 (2026-12-23) danh sách xe bỏ xe ít chỗ hơn số vé đã bán.
- **AI tự phân công** — từ LD-12 (2026-12-25), job 10 giây chọn cả vòng đi và về bằng `LoopChooser`, và mỗi lượt qua cổng
  dry-run. Chuyến chỉ có một lượt thì vẫn: `@Scheduled` → `createExtraTrip()` → `autoAssignResources()` →
  `findBestAvailableBus()` `TS:308-332` (xe `READY`, không bận, không chạm ngưỡng bảo dưỡng; đúng loại
  tuyến xếp trước, rồi ít km nhất) và `findBestAvailableDriver()` `:472-523` (ưu tiên bằng còn hạn
  > 7 ngày, ít giờ lái nhất). Nhánh một lượt này **không** gọi validator; validator chạy khi Admin xác nhận (Bài 08).

---

## §6. Hai lớp bảo vệ và tác động lên dữ liệu

### 6.1. Bảng "không-mời / chặn thật"

Nguyên tắc **một chiều** (roadmap §8, ghi lại ở test `dropdownNeverOffersWhatTheValidatorWouldReject`):
lớp mời được phép **hẹp hơn** validator, **không** được rộng hơn — nếu không, Admin chọn một thứ được
mời rồi bị từ chối lúc lưu.

| Luật | Lớp không-mời | Lớp chặn thật | Một chiều có giữ không |
|---|---|---|---|
| Xe không `REPAIRING` | mọi bộ lọc chỉ lấy xe `READY` (`TS:318`, `:1593`, `:1689`) | `TS:1196-1199` | Giữ — mời hẹp hơn (loại cả `TRAVELING`) |
| Cờ `TRAVELING` phải có chuyến `DEPARTED` giải thích | (như trên — không mời `TRAVELING` nào) | `TS:1316-1325` | Giữ. Màn Sửa cưỡng bức thêm xe hiện tại — lý do #19 chọn "giữ tín hiệu" thay vì chặn mọi xe `TRAVELING` |
| Xe không trùng lịch ±1h | `isBusBusy` trong mọi bộ lọc | `TS:1254-1256` | Giữ — cùng một hàm |
| Xe chưa quá hạn bảo dưỡng | `!needsMaintenance()` | `TS:1262-1267` | Giữ |
| Không chạm ngày bảo trì dự kiến của xe (CT7d) | mọi ô chọn và AI: `onPlannedMaintenanceDay` (`TS:1595`, `:1691`) | `TS:1269-1271` | Giữ — cùng một hàm |
| Xe không chạm 90% ngưỡng sau chuyến | AI và dropdown Duyệt/Sửa: km từ lần bảo trì + km tuyến (từ CT7d `reachesNearMaintenance`, km tính từ 0 sau ngày bảo trì dự kiến; AI cộng thêm km đã xếp và quãng về); **API form Tạo: km tại giờ đi + km của tuyến đã chọn** (bản ba tham số `getAvailableBusesForTimeRange(…, route)`, từ lỗi #30) | `TS:1363-1368` | Giữ — lỗi #30 đã sửa 2026-12-18; trước đó API chỉ xét km tại giờ đi, nên mời xe mà bước lưu chắc chắn từ chối với tuyến dài |
| Số ghế ≤ sức chứa (#22) | form Tạo điền sẵn và khoá ô số ghế theo `data-capacity`; form Sửa điền theo xe mới khi đổi xe, vẫn sửa được, bán ít hơn số chỗ thì được nhắc (lỗi #47); AI và màn Duyệt **đặt** số ghế = sức chứa (`TS:1074`) | `TS:1296-1301` | Giữ |
| Có tài xế chính | form bắt buộc `driverId` | `TS:1331-1334` | Giữ |
| Đủ `ceil(h/8)` tài xế | JS form (Bài 07) | `TS:1341-1346` | — |
| Trên 8h phải có phụ xe | — | `TS:1349-1352` | Chỉ có lớp chặn thật |
| Không một người hai vai | AI loại trừ người đã chọn (`TS:486-487`) | `TS:1355-1385` | — |
| Người đang hoạt động, bằng còn hạn **vào ngày khởi hành** | mọi bộ lọc (`TS:484-492`, `:1624-1625`, `:1653-1654`, `:1725-1726`, `:1773-1774`) | `TS:1395-1403`, `:1419-1427`, `:1443-1454` | Giữ (lỗi #1 đã đưa cả hai về ngày khởi hành) |
| Người không trùng lịch ±30' ở mọi vai | `isDriverBusyInWindow` trong mọi bộ lọc | `TS:1404-1407`, `:1428-1431`, `:1455-1458` | Giữ |
| Tài xế ≤ 8h/ngày | dropdown dùng `driverShareHours()` — phần chia ở **số người tối thiểu** (`TS:1811-1814`); AI chia cho số người nó định gán | `TS:1409-1414`, `:1433-1438` | Giữ — lỗi #12 đã sửa; test quét 9 thời lượng × 6 mức nhân sự |
| Phụ xe **không** chịu luật 8h | danh sách phụ xe riêng, không lọc giờ (`TS:1642-1658`, `:1768-1778`) | validator không kiểm giờ phụ xe | Giữ — lỗi #13 đã sửa (trước đó mời **hẹp** hơn) |
| Xe / người đang ở bến xuất phát, và chuyến kế tiếp đi từ bến tới (QĐ-23, CT5b) | AI **lọc cứng** (`TS:327`, `:499`; luật `LocationRule.fits`); dropdown Duyệt/Sửa/Tạo **mời tất cả**, đúng bến xếp đầu (`TS:1597`, `:1628`, `:1656`), người/xe khác kèm "⚠ đang ở …" | **Không có** — cố ý (CM-5 cách B) | Giữ — dropdown mời đúng bằng validator, AI hẹp hơn |
| Giờ đến bắt buộc, ghế ≥ 1, giá ≥ 0 | `required`/`min` của HTML | `validateTripInput` (`TS:3241`), gọi ở cả Tạo lẫn Sửa | Lỗi #28 — đã sửa 2026-12-18 (§9.3) |
| Giờ khởi hành không ở quá khứ (chỉ lối Tạo) | ô giờ có `min` = phút kế tiếp | `createTripFromForm` (`TS:3225`); form Sửa **không** chặn | Ruling 2026-12-18, đã làm cùng #28 |

### 6.2. Bảng "thay đổi gì trong DB"

| Thao tác | Ghi gì |
|---|---|
| Hai validator, hai bản dry-run, mọi bộ lọc | **Không ghi DB** — chỉ đọc (roadmap §9 đã kiểm) |
| Validator ném lỗi giữa `createManualTrip` / `updateManualTrip` / `approveTrip` / `confirmAutoAssignedTrip` | Không ghi gì — rollback, kể cả thay đổi đã đặt lên entity managed (§4) |
| Validator qua | Người gọi mới ghi: `INSERT`/`UPDATE trips`, `trip_co_drivers`; xem Bài 05, 07, 09 |

---

## §7. Annotation và cơ chế dùng trong chức năng này

| Annotation / cơ chế | Nghĩa đời thường | Tác dụng ở đây | Bỏ đi thì sao |
|---|---|---|---|
| `IllegalArgumentException` làm tín hiệu nghiệp vụ | "Đầu vào vi phạm luật" — quy ước dự án (Bài 00b §5.1); khác `IllegalStateException` = "sai trạng thái" | mọi `throw` trong hai validator | Không phân biệt được "luật nói không" với "code hỏng" — chính điều bản dry-run dựa vào |
| Fail-fast | "Gặp lỗi đầu tiên thì dừng" | mỗi luật một `throw` | Muốn báo đủ mọi lỗi phải viết lại validator gom lỗi vào danh sách — roadmap cấm ở Phase 3 |
| Wrapper `try/catch` hẹp | "Bọc lại, chỉ hứng đúng loại lỗi mình hiểu" | `TS:1501-1505`, `:1530-1535` | `catch (Exception)` sẽ biến `NullPointerException` thành một câu tiếng Việt hợp lý — Phase 7 âm thầm bỏ một xe tốt |
| Static factory + constructor `private` + field `final` | "Chỉ tạo qua cửa có tên; tạo xong không sửa" | `ValidationResult.java:39-58` | Ai cũng `new` được với tổ hợp vô lý (`valid = true` kèm `failureReason`) |
| Lombok `@Getter` | "Sinh sẵn hàm `getX()`" (Bài 00a §9) | `ValidationResult.java:22` — với `boolean valid` Lombok sinh `isValid()` | Phải viết tay ba getter |
| Cửa sổ có đệm | "Kiểm rộng hơn khoảng chạy thật" | `TS:1251-1252` (±1h xe), `:1389-1390` (±30' người) | Hai chuyến nối đuôi sát nhau được chấp nhận, không có thời gian dọn xe / nghỉ |
| So sánh chặt `<` / `>` trong JPQL | "Chạm mép không phải trùng" | `TR:136`, `:154`, `:172` | Dùng `<=` thì một chuyến khởi hành đúng lúc đệm kết thúc bị coi là trùng |
| `:excludeTripId IS NULL OR t.id <> :excludeTripId` | "Bỏ qua chính chuyến đang sửa" | `TR:135`, `:153`, `:173`, `:190` | Sửa một chuyến sẽ luôn báo "đang bận" — vì nó trùng với chính nó |
| `LEFT JOIN t.coDrivers cd` | "Ghép thêm bảng tài xế phụ, giữ cả chuyến không có ai" | `TR:132`, `:187` | `JOIN` thường làm mất các chuyến không có tài xế phụ — tài xế chính của chúng thành "không bận" |
| `@Transactional(readOnly = true)` bao quanh dry-run | "Mở phiên đọc để chạm được quan hệ LAZY" | `RecommendationService.java:172` | Validator đọc `trip.getRoute()`, `bus.getBusType()`… ngoài phiên ⇒ `LazyInitializationException` — bản dry-run **không** bắt lỗi này (đúng ý) |
| `Math.ceil` + ép `(int)` | "Làm tròn lên rồi bỏ phần thập phân" | `TS:1326`, `:1812` | `(int)(10/8)` = 1 — chuyến 10h chỉ đòi 1 tài xế |
| `Boolean.TRUE.equals(x)` | "So an toàn với null" (Bài 04) | `TS:1395`, `:1419`, `:1443` | `isActive` null ⇒ `NullPointerException` |

---

## §8. Ví dụ tính tay

Chức năng có 🧮 — bắt buộc. Mọi số là **minh hoạ** trừ chỗ ghi rõ "thật".

### 8.1. Cần bao nhiêu người, mỗi người lái bao nhiêu

Công thức validator (`TS:1325-1328`, `:1391-1392`): `requiredDrivers = max(1, ceil(h / 8))`;
`effectiveHours = min(h / assigned, 8)`. Công thức dropdown (`TS:1811-1814`):
`driverShareHours(h) = min(h / requiredDrivers, 8)`.

| Thời lượng `h` | `h / 8` | `requiredDrivers` | Cần phụ xe? (`h > 8`) | Phần chia validator nếu gán đúng tối thiểu | Phần chia dropdown |
|---|---|---|---|---|---|
| 6 | 0,75 → ceil 1 | 1 | Không | 6 / 1 = **6** | 6 |
| 8 | 1,0 → ceil 1 | 1 | **Không** (8 > 8 sai) | 8 | 8 |
| 8,5 | 1,0625 → ceil 2 | 2 | Có | 8,5 / 2 = **4,25** | 4,25 |
| 10 | 1,25 → 2 | 2 | Có | **5** | 5 |
| 17 | 2,125 → 3 | 3 | Có | 17 / 3 ≈ **5,67** | 5,67 |
| 75 (thật — tuyến 4500 phút trong `TripServiceDriverShareTest`) | 9,375 → 10 | 10 | Có | **7,5** | 7,5 |

Nếu Admin gán **nhiều hơn** tối thiểu — chuyến 10h với 3 tài xế — validator chia 10 / 3 ≈ 3,33, nhỏ
hơn 5 của dropdown. Dropdown "khắt khe hơn" ⇒ không bao giờ mời người mà validator sẽ từ chối (bất
biến một chiều).

### 8.2. Luật 8 giờ cho một người, đủ mọi thành phần

Tài xế Dũng. Xét chuyến mới **hôm nay** 13:00–19:00 (6h), Dũng lái chính, có 1 tài xế phụ.

| Thành phần | Chuyến | Cách tính (`sumDrivingHours`, `TS:871-923`) | Giờ |
|---|---|---|---|
| Chuyến A hôm nay 05:00–07:00, Dũng lái một mình, `COMPLETED` | `COMPLETED` **có** trong tập tính giờ (`TS:845-846`) | min(2 / 1, 8) | 2,0 |
| Chuyến B hôm nay 08:00–10:00, Dũng làm **phụ xe** | — | phụ xe ⇒ 0 | 0 |
| Chuyến C **hôm qua** 22:00 → hôm nay 04:00 (6h), Dũng lái | khởi hành **hôm qua** ⇒ không nằm trong ngày (`TR:191`) | không tính | 0 |
| Giờ nền mock `totalDrivingHours24h = 1,5` | ngày xét là **hôm nay** (`TS:916`) | cộng thẳng | 1,5 |
| **Đã có** | | 2 + 0 + 0 + 1,5 | **3,5** |
| Chuyến mới | 6h / 2 người | min(3, 8) | 3,0 |
| **Kiểm** (`TS:1409`) | | 3,5 + 3,0 = 6,5 > 8? | **Qua** |

Cửa sổ bận của chuyến mới: `[12:30, 19:30]`. Chuyến B (08:00–10:00) không giao; chuyến A không giao —
Dũng không bận.

Nếu cùng chuyến đó được xếp vào **ngày mai** với cùng lịch: giờ nền 1,5 **không** được cộng (chỉ cộng
khi xét hôm nay) ⇒ 2 + 3 = 5. Đây là lý do giờ nền được gọi là **mock** (roadmap §4, comment
`TS:905-915`).

Số liệu **thật** về giờ nền: lỗi #12 đo phân bố `totalDrivingHours24h` của 33 tài xế đang hoạt động
là `{0 × 21, 1, 2 × 2, 3, 5, 6, 7, 7.9, 8, 9, 10, 11}`. Ba người có giờ nền 9, 10, 11 **> 8** — hôm
nay họ không nhận được **bất kỳ** chuyến lái nào (mọi chuyến cộng thêm > 0).

### 8.3. Xe: cửa sổ bận và ngưỡng bảo dưỡng

Chuyến mới 06:00–16:00 ⇒ cửa sổ xe `[05:00, 17:00]`. Điều kiện bận (`TR:172`): `dep < 17:00` **và**
`arr > 05:00`.

| Chuyến khác của cùng xe | `dep < 17:00`? | `arr > 05:00`? | Bận? |
|---|---|---|---|
| 01:00–04:00 | Có | 04:00 > 05:00? Không | Không |
| 01:00–05:00 | Có | 05:00 > 05:00? **Không** (chạm mép) | **Không** |
| 01:00–05:30 | Có | Có | **Có** |
| 17:00–20:00 | 17:00 < 17:00? **Không** | Có | **Không** |
| `ACTIVE` 14:00, giờ đến `NULL` | Có | `NULL > 05:00` ⇒ UNKNOWN ⇒ loại | **Không** — lỗi #28; từ 2026-12-18 `validateTripInput` không cho lưu chuyến như thế |

Ngưỡng bảo dưỡng (`Bus.java:42-76`), ngưỡng 5000 ⇒ vùng cảnh báo từ 4500:

| kmSince | Tuyến | `needsMaintenance` (kmSince ≥ 5000) | `isNearMaintenance` (kmSince + tuyến ≥ 4500) | Kết quả |
|---|---|---|---|---|
| 4000 | 450 | Không | 4450 — Không | Qua |
| 4000 | 520 | Không | 4520 — **Có** | Chặn ở luật 5 |
| 4600 | 0 | Không | 4600 — Có | Chặn ở luật 5 (kể cả tuyến 0 km) |
| 5100 | 100 | **Có** | (Có) | Chặn ở luật 4 — câu báo "QUÁ HẠN" |

Luật 4 thật ra đã **nằm trong** luật 5 (≥ 5000 thì chắc chắn ≥ 4500). Nó đứng trước để câu báo nói đúng
bệnh: "đã quá hạn" khác "sẽ sắp quá hạn".

---

## §9. Vì sao thiết kế như vậy + cạm bẫy + kiểm thử

### 9.1. Các quyết định thiết kế

| Quyết định | Tránh được gì | Vì sao không làm cách đơn giản hơn | Nguồn |
|---|---|---|---|
| Business Rule Validation là thành phần **độc lập** với Dự báo | Trộn "có hợp lệ không" với "có nên làm không" | Decision Support dùng cả hai, không cái nào nuốt cái kia | roadmap §3 |
| Dry-run là **vỏ bọc**, không viết lại luật | Hai bộ luật trôi lệch | Viết bản "không ném" riêng ⇒ hai chỗ phải sửa đồng thời mãi mãi | roadmap §5 Phase 3; test so `equals` câu báo của hai đường |
| Chỉ bắt `IllegalArgumentException` | Biến lỗi kỹ thuật thành "không hợp lệ" giả, Phase 7 âm thầm bỏ xe tốt | `catch (Exception)` tiện hơn nhưng giấu bug | roadmap §9 (chủ dự án duyệt 2026-07-20) |
| Một lý do mỗi lần (fail-fast) | Viết lại vùng code nhạy nhất cho một người dùng không cần | Cổng Phase 7 chỉ hỏi đạt / không đạt | roadmap §9 (chủ dự án duyệt) |
| Tên mới `…DryRun` thay vì overload | — | Java không overload được khi chỉ khác kiểu trả về; đổi chữ ký cũ phải sửa bốn lối gọi | roadmap §9 |
| Bằng lái xét **ngày khởi hành** | Duyệt hôm nay cho chuyến tháng sau với bằng hết hạn tuần sau | So với hôm nay là cách cũ, đã gây lỗi #1 | lỗi #1 (2026-07-20) |
| Hằng `8.0` **không** gom thành một hằng số | Nối ba luật độc lập: ngân sách giờ/ngày, trần phần chia mỗi người, ngưỡng "chuyến dài" | Một `MAX_DRIVING_HOURS` sẽ sai nghĩa; đổi một luật kéo theo cả ba | roadmap §9 (2026-07-20) |
| Phụ xe tính 0h, không chịu luật 8h | — | Phụ xe không cầm lái; vẫn phải có mặt nên vẫn kiểm bận và bằng lái | `current_functional_spec.md:177`; lỗi #13 |
| Cờ `TRAVELING` chỉ chặn khi không chuyến `DEPARTED` nào giải thích | Siết: chặn xe chạy hôm nay nhận chuyến tuần sau (vận hành bình thường) và form Sửa mời đúng xe nó từ chối. Nới: xe lệch trạng thái (xe 19) thành gán được | Cả hai hướng đều sai ở một ca khác nhau | lỗi #19; comment `TS:1200-1234` |
| Luật sức chứa ở **validator** | Bán ghế không tồn tại | Một chỗ duy nhất phủ cả 5 lối (tạo, sửa, 2 lối duyệt, dry-run) | lỗi #22 |
| Không validate trong `updateTripStatus` (FSM) | Trộn hai trách nhiệm; NPE khi chuyến chưa có xe | — | lỗi #10 (Bài 05) |
| Recommendation xác nhận lại bằng validator dù bộ chọn đã lọc | Thẻ gợi ý cũ vài giờ vẫn hiện "đủ điều kiện" | Cùng khuôn `confirmAutoAssignedTrip()` | roadmap §9 |
| Vị trí: **cứng cho máy, mềm cho người**, validator không chặn | Máy giao xe đang ở bến khác mà không ai xem lại; còn Admin vẫn điều được xe rỗng có chủ ý | Chặn ở validator thì Admin không điều xe rỗng được, và các chuyến đã có mà lệch chuỗi sẽ thành không sửa được | CM-5 cách B, QĐ-23 (2026-11-17) |
| Luật vị trí xét **hai phía**: đứng ở bến đi, và chuyến kế tiếp đã nhận đi từ bến tới | Màn Đề xuất (xếp thẻ theo lãi, không theo giờ) giao một xe cả Đà Lạt 06:00 lẫn Đà Lạt 18:00 cùng ngày | Chỉ xét phía trước là đủ khi chuyến được xếp theo giờ; Đề xuất và Admin thì không | `verify` CT5b trên DB thật; test `twoCardsOutOfTimeOrder…` |
| Lịch của một người — vị trí, bận, giờ lái — hỏi **riêng từng vai** rồi `TripService` ghép lại | Một câu gộp ba vai bằng `OR` qua `trip_co_drivers` quét cả bảng `trips`: câu vị trí 0,46 s một lần (API form Tạo hơn 2 phút), câu bận 63 ms và câu giờ lái 122 ms (form Tạo, màn Duyệt 23–28 giây) | Gộp `OR` ngắn hơn nhưng MySQL bỏ mọi index; tách vai thì mỗi câu đi theo index khóa ngoại của vai đó | đo trên DB thật 2026-11-17; CT5b và lỗi #35 |
| Khoá sắp xếp "giờ lái trong ngày" được **nhớ** theo từng người (`drivingHoursKey`) | Phép sắp xếp hỏi DB ở mỗi lần so sánh: màn Duyệt thủ công từng gọi `getDrivingHoursForDate` 439 lần cho 30 người | Cùng ý với `standingFirst` của CT5b; hai chỗ `min()` của máy chọn giữ nguyên vì chỉ gọi khoá tối đa hai lần mỗi người | lỗi #35 |

### 9.2. Bug thật đã từng xảy ra ở chức năng này

**Lỗi #1 — bằng lái xét theo hôm nay (2026-07-20).** `Driver.isLicenseValid()` so với
`LocalDate.now()`. Chuyến 2027-01-01 vẫn duyệt được cho tài xế hết bằng 2026-08-01. *Hiểu sai:* "còn
hạn" là thuộc tính của **tài xế**, trong khi thật ra là thuộc tính của **cặp tài xế – ngày chạy**.
Bằng chứng ý định ban đầu: tầng ưu tiên của AI đã so với `departure + 7 ngày`, chỉ bộ lọc gốc chưa
sửa theo. *Sửa:* overload `isLicenseValid(LocalDate)`, cả 6 chỗ trong `TripService` truyền ngày khởi
hành. Một ngày sau (2026-07-21, Decision A), phụ xe cũng bị bắt kiểm bằng lái theo ngày khởi hành —
trước đó validator chỉ kiểm hoạt động + bận cho phụ xe.

**Lỗi #12 — dropdown dùng toàn bộ thời lượng thay vì phần chia (2026-08-04).** Dropdown lọc
`giờ đã có + min(h, 8) ≤ 8` — mô hình "một người lái trọn chuyến", đúng kịch bản validator **từ
chối**. Với tuyến 9h, công thức cũ chỉ hiện 21 người, validator chấp nhận 25 (đo từ phân bố thật).
*Sửa:* `driverShareHours()`. "Sai lệch hiện tại bằng 0" trên các tuyến đang có, nhưng là mìn chờ
tuyến 9h.

**Lỗi #13 — dropdown phụ xe bị lọc bằng luật 8h (2026-09-11).** Validator chưa bao giờ áp luật 8h cho
phụ xe, nhưng form Tạo dùng chung danh sách tài xế cho ô phụ xe ⇒ giấu người hợp lệ. *Sửa:* danh sách
riêng `getAvailableAssistantsForTimeRange()`.

**Lỗi #19 — guard `TRAVELING` chỉ sống ở 1/4 lối gọi (2026-08-12).** Bản cũ hỏi
`excludeTripId.equals(trip.getId())` dưới tên biến `travelingForThisTrip` — một câu về **chuyến**
mang tên một khẳng định về **xe**. Cùng một xe `TRAVELING`: form Tạo từ chối, màn Duyệt nhận. *Bài học
ghi trong roadmap:* đo bán kính của guard **trước** khi khuyến nghị hướng sửa.

**Lỗi #22 — số ghế không bao giờ được so với sức chứa (2026-09-19).** AI chép số ghế chuyến gốc
**trước** khi chọn xe; chuyến 6 (DEPARTED) bán 40 ghế trên xe 22 chỗ. *Sửa:* luật thứ 6 của
`validateBusForTrip`, và AI/màn Duyệt đặt số ghế theo xe được chọn. **#26** (2026-09-24) là hệ quả:
màn Duyệt đánh ★ cho xe mà #22 chắc chắn từ chối, vì số ghế tạm còn sót — sửa bằng cách cho
`approveTrip()` đặt số ghế = sức chứa xe được chọn.

### 9.3. Cạm bẫy và điểm lạ (ghi lại, không sửa)

1. **Lỗi #28 (đã sửa 2026-12-18) — giờ đến `NULL` làm chuyến vô hình với mọi câu kiểm trùng lịch.** Ba câu
   JPQL có vế `arrivalTimeExpected > :start`; `NULL` so sánh ra UNKNOWN ⇒ không bao giờ "bận". Còn
   validator của chính chuyến đó lấy `departure + 5h` nên nó lưu được. Sổ lỗi tái hiện bằng POST tự
   chế: hai chuyến cùng xe, cùng tài xế, cùng giờ, đều lưu được; thêm cả `totalSeats = -5`, giá `-1`,
   `ticketsSold = 999`. Bán kính trên DB thật hôm nay **0** — form thật không sinh ra được. Nay
   `validateTripInput` (`TS:3241`) kiểm giờ, ghế, giá ở service cho cả Tạo lẫn Sửa, và controller ghim số vé, mốc
   mở bán của chuyến mới; ba câu JPQL vẫn như cũ, nhưng không còn chuyến giờ đến `NULL` nào lọt vào.
2. **Lỗi #30 (đã sửa 2026-12-18) — API form Tạo mời xe sẽ bị từ chối.** Lọc km tại giờ đi, không cộng
   km tuyến, với lý do "chưa biết tuyến" — sai, vì JS buộc chọn tuyến trước và gửi `routeId` (từ CT5b).
   Phá nguyên tắc một chiều với tuyến dài (tuyến 9, 4.500 km: mọi xe). Nay bản ba tham số trừ thêm km
   của tuyến, đúng luật validator.
3. **"Cần ruling": giờ khởi hành trong quá khứ vẫn tạo / duyệt được** — không lối nào kiểm
   `departureTime > now` (chỉ job AI có cổng này). **Ruling 2026-12-18:** chặn ở lối Tạo
   (`createTripFromForm`, `TS:3225`), không chặn ở form Sửa — chuyến đang bán bị trễ vẫn phải đổi được xe. Luật
   không nằm trong `createManualTrip` vì lịch thường lệ cũng lưu qua đó và đã tự bỏ khung đã qua theo giờ lúc bắt
   đầu chạy. Lối Duyệt vẫn như cũ.
4. **Kênh cảnh báo luôn `null`.** `validateBusForTrip` trả `String` warning nhưng không nhánh nào trả
   khác `null` (javadoc `TS:1189-1193`); các controller vẫn đặt flash `warning` khi khác null.
   `trip-list.html:322-325` có hiển thị `warning`, còn `pending-trips.html` (nơi `confirm`/`approve`
   redirect về) **không** có chỗ hiển thị — vô hại hôm nay, nhưng nếu ai thêm cảnh báo thật thì nó
   biến mất ở màn Duyệt.
5. **"Một ngày" là ngày lịch của giờ khởi hành.** Chuyến 22:00 → 04:00 cộng trọn 6h vào ngày khởi hành
   và 0h vào hôm sau (§8.2). Đúng như đặc tả nói "single calendar day"
   (`current_functional_spec.md:174`), nhưng nên biết khi bị hỏi về chuyến đêm.
6. **Lỗi #36 (đã kiểm chứng và đã sửa 2026-11-17, cùng lỗi #35) — câu tính giờ lái đếm thiếu tài xế
   phụ.** Câu gộp cũ `findTripsForDriverOnDate` vừa `LEFT JOIN FETCH t.coDrivers cd` vừa lọc
   `cd = :driver` trên chính lần nối đó. Với một chuyến mà người được xét là **tài xế phụ** và chuyến có
   **từ hai** tài xế phụ, Hibernate nạp collection `coDrivers` chỉ gồm chính người đó ⇒ `totalDrivers`
   nhỏ hơn thật ⇒ phần chia **lớn** hơn thật. Bài này từng nêu là nghi vấn; test
   `TripServiceAvailabilityContextTest.drivingHours_ofEveryDriverOnATripWithTwoCoDrivers_isTheTripSharedByThree`
   chạy trên code cũ cho **6,0 giờ** thay vì **4,0** (chuyến 12 giờ, ba người lái). Nay mỗi vai một câu:
   `findTripsForDriverOnDate` (`TR:186-191`) chỉ xét cột `driver`, còn `findTripsForCoDriverOnDate` (cuối
   file) nối `coDrivers` **hai lần** — một lần để lọc, một lần `FETCH` không lọc — nên collection đủ.
   Thường chỉ gặp ở chuyến > 16 giờ (cần ≥ 3 người lái) hoặc khi Admin gán dư tài xế phụ.
   **Bài này từng đoán sai một nửa** ("chặn nhầm, không cho lọt"). Collection thiếu được nạp một lần
   cho cả yêu cầu web, nên người xét sau có thể bị tính **0 giờ**. A/B trên bản sao: code cũ **mời**
   một tài xế phụ cho khung làm họ lên 8,5 giờ/ngày, và từ chối nhầm một ngày đúng 8 giờ (sổ lỗi #36).
7. **Chữ "Odo" trong câu báo bảo dưỡng** in km **kể từ lần bảo dưỡng**, không phải đồng hồ tổng (§4).
8. **Mâu thuẫn comment ↔ code (code thắng):**
   - Comment `TS:1273-1278` nói `findBestAvailableBus()` dùng xe sắp/quá hạn "làm fallback cuối cùng kèm
     log cảnh báo". Code `TS:326-331` **không có** fallback nào — xe chạm ngưỡng bị lọc hẳn. (Ví dụ đã
     biết trong LUẬT CHUNG.) `findBestAvailableDriver()` thì **có** fallback, nhưng về bằng lái sắp hết
     hạn, không phải bảo dưỡng.
   - Javadoc `findBestAvailableDriver()` (`TS:440-446`) liệt kê "Tổng giờ lái trong 24h + thời lượng
     chuyến mới ≤ 8 giờ" — code dùng **phần chia** (`TS:479-480`), không phải thời lượng.
   - `trip_lifecycle_fsm.md` §7 ghi luật bằng lái là `licenseExpiryDate <= today` — code xét ngày khởi
     hành (đã nêu ở Bài 05).
   - `Proj_functions_summary.md` mục 7.6 về fallback bảo trì của AI — đã biết là lệch code (LUẬT CHUNG).
   - Sổ lỗi #28 trích `createManualTrip()` ở `TripService:1006` — số dòng của ảnh chụp 2026-09-24; nay ở
     `TS:1128`.

### 9.4. Test đang giữ chức năng này

| Test | Chốt luật gì |
|---|---|
| `TripServiceValidationDryRunTest.busDryRun_cleanBus_returnsPassWithNoWarning` (`:139`) / `staffDryRun_cleanDriver_returnsPass` (`:149`) | Dữ liệu sạch ⇒ `pass`, warning `null` |
| `…busDryRun_travelingBusWithNoRunningTrip_fails` (`:185`) | Cờ `TRAVELING` không có chuyến giải thích ⇒ từ chối (#19) |
| `…travelingBusExplainedByRunningTrip_nonOverlappingWindow_returnsPass` (`:203`) | Có chuyến `DEPARTED` giải thích và cửa sổ không giao ⇒ qua |
| `…travelingBusExplainedByRunningTrip_overlappingWindow_fails` (`:222`) | Có giải thích nhưng cửa sổ giao ⇒ luật trùng lịch chặn |
| `…travelingBus_sameAnswerWhetherNewAssignmentOrExistingTrip` (`:244`) | Cùng xe, cùng câu trả lời dù là tạo mới hay sửa — đúng bệnh của #19 cũ |
| `…busDryRun_repairingBus_failsWithSameMessageAsThrowingPath` (`:265`) | **Tương đương**: câu báo dry-run `equals` câu `createManualTrip()` ném |
| `…staffDryRun_missingPrimaryDriver_failsWithSameMessageAsThrowingPath` (`:282`) | Như trên cho luật người |
| `…staffDryRun_multipleViolations_reportsOnlyTheFirst` (`:305`) | Thiếu tài xế chính **và** > 8h thiếu phụ xe ⇒ chỉ báo lỗi đầu |
| `…staffDryRun_expiredAssistantLicense_…` (`:328`) / `…validAssistantLicense_returnsPass` (`:351`) | Phụ xe hết bằng vào ngày khởi hành ⇒ từ chối; còn hạn ⇒ qua |
| `…busDryRun_nullBus_propagatesNpeInsteadOfFailing` (`:373`) | `bus = null` ⇒ `NullPointerException` bay ra, **không** thành `fail` |
| `TripServiceSeatCapacityTest` (`:108`–`:214`, 9 test) | 30 > 22 bị từ chối kèm số trong câu báo; = 22 và < 22 qua; xe không loại ⇒ bỏ qua; đường throw cùng luật; AI và màn Duyệt đặt số ghế theo xe; không nhận xe nhỏ hơn số vé đã bán |
| `TripServiceDriverShareTest` (9 test, JUnit thuần) | Bảng phần chia §8.1; biên 8h vẫn 1 người; tuyến 9h lệch 3,5h (21 → 25 người); bất biến một chiều; phần chia ≤ 8h |
| `TripServiceAssistantAvailabilityTest` (5 test) | Người trượt luật 8h vắng ở danh sách tài xế nhưng có ở danh sách phụ xe; phụ xe vẫn bị loại khi khoá / hết bằng / trùng lịch; validator nhận đúng người đó; (lỗi #35) danh sách vẫn xếp người ít giờ lái lên trước |
| `TripServiceAvailabilityContextTest` (5 test) | Nhánh nạp sẵn (Phase 7) cho **cùng** kết quả với nhánh SQL ở các ca biên: bận xe, bận người mọi vai, giờ lái nhiều ngày; (GĐ6) một chuyến giữ chỗ được chính các luật đó nhìn thấy, chỉ trong bộ nhớ; và (lỗi #36) chuyến có hai tài xế phụ: mọi người lái được 12 ÷ 3 = 4 giờ ở **cả hai** nhánh |
| `TripServiceLocationTest` (14 test) và `LocationRuleTest` (8 test) | Vị trí (CT5b): máy chỉ chọn xe/người đúng bến; hai phía của luật; thẻ xét ngược giờ không giao một xe hai lần; nhánh nạp sẵn = nhánh SQL; mọi vai trên xe; dropdown mời đủ, đúng bến lên đầu, có ghi chú; validator không chặn |
| `TripServiceTripInputTest` (10 test, 2026-12-18) | Lỗi #28: Tạo từ chối giờ đến thiếu hay bằng giờ đi, ghế 0 / âm, vé > ghế, giá thiếu / âm; giá 0 được; form Tạo từ chối giờ đi đã qua, còn `createManualTrip` (lịch thường lệ) và form Sửa thì không |
| `AdminTripManagementEditFormPeopleTest` (3 test, 2026-12-18) | 🟣#3: form Sửa không mời người bị khoá, hết bằng, bận; người quá 8h chỉ ở ô Phụ xe; mọi người được mời qua validator ở đúng vai; kíp đang gán chỉ hiện ở vai của chính họ |

**Chưa có test tự động** cho: luật đủ `ceil(h/8)` tài xế và luật trùng vai (grep `src/test` không thấy
"yêu cầu ít nhất" hay "Nhân sự trùng lặp"), luật 8h **qua validator** cho tài xế chính và tài xế phụ
(grep không thấy "vượt 8h"; phần số học chỉ được chốt ở `TripServiceDriverShareTest` cho dropdown), và
hai luật bảo dưỡng qua validator (grep không thấy "SẮP/QUÁ" hay "QUÁ HẠN" trong `src/test`). Phase 3 đã kiểm câu báo
12h/1 tài xế bằng app thật (roadmap §8, 2026-07-20).

### 9.5. Liên kết

- **Chức năng này ảnh hưởng tới:** mọi lối tạo / sửa / duyệt chuyến (Bài 07, 09); thẻ gợi ý (Bài 17);
  gián tiếp màn Gợi ý tài xế (Bài 15 dùng cùng `getDrivingHoursForDate`) và Dashboard (`topLoadedDrivers`).
- **Bị ảnh hưởng bởi:** trạng thái xe và odometer do FSM ghi (Bài 05) và màn Quản lý xe (Bài 01);
  `isActive`, hạn bằng, giờ nền (Bài 04); `distanceKm`, `estimatedDuration` của tuyến (Bài 03); sức
  chứa theo loại xe (Bài 01).

---

## §10. Chuẩn bị bảo vệ

### 10.1. Tóm tắt 1 phút

> Mọi luật vận hành khi xếp chuyến nằm ở hai method trong `TripService`: `validateBusForTrip` kiểm
> sáu luật của xe — không đang sửa, cờ đang chạy phải có chuyến giải thích, không trùng lịch với đệm
> một giờ, chưa quá hạn và không chạm 90% ngưỡng bảo dưỡng sau chuyến, và số ghế không vượt sức chứa.
> `validateStaffForTrip` kiểm đủ số tài xế theo thời lượng chia tám, phụ xe cho chuyến trên tám giờ,
> không ai giữ hai vai, rồi từng người phải đang hoạt động, còn bằng lái vào ngày khởi hành, không trùng
> lịch với đệm ba mươi phút, còn đủ hai ngày nghỉ trong tháng, và tài xế không vượt tám giờ lái mỗi ngày. Cả bốn lối lưu chuyến đều gọi
> chúng. Ở Phase 3 em thêm hai bản dry-run chỉ bọc validator lại để trả kết quả thay vì ném lỗi, dùng làm
> cổng xác nhận cuối cho màn gợi ý tăng cường.

### 10.2. Câu hỏi hội đồng + gợi ý trả lời

**1. (Cái gì) Hệ thống kiểm những luật nào khi xếp xe?**
Sáu luật theo thứ tự trong `validateBusForTrip` (`TS:1195-1304`): không `REPAIRING`; nếu mang cờ
`TRAVELING` thì phải có chuyến `DEPARTED` giải thích; không trùng lịch trong `[đi − 1h, đến + 1h]`;
chưa quá hạn bảo dưỡng; km kể từ bảo dưỡng cộng km tuyến chưa chạm 90% ngưỡng; số ghế không vượt sức
chứa loại xe. Gặp luật đầu tiên bị vi phạm là ném `IllegalArgumentException`.

**2. (Thế nào) Luật 8 giờ được tính ra sao?**
Lấy mọi chuyến **khởi hành trong ngày** của tài xế ở trạng thái chờ duyệt / đang bán / đang chạy / đã
xong; mỗi chuyến tài xế lái được tính bằng thời lượng chia số người lái, tối đa 8h; chuyến làm phụ xe
tính 0 (`TS:871-902`). Nếu ngày đó là hôm nay thì cộng giờ nền mock. Cộng phần chia của chuyến mới, lớn
hơn 8 thì từ chối (`TS:1409`). Đúng 8.0 vẫn được.

**3. (Vì sao) Sao không gom thành một hằng `MAX_HOURS = 8`?**
Vì số 8 mang ba nghĩa khác nhau: ngân sách giờ lái mỗi ngày, trần phần chia của mỗi người trên một
chuyến, và ngưỡng "chuyến dài" buộc có phụ xe và thêm tài xế. Gom lại thì đổi một luật kéo theo hai luật
kia (roadmap §9).

**4. (Thế nào) Dry-run là gì, khác validator gốc ở đâu?**
Hai method public bọc validator gốc trong `try/catch (IllegalArgumentException)`, trả `ValidationResult`
(`TS:1500-1536`). Không thêm, không sửa luật nào — nên test có thể khẳng định câu báo của hai đường
giống hệt nhau. Màn gợi ý dùng nó vì "không hợp lệ" ở đó là kết quả bình thường.

**5. (Vì sao) Sao bản dry-run không bắt mọi `Exception` cho chắc?**
Vì như thế một `NullPointerException` hay lỗi mất kết nối DB sẽ biến thành một câu "không hợp lệ" nghe
rất hợp lý; màn gợi ý sẽ âm thầm bỏ một xe tốt mà log không có gì. Lỗi kỹ thuật phải bay ra ngoài; có
test `busDryRun_nullBus_propagatesNpeInsteadOfFailing` chốt (roadmap §9, chủ dự án duyệt).

**6. (Nếu… thì sao) Một chuyến vi phạm ba luật thì Admin thấy mấy lỗi?**
Một — lỗi đầu tiên theo thứ tự kiểm. Đó là quyết định đã duyệt ở Phase 3: muốn báo đủ phải viết lại
validator gom lỗi, chạm vào vùng code nhạy nhất cho một nhu cầu (cổng đạt / không đạt) không cần nó. Test
`staffDryRun_multipleViolations_reportsOnlyTheFirst` chốt hành vi này.

**7. (Vì sao) Dropdown đã lọc rồi, sao còn validate lúc lưu?**
Dropdown là lớp "không-mời", chạy trên trình duyệt có thể cũ hoặc bị vượt bằng request tự chế; giữa lúc
mở form và lúc bấm lưu, người khác có thể đã xếp tài xế đó. Validator là lớp chặn thật duy nhất. Nguyên
tắc một chiều: dropdown chỉ được hẹp hơn validator — lỗi #12, #13 là hai lần nó bị lệch và đã sửa.

**8. (Thế nào) Sửa một chuyến thì sao nó không tự "trùng" với chính nó?**
Mọi câu kiểm có vế `(:excludeTripId IS NULL OR t.id <> :excludeTripId)` (`TR:135`, `:153`, `:173`,
`:190`). Khi sửa, `updateManualTrip` truyền id chính chuyến (`TS:1165-1166`); khi tạo mới truyền `null`.

**9. (Vì sao) Sao bằng lái xét theo ngày khởi hành chứ không phải hôm nay?**
Vì tài xế phải có bằng hợp lệ **lúc lái**. Trước 2026-07-20 hệ thống so với hôm nay, nên duyệt được chuyến
tháng sau cho người hết bằng tuần sau (lỗi #1). Nay mọi chỗ gọi `isLicenseValid(departure.toLocalDate())`.

**10. (Hạn chế) Phần này còn thiếu gì?**
Nói thật: tới 2026-12-18 service chưa kiểm giờ đến bắt buộc, ghế ≥ 1, giá ≥ 0 — một request tự chế không có
giờ đến sẽ "vô hình" với kiểm trùng lịch (lỗi #28, đã sửa 2026-12-18); API form Tạo từng mời xe sẽ bị từ chối
với tuyến dài (#30, đã sửa 2026-12-18); giờ khởi hành trong quá khứ nay chỉ bị chặn ở lối Tạo, lối Duyệt vẫn
nhận; và mỗi lần chỉ báo một lỗi. Giờ nền
`totalDrivingHours24h` là dữ liệu mock.

**11. (Thế nào) Cửa sổ ±1h và ±30 phút có ý nghĩa gì? Chạm mép có tính là trùng?**
Xe cần một giờ dọn dẹp, người cần ba mươi phút nghỉ, nên khoảng kiểm rộng hơn khoảng chạy thật
(`TS:1251-1252`, `:1389-1390`). So sánh trong JPQL là `<`/`>` chặt: một chuyến đến đúng lúc khoảng đệm
bắt đầu thì **không** coi là trùng (§8.3).

### 10.3. Điểm phải nói thật

- **Rule-based, không phải AI.** Toàn bộ là luật viết tay. Chữ "AI" trong `findBestAvailableBus/Driver`
  và log "[AI]" chỉ là tên gọi; AI chọn bằng chính các hàm kiểm này.
- **`totalDrivingHours24h` là giờ nền mock**, chỉ cộng khi xét **hôm nay**, không tự reset (không có
  cron — roadmap §4); comment nói về "IoT/GPS" là hướng tương lai, hệ thống không có GPS (`TS:905-915`).
- **Không có đăng nhập / CSRF tắt** — các "POST tự chế" trong bài gửi được chính vì thế.
- **Lịch sử chuyến là mô phỏng** (profile `backfill`) và được dựng **không qua** validator; tính hợp lệ
  được bảo đảm "bằng cách dựng" (roadmap §9 Phase 5).
- **Các lỗ đã đóng gần đây**: #28 (kiểm đầu vào ở service) và chặn giờ đã qua ở lối Tạo, #30 (API form
  Tạo), 🟣#3 (form Sửa mời người bị khoá) — cùng sửa 2026-12-18. Còn lại: lối Duyệt nhận chuyến đã quá giờ —
  nêu thẳng nếu bị hỏi về kiểm dữ liệu đầu vào.

---

## §11. Bài tập tự kiểm tra

**Câu hỏi ngắn**

1. Chuyến 8 giờ đúng có cần phụ xe không? Cần mấy tài xế?
2. Validator chạy luật xe trước hay luật người trước? Nếu xe đang `REPAIRING` **và** thiếu tài xế chính,
   Admin thấy câu nào?
3. Vì sao `findTripsForDriverOnDate` tính cả chuyến `COMPLETED`, còn các câu kiểm bận thì không?
4. Phụ xe đang có 7,5h lái trong ngày được nhận thêm một chuyến 3h làm phụ xe không? Vì sao?
5. `validateBusForTripDryRun(null, trip, null)` trả về gì?
6. Một chuyến khác của cùng xe chạy 17:00–20:00. Chuyến mới 06:00–16:00 có bị coi là trùng không? Nếu
   chuyến kia chạy 16:30–20:00 thì sao?
7. Kênh `warning` của `validateBusForTrip` hôm nay có khi nào khác `null` không?

**Bài tự trace.** Admin **sửa** chuyến #70 (đang `ACTIVE`, tài xế chính Em), chỉ đổi giờ đến muộn thêm
1 tiếng. Ngày đó Em đã có chuyến #71 khởi hành ngay sau giờ đến mới 20 phút. Viết chuỗi
`Controller → Service → Repository → view`, nói rõ `excludeTripId` bằng mấy, câu nào chặn, câu báo và
màn hình Admin thấy.

**Câu đọc code.** `TS:1326-1328`:

```java
int requiredDrivers = (int) Math.ceil(durationHours / 8.0);
if (requiredDrivers < 1)
    requiredDrivers = 1;
```

Khi nào dòng `if` có tác dụng? Nếu đổi `Math.ceil` thành `Math.round`, chuyến 10h và chuyến 13h đòi
mấy tài xế, và luật 8h của từng người còn đúng không?

**Bài tính tay 🧮.** Tài xế Giang, xét ngày **mai**. Ngày mai Giang có: chuyến P 05:00–09:00 làm tài xế
chính cùng 1 tài xế phụ (`ACTIVE`); chuyến Q 10:00–11:30 làm phụ xe; giờ nền mock 4. Admin muốn xếp
Giang làm tài xế phụ (tổng 2 tài xế) cho chuyến 14:00–23:00. (a) Giờ đã có? (b) Phần chia chuyến mới? (c)
Qua luật 8h không? (d) Chuyến mới có cần phụ xe không?

<details><summary>Đáp án</summary>

**Câu hỏi ngắn**

1. Không cần phụ xe: luật là `h > 8.0` (`TS:1350`), 8 > 8 sai. `ceil(8/8) = 1` tài xế.
2. Xe trước: mọi lối gọi `validateBusForTrip` rồi mới `validateStaffForTrip`. Thấy *"Xe … đang được bảo
   trì/sửa chữa, không thể gán vào chuyến!"* — fail-fast nên không tới luật người.
3. Giờ lái là lượng **đã lái hoặc sẽ lái trong ngày** — chuyến xong sáng nay vẫn là giờ đã lái
   (`TS:845-846`). Bận là câu hỏi **có đang chiếm khoảng thời gian này không** — chuyến đã xong không
   chiếm gì nữa (`TS:792-793`).
4. Được, nếu không trùng lịch, đang hoạt động và còn bằng: validator **không** kiểm giờ lái của phụ xe
   (`TS:1442-1459`), và chuyến làm phụ xe tính 0h.
5. Không trả gì — ném `NullPointerException` ở `bus.getStatus()` (`TS:1196`); wrapper chỉ bắt
   `IllegalArgumentException` (test `:371`).
6. Cửa sổ xe `[05:00, 17:00]`. Chuyến 17:00–20:00: `17:00 < 17:00` sai ⇒ không trùng. Chuyến 16:30–20:00:
   `16:30 < 17:00` và `20:00 > 05:00` ⇒ **trùng** ("Xe … đang bận trong khoảng thời gian này!").
7. Không — mọi nhánh hoặc ném, hoặc `return null` (`TS:1303`).

**Bài tự trace**

`POST /admin/trip-management/trips/update` → `ATM.updateTrip()`: nạp chuyến, `editRefusalReason` (ACTIVE
sửa được), pre-check trạng thái (không đổi) → chép giờ mới vào `existingTrip` → `updateManualTrip()`
(transaction): `validateTripInput` — giờ đến sau giờ đi, ghế ≥ vé, giá → `validateBusForTrip(bus, trip, 70)` (giả sử xe qua) →
`validateStaffForTrip(trip, 70)`: cửa sổ người = `[đi − 30', đến mới + 30']`. Chuyến #71 khởi hành **20
phút** sau giờ đến mới ⇒ nằm trong 30 phút đệm ⇒ `existsOverlappingTripForDriver(Em, …, excludeTripId =
70)` trả `true` (chuyến #71 khác 70 nên không bị loại) ⇒ ném *"Tài xế chính Em đang bận ở chuyến khác!"*
→ rollback → `catch (Exception)` `ATM:530-532` → flash "Lỗi: Tài xế chính Em đang bận ở chuyến khác!" →
`redirect:/admin/trip-management/trips/edit/70` → form sửa nạp lại **từ DB** với giờ đến cũ.

**Câu đọc code**

`if` có tác dụng khi `durationHours ≤ 0` (giờ đến trùng hoặc trước giờ đi — `ceil(0) = 0`), bảo đảm tối
thiểu 1. Đổi sang `Math.round`: 10h → round(1,25) = 1 tài xế; 13h → round(1,625) = 2. Chuyến 10h với 1
tài xế: phần chia = min(10/1, 8) = 8 — luật 8h vẫn chặn **ngày** nếu đã có giờ khác, nhưng một người
được phép "lái" một chuyến 10h vì phần chia bị cắt ở 8; tức trần mỗi người bị lách. `ceil` bảo đảm
`h / requiredDrivers ≤ 8` luôn đúng.

**Bài tính tay**

(a) Chuyến P: 4h / 2 người = 2,0. Chuyến Q: phụ xe ⇒ 0. Giờ nền: ngày mai ≠ hôm nay ⇒ **không** cộng.
Tổng **2,0**. (b) Chuyến mới 9h, 2 tài xế ⇒ min(9/2, 8) = **4,5**. (c) 2,0 + 4,5 = 6,5 ≤ 8 ⇒ **qua** luật
8h (với điều kiện không trùng lịch: cửa sổ `[13:30, 23:30]`, Q kết thúc 11:30 ⇒ không giao). (d) 9 > 8 ⇒
**cần** phụ xe; `ceil(9/8) = 2` tài xế — đã đủ.

</details>

---

## Tóm tắt 5 điều quan trọng nhất

1. **Hai validator** trong `TripService` giữ mọi luật: 6 luật xe, rồi luật người; ném
   `IllegalArgumentException` ở lỗi đầu tiên. Bốn lối lưu chuyến cùng gọi chúng, xe trước người sau.
2. **Hai cửa sổ**: xe ±1h, người ±30'; "trùng" là giao thật, chạm mép không tính; `excludeTripId` để
   chuyến đang sửa không trùng chính nó.
3. **Luật 8h tính theo phần chia** (`min(h / số người lái, 8)`), cộng các chuyến khởi hành cùng ngày lịch,
   phụ xe 0h, giờ nền mock chỉ khi xét hôm nay; đúng 8.0 vẫn qua.
4. **Dry-run (Phase 3)** chỉ là vỏ bọc, bắt đúng `IllegalArgumentException`, trả một lý do; dùng làm cổng
   cuối của màn Gợi ý.
5. **Hai lớp bảo vệ, một chiều**: dropdown/API/AI chỉ được hẹp hơn validator. Đã đóng 2026-12-18: #28 (kiểm
   dữ liệu đầu vào ở service, giờ đi đã qua bị chặn ở lối Tạo), #30 (API form Tạo), 🟣#3 (ô người của form Sửa
   dùng danh sách đã lọc).
