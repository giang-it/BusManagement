# Kế hoạch và tiến độ Phase 9: đặt vé làm đầu vào cho dự báo và điều chuyến

> **File theo dõi qua nhiều phiên.** Cuối mỗi phiên làm việc phải cập nhật:
> - mục 1 (trạng thái);
> - mục 2 (bảng giai đoạn);
> - mục 3 (đánh `[x]`, kèm ngày và chỗ kiểm chứng);
> - thêm một dòng vào mục 5 (nhật ký).
>
> Tài liệu liên quan:
> - Quyết định: [`booking_decisions.md`](booking_decisions.md) (ĐV-1…ĐV-15, phát hiện F-1…F-4).
> - Đợt trước: [`route_pairs_progress.md`](route_pairs_progress.md) (CT0–CT9 xong; CT10 là tài liệu, bài học, bảo vệ).
> - `THESIS_ROADMAP.md` vẫn là tracker chung. §7 trỏ về file này, §8 ghi một mục ngắn cho mỗi phiên.

## Bắt đầu một phiên mới: đọc theo thứ tự

1. `THESIS_ROADMAP.md`: §7 và §10.
2. File này: mục 1, 2 và giai đoạn đang làm ở mục 3.
3. `booking_decisions.md`: mục 2 (bảng ĐV) và mục 4 (phát hiện).

---

## 1. Trạng thái hiện tại (cập nhật 2026-12-02)

- **Mốc thời gian** (chủ dự án, 2026-12-01): bảo vệ khoảng 31/12. Code phải xong trước khoảng **11/12**; 20 ngày còn lại để học và viết báo cáo.
- **Đã chốt:** ĐV-1…ĐV-15 (2026-12-02).
- **Kế hoạch được duyệt** ngày 2026-12-02 (*"duyệt kế hoạch, bắt đầu P9-1 đi. trước khi làm, hãy đảm bảo nó logic, nhất quán và tối ưu với project"*), kể cả thứ tự làm (T6 lúc bàn).
- **P9-1 xong và đã commit ngày 2026-12-02** (`1f3c09d`, chủ dự án: *"commit đi"*; chưa push): entity `Booking`, `BookingService`; `mvnw test` 344/344 (+10); thử làm hỏng 6 chỗ, mỗi chỗ đúng test của nó đỏ; app trên bản sao DB khởi động sạch, tự tạo bảng `bookings`; DB thật giống hệt. Chi tiết ở mục 3.
- **P9-2 xong và đã commit ngày 2026-12-02** (`3af072e` code + test, `26181e1` tài liệu; chủ dự án: *"commit đi"*; chưa push): form "Bán vé tại quầy", chặn huỷ/xoá chuyến có vé dưới khoá, form Sửa đếm vé mới nhất, `Trip` mang `@DynamicUpdate`; `mvnw test` 351/351 (+7); thử làm hỏng 6 chỗ, mỗi chỗ đúng test của nó đỏ; bản sao DB: đoàn 30 người → job 10 giây tạo chuyến tăng cường sau ~7 giây, hai quầy cùng bán 2 chỗ cuối → một bán được, một bị từ chối; DB thật giống hệt. **Bậc 1 xong.** Chi tiết ở mục 3.
- **P9-3 xong và đã commit ngày 2026-12-02** (`3128f52` sửa câu báo, `9b5cac9` code + test, `786e970` tài liệu; chủ dự án: *"commit đi"*; chưa push): khách ảo đặt vé là bước đầu tiên của job đêm (`config/SimulatedCustomers`); `mvnw test` 361/361 (+10); thử làm hỏng 5 chỗ; job đêm thật trên bản sao DB: lần chạy chuyển giao đặt 1.135 khách, 18 bị từ chối, 116 khung, ~9 giây; chạy lại +0; DB thật giống hệt. Chi tiết ở mục 3.
- **P9-4 xong và đã commit ngày 2026-12-02** (`4a066ec` code + test, `ca53f09` tài liệu; chủ dự án: *"commit đi"*; chưa push): bước đóng khung thôi rót vé (chuyến giữ đúng số vé đã đặt); dự báo học số người bị từ chối (D1: khung bị chặn ở vé + số bị từ chối); job đêm không đóng khung khi bước khách ảo lỗi; nhãn "bán hết" → "bị chặn" ở màn Dự báo. `mvnw test` 365/365 (+4); thử làm hỏng 5 chỗ; trên bản sao, so code trước/sau P9-4: không có dòng bị từ chối thì Dự báo, Đề xuất, What-if, Kế hoạch cặp tuyến giống hệt từng số; job đêm thật đóng 4 chuyến với đúng số vé đã đặt; DB thật giống hệt. **Bậc 2 xong.** Chi tiết ở mục 3.
- **P9-5 xong ngày 2026-12-03, chưa commit:** màn "Khung đã chạy" (`/admin/analytics/slot-outcomes`): mỗi khung đã chạy xong trong 7 / 30 ngày — ghế, xe chuẩn, vé, bị từ chối, ghế trống — và dòng tổng: tỉ lệ lấp đầy, "phục vụ được" (vé ÷ (vé + bị từ chối), chỉ trên khung có dữ liệu đặt vé), số khung chạy dưới một xe chuẩn (mục 4A). `mvnw test` 369/369 (+4); thử làm hỏng 6 chỗ; bản sao DB thật: 106 và 433 dòng khớp từng ô với SQL độc lập. **Bậc 3 xong.** Chi tiết ở mục 3.
- **DB thật đang chạy bậc 2:** code P9-3 từ 02/12 18:33, code P9-4 từ 02/12 23:44 (app chủ dự án mở từ VS Code; lần chạy bù đóng 4 chuyến 18:00 giữ đúng vé đã đặt, đã kiểm chỉ đọc). ĐV-15 cần ít nhất 7 ngày dữ liệu đặt vé trước buổi demo — tính từ 02/12 là đủ trước 09/12; job đêm chỉ chạy khi app chạy (01:00, hay chạy bù khi mở app), nên hãy mở app mỗi ngày hoặc để chạy bù gom ngày lỡ. Sao lưu trước khi demo. Hai khung có vé quầy bị đặt về 0 ngoài app (mục 3, P9-3) vẫn lệch 39 vé mỗi khung tới khi khôi phục hay dọn.
- **Tiếp theo:** P9-6 (tổng duyệt, kịch bản demo, tài liệu).

---

## 2. Bảng giai đoạn

Làm theo **bậc**: xong bậc nào dùng được bậc đó; hết thời gian thì dừng ở bậc đang có, không để dở dang. Số ngày là ước lượng.

| GĐ | Ngày dự kiến | Việc | Bậc | Trạng thái |
|---|---|---|---|---|
| P9-0 | 02/12 | Chốt quyết định, sổ quyết định, kế hoạch, roadmap | — | Xong, commit `ce9c530` (tài liệu) |
| P9-1 | 03–04/12 | Bảng đặt vé + BookingService (xếp chuyến, khoá, ghi từ chối) | 1 | Xong 02/12, commit `1f3c09d` |
| P9-2 | 05/12 | Form quầy; chặn huỷ chuyến có vé; khoá form sửa | 1 | Xong 02/12, commit `3af072e` |
| P9-3 | 06–07/12 | Khách ảo: bước đầu tiên của job đêm | 2 | Xong 02/12, commit `9b5cac9` |
| P9-4 | 08/12 | Đóng khung thôi rót vé; D1 trong dự báo | 2 | Xong 02/12, commit `4a066ec` |
| P9-5 | 09/12 | Bảng đo ĐV-5 | 3 | Xong 03/12, chưa commit |
| P9-6 | 10–11/12 | Tổng duyệt trên bản sao, `verify` trên DB thật, kịch bản demo, tài liệu | — | Chưa làm |

**Xong bậc 1** (P9-1 + P9-2): demo được job 10 giây và khoá ghế ngay trên giao diện, không cần SQL. Đáp ứng mục IV.2 đề cương. Lúc này bước đóng khung vẫn rót vé như cũ và không làm mất vé người thật (`max(vé đã có, phần rót)`), nhưng vé thật còn tính lẫn trong D (ĐV-7 chỉ đúng từ bậc 2).

**Xong bậc 2** (P9-3 + P9-4): hệ thống tự chạy mỗi đêm; dự báo biết người bị từ chối. **Từ lúc chủ dự án chạy app với code bậc 2 trên DB thật, cần ít nhất 7 ngày trước buổi demo** (ĐV-15).

**Xong bậc 3** (P9-5): số liệu cho chương đánh giá.

Mỗi giai đoạn: chạy `mvnw test`, kiểm trên app thật theo skill `verify`, để **chưa commit** cho chủ dự án test; commit khi chủ dự án bảo, mỗi giai đoạn tách commit tính năng / tài liệu.

---

## 3. Chi tiết từng giai đoạn

Tên lớp, bảng và đường dẫn dưới đây là **dự kiến**, sẽ chốt lúc làm và ghi lại ở đây.

### P9-1. Bảng đặt vé và BookingService (bậc 1)

- [x] Entity `domain/Booking` (bảng `bookings`) + enum `BookingOutcome` (BOOKED / REFUSED), `BookingSource` (SIMULATED / COUNTER). Cột: `route_id`, `slot_start` (ngày + giờ tròn), `trip_id` (null khi bị từ chối), `quantity`, `outcome`, `source`, `booked_at` (gán tường minh, không `@CreationTimestamp`, vì khách ảo mang giờ chạy của job — ĐV-8), `customer_name` (100), `customer_phone` (20). Chỉ mục `(route_id, slot_start)`. Không thêm collection nào vào `Trip`. `equals/hashCode` theo id; ca mới trong `EntityEqualsHashCodeCycleTest`. *(2026-12-02)*
- [x] `BookingRepository`: chỉ `JpaRepository`. **Đổi so với kế hoạch:** hai câu tổng theo khung dời sang P9-3 (khách ảo đã ghi) và P9-4/P9-5 (số bị từ chối), nơi chúng được dùng — không để code chưa ai gọi.
- [x] `TripRepository`: **không thêm câu nào.** Chuyến của khung lấy bằng `findPlanTrips` (cùng câu bước đóng khung dùng); khoá bằng `EntityManager.refresh(chuyến, PESSIMISTIC_WRITE)` từng chuyến theo id tăng dần — F-2 và F-3 trong một bước (`booking_decisions.md` §4). Câu Hibernate sinh ra, đọc từ `show-sql` của test khoá: `select … from trips t1_0 where t1_0.id=? and (t1_0.is_deleted = false) for update` — khoá theo khoá chính.
- [x] `service/BookingService`:
  - `bookAtCounter(tuyến, khung, n, tên, SĐT, now)` → dòng ĐÃ ĐẶT hay BỊ TỪ CHỐI; ba lỗi không ghi gì: chưa có chuyến đang bán (ĐV-13), mọi chuyến đang bán đã tới giờ (ĐV-10), n lớn hơn số ghế của chuyến lớn nhất (ĐV-14); kèm n < 1, khung không đúng giờ tròn, tên/SĐT dài quá.
  - `bookSimulated(tuyến, khung, k, now)` → `SimulatedOutcome(onSale, booked, refused)`; mỗi khách 1 vé, một dòng; ứng viên là chuyến ACTIVE hay DEPARTED, không xét giờ; khung không có ứng viên → `onSale = false`, không ghi gì (ĐV-13). Một giao dịch, một lần khoá cho cả k khách.
  - Thứ tự xếp `PLACEMENT_ORDER` = chính trước, rồi giờ đi, rồi id — chép đúng thứ tự của `SimulatedOperations.close` (:177-180); chỗ đó hết dùng ở P9-4 khi bước đóng khung thôi rót vé.
  - Sau khi khoá, kiểm lại: chuyến chưa bị xoá mềm, còn đúng tuyến, còn trong khung, còn ở trạng thái ứng viên.
- [x] Test (*2026-12-02*): `BookingServiceTest` 8 ca (thứ tự xếp khi id ngược thứ tự; nhóm không tách và bị từ chối; bỏ chuyến đã tới giờ; năm lỗi không ghi gì; tên/SĐT; khách ảo 1 vé theo thứ tự rồi bị từ chối; chạy bù vào chuyến DEPARTED; khung không có chuyến bán thì chờ). `BookingServiceLockTest` 1 ca: quầy 1 đặt xong nhưng giữ giao dịch mở; quầy 2 phải chờ (sau 1,5 s vẫn chưa xong), rồi thấy 40/40 và bị từ chối; cuối cùng 40 vé, 1 dòng ĐÃ ĐẶT, 1 dòng BỊ TỪ CHỐI. Lớp này không `@Transactional`, tự xoá dữ liệu.
- [x] **Thử làm hỏng 6 chỗ** (mỗi lần một chỗ, khôi phục khớp từng byte), chỗ nào cũng đúng test của luật đó đỏ: S1 `refresh` không khoá → test khoá đỏ ở câu *"quầy thứ hai phải chờ…"*; S2 bỏ sắp thứ tự → ca thứ tự xếp; S3 bỏ lọc chuyến đã tới giờ → hai ca (bỏ chuyến đã tới giờ; năm lỗi); S4 bỏ chặn nhóm quá lớn → ca năm lỗi; S5 khách ảo chỉ ACTIVE → ca chạy bù; S6 cho tách nhóm → ca nhóm không tách.
- [x] `mvnw test` **344/344** (334 + 10).
- [x] Kiểm trên app thật, **bản sao** DB thật (`busmanagement_test`, cổng 8098, job đêm tắt): app khởi động sạch; ddl-auto tạo bảng `bookings` đúng cột, chỉ mục và hai khoá ngoại; pool chỉ nối bản sao; 10 trang chính trả 200; log 0 lỗi. DB thật: CHECKSUM TABLE 11 bảng giống hệt trước và sau, chưa có bảng `bookings`.
- **DB thật (2026-12-02, 16:22):** app được chạy trên DB thật với code P9-1 và job đêm bật — không phải lần chạy của Claude (các lần của Claude đều nối bản sao). ddl-auto tạo bảng `bookings` rỗng lúc 16:22:31; lần chạy bù của job đêm tạo 90 chuyến đang bán + 2 chuyến chờ duyệt (16:22:58–16:23:06) và đóng các chuyến đã chạy. Bảng `bookings` vẫn 0 dòng: bước đóng khung vẫn rót vé như cũ tới P9-4.
- [x] Kiểm lại ngay trước commit (skill `verify`, bản sao mới của DB thật): khởi động sạch, có bảng `bookings`, 8 trang chính 200, log 0 lỗi, DB thật giống hệt mốc 16:2x.
- **Lưu ý:** P9-1 chưa có màn hình, nên chưa bấm thử được trên giao diện; P9-2 (form quầy) là nơi kiểm bằng tay. Lần đầu chủ dự án chạy app với code này trên DB thật, ddl-auto sẽ tạo bảng `bookings` rỗng (chỉ thêm bảng, không đổi bảng cũ).
- **Giới hạn đã biết:** một chuyến vừa bị xoá mềm đúng lúc đang được khoá thì lượt đặt đó báo lỗi (Hibernate không tìm thấy dòng) và không ghi gì; Admin bấm lại là xong. Sau P9-2, chuyến có vé không xoá được nữa (F-4), nên chỉ còn chuyến 0 vé rơi vào trường hợp này.

### P9-2. Form quầy, chặn huỷ, khoá form sửa (bậc 1)

- [x] **Form quầy** `/admin/bookings/counter` (`controller/admin/BookingCounterController`, chỉ gọi service; `templates/admin/counter-sale.html`; ô "Bán Vé Tại Quầy" trên dashboard). Chọn tuyến và ngày (nút ‹ › đổi ngày) → mỗi khung trong ngày một thẻ: các chuyến chưa hủy theo đúng thứ tự máy thử (thứ tự, chuyến, giờ, chính/tăng cường, xe, vé/ghế, còn trống, trạng thái — chuyến chờ duyệt ghi "chưa bán được"), tỉ lệ vé/ghế của các chuyến đang bán (cùng tỉ lệ job 10 giây xét), lý do khi chưa bán được. Form bán: số vé (`max` = ghế chuyến lớn nhất), tên, SĐT không bắt buộc. Kết quả qua flash: success (chuyến đã nhận), warning (bị từ chối, đã ghi), error (ba lỗi không ghi gì). Số liệu do `BookingService.counterSlots` tính sẵn (`dto/CounterSlotDto`); template không tự chép luật. *(2026-12-02)*
- [x] **Chặn huỷ** (ĐV-3): `TripService.cancelRefusalReason(trip)` là chính sách huỷ (đã hủy; FSM không cho; ACTIVE đã có vé), cùng khuôn `deleteRefusalReason`. Lớp mời hỏi nó: danh sách chuyến (`populateTripList`), **bảng điều hành** (`DispatchController.viewBoard` + `dispatch-board.html` — hai nút Hủy), select trạng thái và kiểm trước của form Sửa (chặn trước khi lưu gì). Lớp chặn: `updateTripStatus` với ACTIVE → CANCELLED đếm vé bằng `TripRepository.lockTicketsSold` (`SELECT tickets_sold … FOR UPDATE`).
- [x] **Chặn xoá** (F-4): `deleteTrip` đếm vé dưới khoá; câu từ chối nhánh ACTIVE có vé viết lại (không còn khuyên "Hủy … hoàn vé": chuyến đã có vé phải chạy, hỏng xe thì đổi xe ở form Sửa).
- [x] **Form Sửa** (F-1): `updateManualTrip` lấy số vé dưới khoá trước mọi kiểm tra. **Thêm so với kế hoạch: `@DynamicUpdate` trên `Trip`.** Gốc của F-1 rộng hơn form Sửa: mọi lối nạp chuyến → đổi một trường → lưu đều ghi lại cả dòng, kể cả số vé cũ (ví dụ bấm "Xuất phát" đúng lúc quầy vừa bán). `@DynamicUpdate` làm câu UPDATE chỉ ghi cột thật sự đổi. Test làm hỏng cho thấy nó cũng cần cho chính cổng Sửa: Hibernate flush phiên ngay trước câu khoá SQL thuần, và không có `@DynamicUpdate` thì lần flush đó chép lại số vé cũ rồi câu khoá đọc lại đúng số cũ ấy.
- [x] **Tài liệu hành vi:** `architecture/trip_lifecycle_fsm.md` (dòng ACTIVE → CANCELLED, đoạn chính sách huỷ/xoá), `current_functional_spec.md` (luật huỷ/xoá chuyến có vé, mục "Counter sale"), `testing/test_case.md` (Module 12, `TC_BK_001`…`TC_BK_007`; ma trận xoá), skill `verify` (đường vào màn quầy; `curl` trong Git Bash không gửi tiếng Việt bằng UTF-8).
- [x] **Test** (+7): `BookingServiceTest.counterSlots_…` (thứ tự xếp, lý do chưa bán, số liệu); `TripServicePolicyExposureTest` +2 (chính sách huỷ; tương đương với `updateTripStatus(CANCELLED)` trên mọi trạng thái × có/không vé, cùng câu từ chối); `TripServiceTicketGuardTest` 4 ca, hai giao dịch thật, không `@Transactional`: nạp chuyến → quầy khác bán 1 vé và commit → huỷ bị chặn, xoá bị chặn, hạ ghế xuống dưới số vé mới bị chặn, "Xuất phát" không ghi lại số vé cũ.
- [x] **Thử làm hỏng 6 chỗ**, khôi phục khớp md5: T1 bỏ `@DynamicUpdate` → 2 ca đỏ (Xuất phát; **và** sửa ghế — xem trên); T2 huỷ đếm vé từ bản đã nạp → ca huỷ; T3 xoá đếm từ bản đã nạp → ca xoá; T4 bỏ đọc lại số vé ở form Sửa → ca sửa ghế; T5 bỏ luật vé trong chính sách huỷ → ca chính sách huỷ; T6 bỏ sắp thứ tự ở màn quầy → ca `counterSlots` (đã sửa ca này cho chuyến tăng cường cùng giờ 18:00 và tạo trước chuyến chính, để thứ tự chỉ đúng nhờ phép sắp).
- [x] `mvnw test` **351/351** (344 + 7).
- [x] **Kiểm trên app thật, bản sao DB thật** (`busmanagement_test`, cổng 8098, job đêm tắt, job 10 giây chạy), khung #51673 (tuyến 5, 18:00 06/12, xe 50 chỗ, mở bán ~1 giờ):
  - bán 18 rồi đoàn 30 người ("Đoàn du lịch A", 0901234567) → 48/50 = 96% → **~7 giây sau job 10 giây tạo #51734 lúc 18:30, chờ duyệt**, gốc #51673 (chưa có xe/tài xế đứng đúng bến — hành vi cũ của job);
  - hai POST song song 2 vé vào khung còn 2 chỗ → quầy B "Đã bán 2 vé … 50/50", quầy A "Hết chỗ … đã ghi 2 vé bị từ chối"; DB 50/50, dòng BOOKED + REFUSED;
  - 51 vé → "Nhóm 51 vé lớn hơn số ghế của chuyến lớn nhất trong khung (50 ghế) … Chưa ghi gì.", không thêm dòng;
  - Hủy, Xoá #51673 → câu từ chối mới, chuyến vẫn ACTIVE; danh sách chuyến: #51673 không có nút Hủy/Xoá, chuyến 0 vé vẫn có;
  - form Sửa #51673: select chỉ ACTIVE, DEPARTED (chuyến 0 vé có thêm CANCELLED); POST tay `status=CANCELLED` → từ chối "… Chưa có thay đổi nào được lưu." (giá không đổi); ghế 49 → "Tổng số ghế (49) không được nhỏ hơn số vé đã bán (50)!"; giá 185.000 → lưu, vé vẫn 50;
  - bảng điều hành: bán 1 vé vào #51585 (18:00 hôm nay) → #51585 mất nút Hủy, các chuyến 0 vé vẫn có;
  - 13 trang 200 (gồm trang quầy, form Sửa); log chỉ có 2 dòng ERROR, đúng là hai POST mà `curl` gửi tên tiếng Việt sai bảng mã (400 của Tomcat, không phải lỗi app — đã ghi vào skill `verify`); tên lưu đúng UTF-8 (`HEX` = `C490…`).
  - DB thật: CHECKSUM TABLE 12 bảng giống hệt trước và sau.
- **Bậc 1 xong:** demo được job 10 giây và khoá ghế trên giao diện, không cần SQL.

### P9-3. Khách ảo (bậc 2)

- [x] **`config/SimulatedCustomers`** (cạnh `SimulatedOperations`, cùng gói vì `HistorySimulation` chỉ mở trong gói): mỗi lần chạy, mỗi khung 06/12/18 của tuyến lịch thường lệ có chuyến ACTIVE / DEPARTED / PENDING khởi hành trước hôm nay + 7:
  1. D = `HistorySimulation.demand` — cùng hồ sơ tuyến (`HistoricalDataBackfill.profilesOf`), cùng hạt giống với bước đóng khung;
  2. số tới hạn `dueBy(D, N, hôm nay)` theo `dailyShares` (15/25/60 trên N-6…N-4 / N-3…N-2 / N-1…N; phần nguyên, phần lẻ cho nhóm dư lớn hơn rồi nhóm sớm hơn; trong nhóm chia đều, dư cho ngày sớm hơn — 50 → 3,3,2,6,6,15,15);
  3. trừ số khách ảo đã ghi (`BookingRepository.sumQuantityBySlot`, MỘT câu cho mọi khung, chỉ nguồn SIMULATED — vé quầy cộng thêm, ĐV-7); thiếu thì `BookingService.bookSimulated` (mỗi khung một giao dịch, mỗi khách 1 vé, một dòng).
  - Khung chỉ có chuyến chờ duyệt → không gọi, đếm "khung chờ" (ĐV-13). Chuyến đã khởi hành chưa đóng vẫn nhận khách (ĐV-10). Không `@Transactional`: một khung lỗi không làm mất các khung đã đặt.
- [x] **Job đêm:** bước "Khách ảo đặt vé" đứng ĐẦU, trước "Vận hành mô phỏng", cùng công tắc `simulate-operations` (ĐV-11). `NightlyRunDto` thêm `customersBooked`, `customersRefused`, `customerSlots`, `customerSlotsWaiting`; màn Đề xuất ghi "khách ảo đặt X vé (Y bị từ chối) ở Z khung, W khung chờ chuyến mở bán"; dòng log tổng của job thêm số khách. Javadoc `NightlyDispatchService`, `SimulatedOperations` sửa thứ tự bước.
- [x] **Test** (+10): `SimulatedCustomersShareTest` 3 ca (ví dụ 50 khách và cộng dồn từng ngày; số lẻ — 7 khách → 1,0,0,1,1,2,2, 1 khách → nhóm muộn; với mọi D 0…300: tổng đúng D, không âm, mỗi nhóm lệch tỉ lệ < 1, đủ D ngày N, 0 trước N-6). `SimulatedCustomersTest` 7 ca: đúng số tới hạn + chạy lại không trùng; đêm sau chỉ thêm phần của đêm đó; khung đầy từ chối từng khách; khung chờ duyệt thì chờ rồi đặt đủ khi mở bán; chạy bù vào chuyến đã khởi hành; vé quầy cộng thêm; tuyến khác và giờ ngoài khung không có khách.
- [x] **Thử làm hỏng 5 chỗ** (khôi phục khớp md5): U1 bỏ phần của hôm nay → 2 ca chia khách + ca khung đầy; U2 bỏ phép trừ "đã ghi" → ca chạy lại + ca đêm sau; U3 không nhận chuyến DEPARTED → ca chạy bù; U4 bỏ lọc giờ khung → ca giờ ngoài khung (lỗi); U5 đổi tỉ lệ → 3 ca chia khách. Ca "chạy lại không trùng" không đỏ ở U1 vì test và code cùng dùng `dueBy`; luật đó do ca chia khách và ca khung đầy giữ.
- [x] `mvnw test` **361/361** (351 + 10).
- [x] **Job đêm thật trên bản sao DB thật** (cổng 8098, job BẬT — lần chạy bù khi khởi động chính là lần chuyển giao ĐV-15):
  - thứ tự log: Bắt đầu 18:05:46.7 → **Khách ảo 18:05:56.0: 1.135 khách có chỗ, 18 bị từ chối, 116 khung, 0 khung chờ** (~9,4 giây) → Vận hành mô phỏng (đóng 2 chuyến) → Lịch thường lệ → Vòng dự báo → Xong 26,8 giây, 0 lỗi;
  - theo ngày N (khách / khung): hôm nay 232/8, +1 355/18, +2 234/18, +3 157/18, +4 87/18, +5 59/18, +6 29/18 — đúng dáng 100/70/40/27,5/15/10/5%; 18 từ chối đều ở khung hôm nay (D > ghế);
  - **130/132 khung đang mở: tổng vé các chuyến = tổng vé các dòng BOOKED.** Hai khung lệch (tuyến 12, 06:00 ngày 04/12 và 06/12) lệch đúng 39 vé mỗi khung = số vé quầy của lần test lúc 17:39–17:40 đã bị đặt về 0 ngoài app (xem dưới);
  - bấm "Chạy ngay" lần nữa: "khách ảo đặt 0 vé ở 0 khung", 1.156 dòng giữ nguyên;
  - job 10 giây không tạo chuyến nào: khung còn ≥ 72 giờ đầy tối đa **20%**, khung < 72 giờ tối đa 82,5%, không khung nào > 90% — đúng hệ quả đã ghi ở ĐV-12;
  - 11 trang 200, log 0 lỗi; DB thật: CHECKSUM TABLE 12 bảng giống hệt.
- **DB thật (quan sát 2026-12-02, chỉ đọc):** ba lượt bán quầy lúc 17:39–17:40 (10 + 29 vé vào #51624, 39 vé vào #51664) và chuyến chờ duyệt #51734 (06:30 ngày 06/12, job 10 giây tạo), nhưng #51624 và #51664 hiện 0 vé. Không đoạn code nào đặt số vé của chuyến tương lai về 0 (năm chỗ ghi `tickets_sold` đã rà); lúc đó có hai kết nối của một công cụ quản trị DB đang mở. Bảng `bookings` và số vé đang lệch nhau ở hai khung này: nên khôi phục từ bản sao lưu, hoặc xoá ba dòng quầy và #51734 — việc của chủ dự án.
- **Vòng test lại toàn bộ (2026-12-02, chủ dự án: *"hãy test lại tất cả 1 lần nữa, đảm bảo mọi thứ đều hoàn hảo"*):**
  - **Sửa test chập chờn tiềm ẩn:** D của bộ sinh phụ thuộc id tuyến (đổi theo thứ tự chạy test) và ngày, nên các ca `SimulatedCustomersTest` cố định "khung 18:00 tuyến đi, hôm nay" có thể trượt tiền đề (ví dụ D ≤ 5 thì đêm N-2 không có khách mới) và đỏ dù code đúng. Mỗi ca giờ tự chọn khung thoả tiền đề (`pick`: tuyến đi/về × giờ 06/12/18 × "hôm nay" dời tới 60 ngày — bước khách ảo không đọc đồng hồ thật). Chạy lại 5 lần làm hỏng U1…U5: vẫn đỏ đúng như trước.
  - **Sửa câu báo** của quầy khi khung không có chuyến đang bán: trước nói "chưa mở bán" cả với khung đã chạy (chỉ POST tay mới gặp, màn quầy ẩn form); nay "không có chuyến nào đang bán (chưa mở bán, chuyến còn chờ duyệt, hoặc khung đã chạy)". `TC_BK_003` sửa theo.
  - `mvnw test` **361/361**; `BookingServiceLockTest`, `TripServiceTicketGuardTest`, `SimulatedCustomersTest` chạy lặp 3 lần, xanh cả 3; sau khi sửa câu báo, 4 lớp đặt vé / cổng vé xanh.
  - **Bản sao mới của DB thật** (lúc này DB thật đã có khách ảo, xem dưới): job đêm bật — chạy bù +0 khách; quầy: đoàn 30 + 8 vé → #51673 48/50 → **job 10 giây tạo #51735 sau ~7 giây**; hai quầy cùng bán 2 chỗ cuối → một bán, một từ chối; 51 vé → lỗi nhập; khung đã tới giờ → lỗi; Hủy / Xoá / POST tay CANCELLED → từ chối, không lưu gì; ghế 49 → từ chối; giá → lưu, giữ 50 vé; form Sửa chỉ mời ACTIVE, DEPARTED; bảng điều hành trong 48 giờ: 43 chuyến có vé → 0 nút Hủy, 4 chuyến 0 vé → 4 nút Hủy. Khởi động lại sạch: chạy bù +0, "Chạy ngay" +0, 1.161 dòng giữ nguyên. Cuối cùng: 130/132 khung đang mở khớp vé/dòng (2 khung lệch đúng 39 vé = hai khung bị đặt về 0 ngoài app), 0 chuyến bán quá ghế, 0 dòng BOOKED trỏ vào chuyến chờ duyệt / đã hủy; 19/19 trang 200; log 0 lỗi; DB thật giống hệt.
  - **Ghi chú:** sửa code khi app bản sao đang chạy làm DevTools khởi động lại app hai lần (hai lần chạy bù, đều +0; một "Chạy ngay" rơi đúng lúc bị luật "không chạy chồng" bỏ qua) — đã ghi vào skill `verify`.
- **DB thật lúc 18:33 (chỉ đọc):** app với code P9-3 đã chạy trên DB thật (lần chạy bù) — **1.135 khách có chỗ, 18 bị từ chối, giống từng con số lần chạy trên bản sao lúc 18:05** (tất định). Chưa có chỗ nào đếm trùng: 10 khung 06:00/12:00 hôm nay đã đóng từ 16:22, trước khi có khách ảo (không có dòng đặt vé, đúng cách cũ); 2 khung 12:00 được khách ảo đặt rồi mới đóng, vé khớp; 130/132 khung đang mở khớp. Rủi ro đếm trùng của bước đóng khung (mục 1) vẫn còn tới P9-4.
- **Để cho P9-4:** javadoc của `SimulatedOperations` vẫn nói "App không bán vé" và mô tả phép rót; viết lại cùng lúc bỏ phép rót. Bộ sinh hiện được dựng hai lần mỗi đêm (khách ảo và đóng khung); sau P9-4 bước đóng khung không cần nó nữa. → Cả hai đã làm ở P9-4.

### P9-4. Đóng khung thôi rót vé; D1 (bậc 2)

- [x] `SimulatedOperations.close`: chuyến giữ đúng số vé đã đặt, không lấy D nữa; vẫn đi hết FSM như cũ (2026-12-02). Bỏ luôn việc dựng bộ sinh và phép trừ vé của chuyến COMPLETED cùng khung; thứ tự đóng trong khung theo giờ đi rồi id (thứ tự chỉ còn ảnh hưởng thứ tự gọi FSM). Javadoc viết lại. Không cần khoá: quầy chỉ bán chuyến chưa tới giờ chạy, khách ảo đặt ở bước trước trong cùng lần chạy, job đêm không chạy chồng, và `@DynamicUpdate` (P9-2) giữ cho đổi trạng thái không ghi lại cột vé. Ngày nằm ngoài lịch ngày lễ vẫn bỏ qua như bước khách ảo. `SimulatedOperationsTest` ca đầu viết lại: chính 5/22, tăng cường 2/40, ngày có hơn 5 khách mô phỏng → đóng xong vẫn 5 và 2.
- [x] `HistoricalDataBackfill` **không đổi** (lịch sử không có dòng đặt vé, ĐV-3).
- [x] D1: `BookingRepository.sumQuantityBySlotWithOutcome(REFUSED)` → `ForecastService.aggregateSlots(chuyến, dòng từ chối, hôm nay)`; khung có từ chối → `{vé + từ chối, vé + từ chối}`, bị chặn ở đúng mức đó (có thể dưới số ghế: 74/80 + đoàn 5 → 79); dòng của khung chưa chạy xong bị bỏ. `SlotDemandModel` không đổi code. Nhãn "bán hết" → "bị chặn" ở cả màn Dự báo (cột Lịch sử, ô tổng, phần tự chấm, biểu đồ Tết, dòng mô hình), không chỉ màn tự chấm; javadoc DTO và mô hình ghi nghĩa mới, tên trường giữ.
- [x] Test: `ForecastServiceRulesTest.refusedPeople_censorTheirSlotAtTicketsPlusRefused` (static, không DB: 46/46, 79/79, khung không từ chối giữ `{40, 40}`, dòng không có chuyến bị bỏ); `ForecastServiceTest.refusedBookings_censorTheirSlot_andLiftTheForecast` (qua câu truy vấn thật: 30/40 mỗi ngày + 10 ngày có đoàn 15 bị từ chối → 10 khung bị chặn, dự báo > 31). Ba lời gọi cũ truyền `List.of()`; `ForecastServiceReferenceTest` (đối chiếu bản Python) vẫn xanh.
- [x] **Thêm so với kế hoạch — job đêm không đóng khung khi bước khách ảo lỗi** (hệ quả của ĐV-11, ghi ở `booking_decisions.md`): bỏ phép rót thì đóng một khung chưa đặt xong làm nó thiếu khách mãi mãi. `NightlyDispatchService.step` trả về chạy xong hay lỗi; lỗi thì ghi dòng "Vận hành mô phỏng: bỏ qua — bước khách ảo lỗi…", lịch thường lệ và vòng dự báo vẫn chạy. `NightlyRunDto.simulatedTickets` → `closedTickets`, màn Đề xuất ghi "đóng N chuyến (X vé)" (bỏ chữ "mô phỏng"); cờ `simulated` bật ngay đầu hai bước mô phỏng. Test `NightlyDispatchServiceTest` (JUnit thuần, lớp con viết tay, không DB): bước khách ảo lỗi → không đóng khung, hai bước sau vẫn chạy; không lỗi → đóng ngay sau.
- [x] Kiểm (2026-12-02): `mvnw test` **365/365** (+4). Thử làm hỏng 5 chỗ, mỗi chỗ đúng test của nó đỏ, test khác xanh: (1) đóng khung thêm vé → `SimulatedOperationsTest` (5 thành 11); (2) bỏ vòng D1 → hai test D1; (3) không đặt mức chặn → test quy tắc (`{46, 40}`); (4) bỏ điều kiện "khách ảo không lỗi" → `NightlyDispatchServiceTest`; (5) `build()` không đọc dòng từ chối → `ForecastServiceTest`.
- [x] **Kiểm trên bản sao DB thật, code trước và sau P9-4 trên cùng dữ liệu** (worktree ở `HEAD` cổng 8097, code mới cổng 8098, job đêm tắt, `CHECKSUM TABLE` của `trips`, `bookings` không đổi giữa hai lần): DB thật lúc đó có đúng một khung bị từ chối — tuyến 2, 12:00 ngày 02/12, #51579 22/22, 18 khách ảo. **Bỏ 18 dòng đó** (giữ bản lưu, trả lại sau) → Dự báo, Đề xuất, What-if, Kế hoạch cặp tuyến **giống hệt từng số** (chỉ khác chữ trên màn Dự báo và thời gian tính). **Giữ** → chỉ chuỗi tuyến 2 — 12:00 tăng (có ngày 92% xe chuẩn, "cần 2 chuyến"), màn Đề xuất thêm thẻ của khung đó, ô "cần tăng cường" 24 → 25; WAPE của SN4 ở phần tự chấm 17,5% → 17,6% (ngày 02/12 nay chấm theo 40); các số lãi của khung khác xê dịch vài đồng vì độ phân tán nhị thức âm dùng chung.
- [x] **Job đêm thật bằng code mới trên bản sao** (job bật): chạy bù +0 khách, đóng 4 chuyến 18:00 (99 vé) — cả 4 giữ đúng số vé = tổng dòng BOOKED (37, 9, 11, 42); 0 chuyến bán quá ghế; mọi khung đóng từ P9-3 có vé = dòng BOOKED; màn Đề xuất "đóng 4 chuyến (99 vé)". "Chạy ngay" lần nữa: +0, đóng 0, `CHECKSUM TABLE` không đổi. 10 trang 200, log 0 lỗi. DB thật giống hệt.
- [x] Tài liệu: `booking_decisions.md` (cách cài ĐV-4, ĐV-7, hệ quả ĐV-11), `current_functional_spec.md` (đóng khung, dự báo "bị chặn", bảng `bookings` trong danh sách bảng), `database_schema.md` (**thêm bảng `bookings` và hai enum — tài liệu thiếu từ P9-1**), `test_case.md` (`TC_BK_010`, `TC_BK_011`; TC_TRIP_051, TC_FC_001 ghi luật mới), skill `verify` (cách so code trước/sau trên cùng bản sao), roadmap §7/§8.

### P9-5. Bảng đo ĐV-5 (bậc 3)

- [x] Một trang nhỏ trong phần phân tích (2026-12-03): **"Khung đã chạy"**, `/admin/analytics/slot-outcomes?days=7|30` (số khác quy về 7), ô trên Bảng điều khiển và nút trên màn Dự báo. `SlotOutcomeController` → `SlotOutcomeService` → `SlotOutcomeViewDto` (dòng + tổng), `admin/slot-outcomes.html`. Mỗi khung đã chạy xong trong cửa sổ (tính cả hôm nay) — ngày, giờ, tuyến, số chuyến, ghế, **ghế xe chuẩn**, vé, bị từ chối, ghế trống; khung mới nhất trước. Dòng tổng và bốn ô: khung / chuyến; vé / ghế, lấp đầy, ghế trống; **phục vụ được** = vé ÷ (vé + bị từ chối); **chạy dưới một xe chuẩn** (mục 4A) kèm số người bị từ chối ở đó.
  - Khung = các chuyến COMPLETED cùng tuyến, ngày, giờ — đúng cách dự báo gom (chuyến 18:30 trong khung 18:00). Truy vấn chọn cột: `TripRepository.findDemandHistoryByStatusBetween` (mới, cùng khuôn `findDemandHistoryByStatus` kèm khoảng ngày); dòng đặt vé dùng lại `BookingRepository.sumQuantityBySlotWithOutcome` (REFUSED, BOOKED) của P9-4; tuyến nạp bằng `findAllWithStations` (đã kèm loại xe). Không nạp entity chuyến.
  - **Quyết định khi cài — "—" thay vì 0:** khung không có dòng đặt vé nào (lịch sử mô phỏng, khung chạy trước 02/12, tuyến ngoài lịch thường lệ) thì không biết có ai bị từ chối; cột hiện "—" và khung không vào tỉ lệ "phục vụ được". Tính chúng là 0 sẽ thổi phồng tỉ lệ (lịch sử rót `min(khách, ghế)`, người dư không được ghi). Khung chạy từ Phase 9 mà không có khách nào đặt cũng hiện "—" (hiếm; không có gì để phục vụ).
  - Mục 4A (phiên `fc174776`): "khung đông" đo theo ghế xe chuẩn của tuyến, không theo xe thật. Khung có tổng ghế < một xe chuẩn được gắn nhãn "dưới xe chuẩn". Tuyến chưa có loại xe phù hợp: cột xe chuẩn "—", không so.
- [x] Test số liệu khung dựng sẵn: `SlotOutcomeServiceRulesTest` (3, JUnit thuần, đúng hai ví dụ của ĐV-5 — dự báo trượt 1 xe 40/40/10/0, dự báo trúng 2 xe 80/50/0/30 — cộng một khung xe 22 chỗ trên tuyến xe chuẩn 40 có 8 người bị từ chối, một khung lịch sử không có dòng đặt vé; dòng tổng: phục vụ 112 ÷ 130, khung lịch sử không vào) và `SlotOutcomeServiceTest` (1, qua DB test: cửa sổ 7 ngày tính cả hôm nay và ngày thứ 7 về trước, 30 ngày, chuyến đang bán / đã hủy / xoá mềm không vào, dòng từ chối của khung chưa chạy xong bị bỏ, số ngày 5 quy về 7).
- [x] Kiểm (2026-12-03): `mvnw test` **369/369** (+4). Thử làm hỏng 6 chỗ, lần nào cũng có test đỏ: (1) khung không có dòng đặt vé tính là 0 bị từ chối; (2) không gộp chuyến tăng cường vào khung; (3) cửa sổ lệch một ngày; (4) bỏ hôm nay; (5) "dưới xe chuẩn" tính cả khung đúng một xe chuẩn; (6) tỉ lệ phục vụ tính cả vé của khung lịch sử.
- [x] **Bản sao DB thật** (lúc 00:0x 03/12, job đêm tắt): 7 ngày (27/11–03/12) — 106 khung, 108 chuyến, 2.892 vé / 3.798 ghế (lấp đầy 76,1%), 906 ghế trống; 6 khung có dữ liệu đặt vé, 18 người bị từ chối ở 1 khung → **phục vụ được 89,1%** (147 ÷ 165); **9 khung chạy dưới một xe chuẩn, cả 18 người bị từ chối nằm ở đó** — tuyến 2, 12:00 ngày 02/12, xe 22 chỗ trên tuyến xe chuẩn 40 chỗ: đúng mục 4A trên dữ liệu thật. 30 ngày — 433 khung, 451 chuyến, 12.280 / 16.678 (73,6%). **Cả 106 và 433 dòng khớp từng ô** với một câu SQL gom độc lập. Trang ~0,27 giây; `?days=5` → 7 ngày, `?days=abc` → 400 (như các trang có tham số kiểu số khác). Bảng điều khiển và màn Dự báo có lối vào; 13 trang 200; log 0 lỗi; `CHECKSUM TABLE` của bản sao và DB thật không đổi (trang chỉ đọc).
- [x] **Cách làm vì app của chủ dự án đang chạy:** lúc bắt đầu P9-5, app chủ dự án (VS Code, `target/classes` của thư mục chính, DB thật, job đêm bật) đang chạy; build trong thư mục chính sẽ làm DevTools khởi động lại nó → một lần chạy bù trên DB thật. Nên P9-5 được viết, test và chạy trên bản sao trong một worktree ở thư mục tạm, rồi chép vào thư mục chính một lần (lúc đó app đã tắt); chạy lại test trong thư mục chính, xanh. Ghi vào skill `verify`.
- [x] Tài liệu: `booking_decisions.md` (cách cài ĐV-5; giới hạn 10 = mục 4A), `current_functional_spec.md`, `test_case.md` (`TC_BK_012`), skill `verify` (lối vào mới; build trong worktree khi app chủ dự án đang chạy), roadmap §7/§8.
- [x] **Vòng kiểm lại toàn bộ Phase 9** (2026-12-03, chủ dự án: *"kiểm tra lại toàn bộ 1 lần nữa"*; không app nào chạy, nên build trong thư mục chính):
  - `mvnw test` **369/369**; `BookingServiceLockTest`, `TripServiceTicketGuardTest`, `SimulatedCustomersTest`, `NightlyDispatchServiceTest` lặp 2 lần, xanh cả 2. Rà chéo code: không còn tên trường cũ (`simulatedTickets`) hay ghi chú "rót vé" lỗi thời.
  - **Bản sao mới của DB thật, job đêm bật — chính là "đêm thứ hai" thật** (DB thật chưa chạy lần 01:00 ngày 03/12): khách ảo +521, 17 bị từ chối, 115 khung; đóng 6 chuyến (hai khung 18:00 tuyến dài ngày 02/12, bốn khung 06:00 ngày 03/12), mỗi chuyến giữ đúng số vé = dòng BOOKED (36, 31, 40, 13, 16, 33); lịch +18 chuyến cho 10/12; 0 lỗi. "Chạy ngay" lần nữa: +0, `CHECKSUM TABLE` không đổi. Mọi khung có người bị từ chối đều đầy thật; hai trong số đó là xe 22 chỗ trên tuyến 2 (xe chuẩn 40) — mục 4A lặp lại ngày 04/12.
  - Quầy (#51703, tuyến 5, 12:00 08/12, 3/50): đoàn 30 + 15 → 48/50 → **job 10 giây tạo #51753 lúc 12:30 sau ~10 giây**; hai quầy cùng mua 2 chỗ cuối → một bán (50/50), một bị từ chối và được ghi; 7 kiểu nhập sai (51 vé, 0 vé, giờ lẻ, khung đã chạy, khung đã tới giờ, khung chưa có chuyến, tên > 100 ký tự) → đúng câu báo, 0 dòng ghi thêm; tên tiếng Việt lưu đúng UTF-8.
  - Cổng chặn trên #51703 (50 vé): Hủy, Xoá, POST tay `CANCELLED`, đổi trạng thái trên bảng điều hành, ghế 49 → bị chặn, không lưu gì; giá 185.000 → lưu, vé giữ 50; form Sửa chỉ mời ACTIVE, DEPARTED. Bảng điều hành: 36 chuyến đang bán có vé trong 48 giờ tới → 0 nút Hủy; 4 nút Hủy còn lại thuộc 4 chuyến cũ (tháng 7–9) đang bán 0 vé — đúng luật.
  - Màn "Khung đã chạy": 112 dòng (7 ngày) và 439 dòng (30 ngày) khớp từng ô với SQL độc lập; phục vụ được 94,6% trên 12 khung có dữ liệu đặt vé. 23 trang 200; log 0 lỗi.
  - Cuối vòng trên bản sao: 134 khung có dòng đặt vé, 132 khớp vé = dòng BOOKED (2 khung lệch đúng 39 vé = hai khung bị đặt về 0 ngoài app), 0 chuyến quá ghế, 0 dòng BOOKED trỏ vào chuyến chờ duyệt / đã hủy / đã xoá. **DB thật (chỉ đọc):** cùng các bất biến — 116 khung, 114 khớp, 2 khung lệch đã biết, 0 quá ghế, không khung nào đã qua mà chưa đóng; `CHECKSUM TABLE` giống hệt trước và sau vòng kiểm.
  - Tài liệu: liên kết trong các file đặt vé đều trỏ đúng; sửa dòng P9-0 (đã commit ở `ce9c530`, không còn "chưa commit") và "F-1…F-3" → "F-1…F-4" ở đầu file này và roadmap §7.

### P9-6. Tổng duyệt, demo, tài liệu

- [ ] Tổng duyệt trên bản sao DB: chuyển giao (lần chạy đầu), vài đêm liên tiếp, chạy bù, quầy, hai tab.
- [ ] `verify` trên DB thật, chỉ đọc (job đêm tắt), DB giống hệt trước và sau.
- [ ] Kịch bản demo: sao lưu → bán đoàn 30 người → job 10 giây → duyệt → hai tab → khôi phục.
- [ ] Tài liệu: `THESIS_ROADMAP.md` §5 (Phase 9), §7, §8; `current_functional_spec.md`; `test_case.md`; hướng dẫn `verify` nếu cần.

---

## 4. Rủi ro đã biết

| Rủi ro | Cách xử lý |
|---|---|
| Khoá theo điều kiện làm InnoDB khoá cả nghìn chuyến của tuyến | Khoá theo id (F-2) |
| Đối tượng cũ trong phiên open-in-view | Đọc lại dưới khoá (F-3) |
| Form sửa ghi đè số vé | Khoá + đọc lại trong `updateManualTrip` (F-1) |
| Chèn chuyến thêm của job 10 giây phải chờ khoá của một lượt đặt (khoá ngoại tới chuyến chính) | Chỉ chờ vài mili giây; không có vòng chờ vì lượt đặt không cần khoá nào job đang giữ |
| Lần chạy đầu đặt rất nhiều khách một lúc | Đo trên bản sao ở P9-3; mỗi khung một giao dịch |
| Test tranh chấp cần giao dịch thật | Test riêng, không `@Transactional`, tự dọn |
| Hết 10 ngày giữa chừng | Dừng ở bậc đã xong; bậc nào cũng dùng được độc lập |

---

## 5. Nhật ký

| Ngày | Phiên | Chủ dự án nói | Đã làm |
|---|---|---|---|
| 2026-11-30 | `fc174776` | Đánh giá đồ án, hướng Phase 9 | Đưa ra gói ĐV-1…ĐV-6. Không sửa code |
| 2026-12-01 | `0fcf9de9`, `0221c2af` | Mốc 31/12 và 11/12; *"bạn hãy bàn lại các mục DV1-6 và 5 điểm … kèm ví dụ"* | Luồng chạy theo ngày, 5 điểm cần chốt, câu hỏi chọn chuyến cho người thật. Không sửa code |
| 2026-12-02 | `bd1a1200` | *"tôi chốt A2, B3, D1, F2"* + 5 điểm; *"hãy nhớ những cái này là chốt thôi, chưa code"*; rồi chốt T1–T5, T7–T10 | Nêu 10 mục còn thiếu (T1–T10) kèm đề xuất. Đọc code: thứ tự job đêm, luật huỷ/xoá, chuyến chờ duyệt của lịch, D ổn định theo ngày dựng bộ sinh. Phát hiện F-1…F-3. Viết `booking_decisions.md`, file này, cập nhật roadmap §5/§7/§8. Chưa commit |
| 2026-12-02 (P9-1) | `bd1a1200` | *"duyệt kế hoạch, bắt đầu P9-1 đi. trước khi làm, hãy đảm bảo nó logic, nhất quán và tối ưu với project"* | Đọc lại quy ước entity, `findPlanTrips`, job 10 giây, cấu hình test. P9-1: `Booking` + 2 enum, `BookingRepository`, `BookingService`; 10 test mới; thử làm hỏng 6 chỗ; 344/344; bản sao DB: bảng `bookings` đúng, 10 trang 200, log sạch; DB thật giống hệt. Ghi F-4 (luật chặn xoá không khoá; câu từ chối khuyên "Hủy … hoàn vé" sẽ sai), đưa vào P9-2. Chưa commit |
| 2026-12-02 (commit P9-1) | `bd1a1200` | *"commit đi. tiếp theo làm P9-2 luôn …"* | `verify` trên bản sao mới ngay trước commit; thấy DB thật đã có bảng `bookings` và một lần chạy job lúc 16:22 (app chạy ngoài phiên này). Commit `1f3c09d` (code + test) và commit `docs:` ngay sau đó; chưa push |
| 2026-12-02 (P9-2) | `bd1a1200` | *"tiếp theo làm P9-2 luôn. hãy đảm bảo mọi thứ đều logic, nhất quán và phú hợp với project. đồng thời cũng test sau khi làm xong"* | Đọc luồng huỷ/xoá/sửa, FSM, bảng điều hành, test chính sách. P9-2: form quầy, `cancelRefusalReason`, khoá ở ba cổng, `@DynamicUpdate` trên `Trip` (gốc của F-1), câu từ chối xoá viết lại; 7 test mới; thử làm hỏng 6 chỗ; 351/351; bản sao DB: đoàn 30 người → chuyến tăng cường sau ~7 giây, hai quầy cùng bán, Hủy/Xoá/Sửa, bảng điều hành; DB thật giống hệt. Tài liệu hành vi: FSM, đặc tả, test case, skill `verify`. Chưa commit |
| 2026-12-02 (commit P9-2) | `bd1a1200` | *"commit đi, sau đó tiếp tục thực hiện P9-3 …"* | `verify` trên bản sao mới ngay trước commit; thấy DB thật có ba lượt bán quầy 17:39–17:40 và hai chuyến của chúng đã về 0 vé (ngoài app). Commit `3af072e` (code + test), `26181e1` (tài liệu); chưa push |
| 2026-12-02 (P9-3) | `bd1a1200` | (cùng lời trên) *"hãy đảm bảo mọi thứ đều logic, nhất quán và phù hợp với project. đồng thời cũng test lại sau khi làm xong"* | Đọc job đêm, bước đóng khung, bộ sinh, test của bước đóng khung. P9-3: `SimulatedCustomers`, câu tổng theo khung, bước đầu tiên của job đêm, kết quả trên màn Đề xuất; 10 test mới; thử làm hỏng 5 chỗ; 361/361; job đêm thật trên bản sao: 1.135 + 18 khách / 116 khung / ~9 giây, chạy lại +0, 130/132 khung khớp; DB thật giống hệt. Ghi: bật P9-3 cùng P9-4. Chưa commit |
| 2026-12-02 (test lại) | `bd1a1200` | *"hãy test lại tất cả 1 lần nữa, đảm bảo mọi thứ đều hoàn hảo"* | Sửa test chập chờn tiềm ẩn của `SimulatedCustomersTest` (tự chọn khung thoả tiền đề), sửa câu báo "không có chuyến đang bán"; 361/361; test tranh chấp lặp 3 lần; bản sao mới: toàn bộ luồng quầy / job 10 giây / khoá / Hủy-Xoá-Sửa / bảng điều hành / job đêm, 130/132 khớp, 0 quá ghế; DB thật giống hệt. Thấy DB thật đã chạy P9-3 lúc 18:33 (cùng số với bản sao). Chưa commit |
| 2026-12-02 (commit P9-3) | `bd1a1200` | *"commit đi, sau đó tiếp tục thực hiện P9-4 …"* | `verify` trên bản sao mới ngay trước commit (chạy bù +0 khách, 4 chuyến đóng có vé = dòng BOOKED, 12 trang 200, DB thật giống hệt). Commit `3128f52` (sửa câu báo), `9b5cac9` (code + test), `786e970` (tài liệu); chưa push |
| 2026-12-02 (P9-4) | `bd1a1200` | (cùng lời trên) *"hãy đảm bảo mọi thứ đều logic, nhất quán và phù hợp với project. đồng thời cũng test lại sau khi làm xong"* | Đọc bước đóng khung, job đêm, phần gom và chấm điểm của dự báo, cách mô hình coi khung bị chặn. P9-4: đóng khung thôi rót vé, D1, job đêm không đóng khung khi bước khách ảo lỗi (thêm so với kế hoạch), nhãn "bị chặn"; 4 test mới; thử làm hỏng 5 chỗ; 365/365; bản sao: so code trước/sau trên cùng dữ liệu (không có từ chối → giống hệt; có → chỉ chuỗi tuyến 2 — 12:00 đổi), job đêm thật đóng 4 chuyến giữ đúng vé; DB thật giống hệt. Bổ sung bảng `bookings` vào `database_schema.md`. Chưa commit |
| 2026-12-02 (commit P9-4) | `bd1a1200` | *"commit đi, sau đó tiếp tục thực hiện P9-5 …"* | Thấy app chủ dự án đang chạy trên DB thật (VS Code, cổng 8080, code P9-4, chạy bù lúc 23:44 đã đóng 4 chuyến 18:00). `verify` chỉ đọc trên chính app đó (GET 7 trang, SELECT): 4 chuyến giữ đúng vé đã đặt, "đóng 4 chuyến (99 vé)", "bị chặn", 0 quá ghế. Commit `4a066ec` (code + test), `ca53f09` (tài liệu); chưa push |
| 2026-12-03 (P9-5) | `bd1a1200` | (cùng lời trên) *"hãy đảm bảo mọi thứ đều logic, nhất quán và phù hợp với project. đồng thời cũng test lại sau khi làm xong"* | Đọc ĐV-5, mục 4A trong phiên `fc174776`, các màn phân tích, câu lịch sử của dự báo. P9-5 trong worktree (tránh khởi động lại app chủ dự án): màn "Khung đã chạy", "—" cho khung không có dữ liệu đặt vé, nhãn "dưới xe chuẩn"; 4 test mới; thử làm hỏng 6 chỗ; 369/369; bản sao: 106 / 433 dòng khớp SQL độc lập, phục vụ 89,1%, 18 người bị từ chối đều ở khung chạy xe 22 chỗ trên tuyến xe chuẩn 40. Chép vào thư mục chính, test lại xanh. Chưa commit |
| 2026-12-03 (kiểm lại) | `bd1a1200` | *"kiểm tra lại toàn bộ 1 lần nữa"* | 369/369; test hai giao dịch lặp 2 lần; bản sao mới, job đêm bật = đêm thứ hai thật (+521 khách, 17 bị từ chối, đóng 6 chuyến giữ đúng vé, +18 chuyến 10/12), "Chạy ngay" +0; quầy / job 10 giây (~10 giây) / hai quầy / 7 lỗi nhập; Hủy-Xoá-Sửa-bảng điều hành; "Khung đã chạy" 112 / 439 dòng khớp SQL; 23 trang 200; DB thật (chỉ đọc) giữ mọi bất biến, giống hệt. Sửa hai chỗ trạng thái lỗi thời trong tài liệu. Chưa commit |
