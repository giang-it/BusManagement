# BusManagement — Báo cáo tổng hợp lỗi & thiết kế (bản cập nhật)

> Cập nhật dựa trên đối chiếu trực tiếp với `repomix-output.xml` mới nhất + các thay đổi thực hiện trong phiên làm việc này (sửa logic giờ lái Phụ xe). Mục tiêu: phản ánh đúng trạng thái **ĐÃ FIX** vs **CÒN MỞ**, tránh Codex/AI khác sửa nhầm chỗ đã xong.

| Số lượng | Danh mục |
|---|---|
| **4/4** | 🔴 Lỗi logic nghiêm trọng — **đã fix hết** |
| **4/5** | 🟡 Cảnh báo thiết kế — đã fix 4, còn mở 1 (Warn #5 đã fix ở Phase 0) |
| **2/3** | 🔵 Thiếu nhất quán — đã fix 2, còn mở 1 |
| **2/4** | 🟣 Vấn đề Phụ xe (Codex review) — đã fix 2, còn mở 2 *(#3: nửa form tạo xong từ 2026-06-17, nửa form sửa xong 2026-12-18)* |

---

## 🔴 Lỗi logic nghiêm trọng — TẤT CẢ ĐÃ FIX ✅

### Bug #1: `BusStatus.TRAVELING` không tự động cập nhật — ✅ ĐÃ FIX
`TripService.updateTripStatus()` giờ đồng bộ: `ACTIVE→DEPARTED` set `bus.status = TRAVELING`; `DEPARTED→COMPLETED` set `bus.status = READY`.

### Bug #2: `coDrivers` kiểu `List<User>` gây type mismatch — ✅ ĐÃ FIX
`Trip.coDrivers` đã đổi thành `List<Driver>`, nhất quán với `driver` và `assistant`.

### Bug #3: `cancelTrip()` bypass FSM — ✅ ĐÃ FIX
`AdminTripManagementController.cancelTrip()` giờ gọi `tripService.updateTripStatus(id, CANCELLED)`, có `catch (IllegalStateException)` riêng khi transition không hợp lệ (VD `COMPLETED → CANCELLED`).

### Bug #4: `BusType.getSuitableBusType()` trùng lặp — ✅ ĐÃ FIX
Field `suitableBusType` + method trùng đã bị xóa khỏi `BusType.java`. Xác nhận qua code hiện tại: `BusType` chỉ còn `id`, `typeName`, `capacity`.

---

## 🟡 Cảnh báo thiết kế

### Warn #1: RouteStation không được seed — ✅ ĐÃ FIX
`DataInitializer.java` giờ có hàm `linkRouteStation()` được gọi thật cho mỗi Route (`linkRouteStation(r, from, 1); linkRouteStation(r, to, 2);`). Bảng `route_stations` có dữ liệu, không còn rỗng.

### Warn #2: `createManualTrip()` set `ACTIVE` ngay, bỏ qua `PENDING_APPROVAL` — ⚠️ **CÒN MỞ**
Chưa xử lý. Vẫn cần quyết định rõ: trip thủ công có nên qua `PENDING_APPROVAL` để nhất quán với flow AI-suggested hay không.

### Warn #3: `findBestAvailableBus()` filter `READY` có rủi ro do Bug #1 — ✅ ĐÃ FIX (hệ quả của Bug #1)
Vì Bug #1 đã fix (bus tự chuyển `TRAVELING` khi `DEPARTED`), rủi ro "xe TRAVELING vẫn mang status READY" không còn xảy ra.

### Warn #4: `AdminTripManagementController` inject Repository trực tiếp — ⚠️ **CÒN MỞ**
Đã verify lại: controller vẫn `@RequiredArgsConstructor` với `TripRepository`, `RouteRepository`, `BusRepository`, `DriverRepository` **song song** với `TripService`, và gọi thẳng repository ở form tạo/sửa chuyến (`routeRepository.findAllWithStations()`, `busRepository.findAll()`, `tripRepository.findByIdWithDetails()`…). Vi phạm layered architecture vẫn còn nguyên. *(Cập nhật 2026-10-22: riêng trang danh sách đã đi qua `TripService.getTripsForList()` từ GĐ2 của đợt thiết kế lại dự báo; trước đó `listAllTrips()` gọi thẳng `tripRepository.findAllWithDetails()`, và hàm này đã bị xoá.)*

### Warn #5: `ddl-auto` xóa dữ liệu mỗi lần restart — ✅ **ĐÃ FIX (Phase 0, 2026-07-16)**
Đã tách profile: mặc định `ddl-auto=update` (giữ dữ liệu, `DataInitializer` không chạy), profile `demo` mới dùng `create-drop` + seed lại. `DataInitializer` được gate bằng `@Profile("demo")` — đây mới là mấu chốt, vì chỉ đổi `ddl-auto` là chưa đủ (bean này gọi `deleteAll()` toàn bộ bảng).

Phát sinh trong lúc fix: phát hiện `mvnw test` cũng đang xóa DB thật (không có `src/test/resources/`, test dùng luôn config của app). Đã cách ly bằng DB test riêng `busmanagement_test`.

Còn tồn: chưa có công cụ migration (Flyway/Liquibase) — schema tiến hóa dựa vào `update` của Hibernate.

---

## 🔵 Thiếu nhất quán

### Incon #1: Route dùng String tự do cho điểm đi/đến — ✅ ĐÃ FIX
`Route.java` đã xóa hẳn 2 field `departurePoint`/`destinationPoint` (String). Điểm đi/đến giờ suy ra từ `RouteStation.stopOrder` qua `getDepartureStation()`/`getDestinationStation()`/`getDeparturePointDisplay()`. `routeStations` dùng `@BatchSize(20)` để tránh `MultipleBagFetchException` khi xung đột với `Trip.coDrivers`.

### Incon #2: `hasAlreadySuggested()` thiếu check `DEPARTED`/`COMPLETED` — ✅ ĐÃ FIX
Đã verify: `blockingStatuses` hiện gồm đủ `PENDING_APPROVAL`, `ACTIVE`, `DEPARTED`, `COMPLETED`. `CANCELLED` cố tình để ngoài danh sách chặn (cho phép AI đề xuất lại nếu chuyến tăng cường cũ bị hủy).
> *(2026-11-25, route pairs CT8c, commit `fb6bc9b`: `hasAlreadySuggested` đã được thay bằng `hasPendingExtra`, xét theo khung. Chỉ chuyến tăng cường `PENDING_APPROVAL` trong khung mới chặn. Chuyến đã duyệt không chặn nữa mà góp ghế vào tỉ lệ của khung. `CANCELLED` vẫn không chặn. Xem `route_pairs_decisions.md` QĐ-24 mục 6 và `test_case.md` nhóm 4.2.)*

### Incon #3: `countBusyTripsAnyRole`/`findAllTripsByDriverOnDate` là dead code — ⚠️ **CÒN MỞ**
Vẫn tồn tại trong `TripRepository`, chưa được gọi ở đâu trong `TripService`. Trùng chức năng với cặp `existsOverlappingTripForDriver`/`findTripsForDriverOnDate` đang dùng thật. Cần xóa hoặc migrate.

---

## 🟣 Vấn đề Phụ xe (từ Codex review)

### #1: Ràng buộc giờ lái áp dụng sai cho Assistant trong AI auto-assign — ✅ ĐÃ FIX (phiên làm việc này)
- `findBestAvailableDriver()` giờ nhận thêm tham số `boolean isAssistantRole`. Khi `true`, bỏ điều kiện `getDrivingHoursForDate() + effectiveHours <= 8.0`, chỉ còn: active, không trùng vai trò, bằng lái còn hạn, không bận trong cửa sổ thời gian.
- `autoAssignResources()`: driver chính và coDriver truyền `isAssistantRole=false`; assistant truyền `true`.
- Thêm mới `getAvailableAssistantsForTrip()` cho luồng duyệt thủ công (không áp trần 8h), và `AdminTripController`/`approve-form.html` đã cập nhật dùng `availableAssistants` riêng cho dropdown phụ xe thay vì dùng chung `availableDrivers`.
- **Lưu ý quan trọng phát sinh sau khi fix:** hiện tại phụ xe **không có bất kỳ trần giờ làm việc nào** (chỉ còn ràng buộc không trùng lịch) — đây là khoảng trống nghiệp vụ có sẵn từ spec gốc (không phải bug do bản sửa này gây ra), đã bàn với Giang và **quyết định tạm thời**: giữ nguyên, không chặn cứng, có thể bổ sung cảnh báo mềm (soft warning) ở lần sửa sau nếu cần. Đây là điểm cần theo dõi tiếp, không phải đã đóng hoàn toàn về mặt nghiệp vụ.

### #2: Mâu thuẫn hiển thị vs validate khi thiếu phụ xe (chuyến >8h) — ⚠️ **CÒN MỞ**
`approve-form.html` (khu vực hiển thị kết quả AI auto-assign) vẫn hiện thông báo "Chuyến vẫn có thể chạy nhưng không có phụ xe" mà **không** disable nút "Xác nhận & Kích hoạt", trong khi `validateStaffForTrip()` sẽ chặn cứng (`throw IllegalArgumentException`) nếu chuyến >8h thiếu assistant. Cần đồng bộ: disable nút + ghi rõ đây là hard block khi rơi vào trường hợp này.

**Đo lại 2026-12-23 — chỉ còn sai ở câu chữ.** Chuyến AI trên 8 giờ mà không có phụ xe thì `autoAssignResources` đã báo thất bại, nên không tới màn 1-click này. Chuyến ngắn thì phụ xe là tùy chọn, nút Xác nhận dùng được là đúng. Nhưng câu *"Tất cả phụ xe đều bận hoặc đã đủ 8h"* sai: vòng dự báo **không tìm** phụ xe (không chỗ nào trong đường tạo vòng gọi `setAssistant`; 14/14 chuyến của 7 vòng trên DB thật có `assistant_id` NULL), và phụ xe không bị áp luật 8 giờ. Đề xuất: đổi thành "Chuyến này không có phụ xe (không bắt buộc với chuyến từ 8 giờ trở xuống)". *(Chủ dự án, 2026-12-23: chỉ thuộc frontend, để sửa sau.)*

### #3: `trip-create-form.html`/`trip-edit-form.html` hiển thị toàn bộ DB thay vì lọc động — ✅ **ĐÃ FIX** (form tạo từ 2026-06-17; form sửa 2026-12-18, commit `8182da3`)
*(Câu gốc, giữ nguyên để không xoá dấu vết:)* Chưa gọi API `/api/admin/trips/available-resources` để lọc xe/tài xế rảnh theo thời gian như wizard đã làm ở nơi khác.

**Đính chính 2026-09-19 — mục này đã cũ nửa câu ngay từ lúc được đưa vào `docs/`.** Form **tạo** đã gọi API lọc động từ commit `27f38de` (2026-06-17), tức trước cả khi câu trên vào repo docs (`07af949`, 2026-07-14). Từ 2026-09-11 (lỗi #13 trong `docs/todo/current_bugs_found.md`, commit `a6e28af`) API đó còn trả thêm danh sách `assistants` riêng, nên nửa "form tạo" **đóng**.

Nửa **form sửa** thì vẫn đúng đến hôm nay, đo trên code và DB thật: `AdminTripManagementController.showEditTripForm():232` đổ `driverRepository.findAllWithUser()` — **36/36** hồ sơ, kể cả **3** tài xế đã khóa và **2** tài xế hết bằng lái, tức 5 người `validateStaffForTrip()` từ chối ngay khi submit — vào cả dropdown Tài xế chính lẫn Phụ xe (`trip-edit-form.html:95` và `:108`, không `th:if` nào), chưa kể ai trùng lịch / quá giờ tuỳ từng chuyến. Trong khi ô **Xe** của chính màn đó **có** lọc (`:222`, qua `tripService.getAvailableBusesForTrip(id)`). Đây là chiều ngược với lỗi #13: màn sửa **mời người sẽ bị từ chối** — validator vẫn chặn ở bước lưu nên không mất dữ liệu, chỉ là khoảng trống ở lớp "không-mời" mà project đã nêu thành nguyên tắc từ #12/#18/#19/#20. Xử lý là một quyết định riêng của chủ dự án (xem `THESIS_ROADMAP.md` §8 mục 2026-09-19), không gộp vào bản sửa nào đang có.

**Đo lại 2026-12-16 — vẫn mở; chủ dự án tự gặp lỗi này khi thử app.** Dòng code nay là `AdminTripManagementController.java:291` (`withPeopleAtStartFirst(trip, driverRepository.findAllWithUser())`; CT5b chỉ thêm phần xếp theo vị trí). Trên bản sao DB thật: form Sửa chuyến #51779 mời đủ 3 tài xế bị khóa (#4, #22, #34) và 2 người hết bằng (#35, #36) ở cả hai ô; lưu với #34 → *"Lỗi: Tài xế chính TX Bị Khóa đã bị khóa (ngừng hoạt động)!"*. API của form Tạo (tuyến 10, hai khung giờ) không mời ai trong 5 người đó. Chi tiết ở `docs/todo/current_bugs_found.md`, mục "Rà soát toàn bộ … (2026-12-16)".

**Ruling 2026-12-18: sửa.** Form Sửa dùng cùng hai danh sách đã lọc của màn Duyệt tay (tài xế riêng, phụ xe riêng — bài học #13), luôn kèm người đang được gán, giống ô Xe. Với lượt của vòng dự báo còn chờ duyệt, các ô kíp bị khoá theo ruling #37 nên không cần lọc. Thứ tự: sau #37 + #38. Xem mục "Ruling của chủ dự án (2026-12-18)" trong `current_bugs_found.md`.

**✅ Bản sửa (2026-12-18, commit `8182da3`).**
- **Code.** `AdminTripManagementController.showEditTripForm()` (`:303-307`): ô Tài xế chính lấy `tripService.getAvailableDriversForTrip(id)`, ô Phụ xe lấy `getAvailableAssistantsForTrip(id)`. Đây là hai danh sách của màn Duyệt tay: cùng luật active, bằng còn hạn vào ngày khởi hành, không trùng lịch; phụ xe không chịu trần 8 giờ. Các ô Tài xế phụ (`driversForJs`, `:338`) dùng danh sách tài xế.
- **Kíp đang gán.** Mỗi ô được cộng người **đang** giữ đúng vai đó qua `withAssigned()` (`:584`, so theo `userId`), kể cả khi nay không hợp lệ, để ô chọn hiện đúng lựa chọn hiện tại, như ô Xe.
- **Template.** `trip-edit-form.html`: ô Phụ xe lặp `${assistants}` thay vì `${drivers}`.
- **Dọn code.** `withPeopleAtStartFirst()` trong `TripService` không còn ai gọi nên đã xoá: hai danh sách lọc đã xếp người đứng ở bến đi lên đầu.
- **Hạn chế, giống ô Xe.** Danh sách tính theo giờ đã lưu; Admin đổi giờ trên form thì danh sách không tính lại. Bước lưu vẫn kiểm lại đủ luật.

**Kiểm chứng (2026-12-18).**
- **Test tự động.** `AdminTripManagementEditFormPeopleTest` có 3 test, gọi thẳng `showEditTripForm` trong Spring context:
  - người bị khoá, hết bằng, bận đều không được mời;
  - người đã lái 6 giờ có ở ô Phụ xe nhưng không có ở ô Tài xế chính;
  - mọi người được mời đều qua `validateStaffForTripDryRun` ở đúng vai;
  - kíp của một chuyến đã hủy (nay không hợp lệ) chỉ hiện ở vai của chính họ.
- **Thử phá.** Đổ lại `findAllWithUser()` thì cả 3 test đỏ; test luật một chiều in đúng câu *"… đã bị khóa (ngừng hoạt động)!"*. Bỏ `withAssigned` thì test kíp đang gán đỏ. Cho ô Phụ xe dùng danh sách tài xế thì test trần 8 giờ đỏ.
- **Bản sao DB thật, chuyến #51779** (cổng 8098, job đêm tắt; code HEAD trên cổng 8097 cùng bản sao để đối chứng):

  | | Tài xế chính | Phụ xe | Có người bị khoá (#4, #22, #34), hết bằng (#35, #36)? | Thời gian trang |
  |---|---|---|---|---|
  | Trước | 36 | 36 | có | 3,6–3,7 s |
  | Sau | 13 | 15 | không | 5,3–5,5 s |

  Trang chậm thêm khoảng 1,8 giây, ngang màn Duyệt tay (6–6,7 s sau lỗi #35), vì tính đúng hai danh sách đó.
- **Chuyến #51802** (khởi hành hôm nay, nên giờ lái trong ngày được tính): 12 tài xế, 21 phụ xe — khác biệt của bài học #13.
- **Lượt vòng dự báo.** Lượt đã duyệt (#51905) mở bình thường. Trên bản sao, chuyển vòng đó về chờ duyệt bằng SQL thì trang vẫn mở: các ô xe, kíp `disabled`, kèm lý do. Log 0 lỗi template.
- **DB thật** giống hệt trước và sau (`CHECKSUM TABLE` 6 bảng).

### #4: Dropdown co-driver không loại trừ lẫn nhau trên FE — ⚠️ **CÒN MỞ**
Admin có thể chọn trùng tài xế phụ trên giao diện, chỉ bị chặn khi submit lên server.

**Đo lại 2026-12-23:** chỉ còn ở màn Duyệt thủ công (`approve-form.html`): chọn cùng một người làm tài xế chính và tài xế phụ được, trang không báo gì; `validateStaffForTrip` từ chối lúc gửi. Form Tạo và form Sửa đã chặn. Đề xuất: dùng lại cách chặn của hai form đó. *(Chủ dự án, 2026-12-23: chỉ thuộc frontend, để sửa sau.)*

---

## Tổng kết việc cần làm tiếp (theo độ ưu tiên đề xuất)

1. **#2 (Phụ xe)** — đồng bộ UI/validate khi thiếu phụ xe cho chuyến >8h (rủi ro UX cao nhất, dễ gây hoang mang Admin).
2. **Warn #2** — quyết định rõ trip thủ công có qua `PENDING_APPROVAL` không.
3. **#3, #4 (Phụ xe)** — lọc động tài nguyên + loại trừ trùng lặp trên `trip-create-form`/`trip-edit-form`. *(Đính chính 2026-09-19: nửa `trip-create-form` của #3 đã xong từ 2026-06-17 — chỉ còn `trip-edit-form`; xem mục #3.)* *(Cập nhật 2026-12-18: nửa `trip-edit-form` của #3 đã sửa — chỉ còn #4.)*
4. **Warn #4** — refactor `AdminTripManagementController` để không inject Repository trực tiếp.
5. **Incon #3** — dọn dead code `countBusyTripsAnyRole`/`findAllTripsByDriverOnDate`.
6. ~~**Warn #5** — tách profile `dev`/`prod` cho `ddl-auto`~~ — **đã làm ở Phase 0** (xem Warn #5 ở trên). Hóa ra không thể "để cuối": đây là điều kiện tiên quyết cho toàn bộ pillar Decision Support (`docs/development/THESIS_ROADMAP.md`, Phase 5-7), không chỉ ảnh hưởng khi deploy thật.