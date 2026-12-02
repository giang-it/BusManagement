# Kế hoạch và tiến độ Phase 9: đặt vé làm đầu vào cho dự báo và điều chuyến

> **File theo dõi qua nhiều phiên.** Cuối mỗi phiên làm việc phải cập nhật:
> - mục 1 (trạng thái);
> - mục 2 (bảng giai đoạn);
> - mục 3 (đánh `[x]`, kèm ngày và chỗ kiểm chứng);
> - thêm một dòng vào mục 5 (nhật ký).
>
> Tài liệu liên quan:
> - Quyết định: [`booking_decisions.md`](booking_decisions.md) (ĐV-1…ĐV-15, phát hiện F-1…F-3).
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
- **Tiếp theo:** P9-2.

---

## 2. Bảng giai đoạn

Làm theo **bậc**: xong bậc nào dùng được bậc đó; hết thời gian thì dừng ở bậc đang có, không để dở dang. Số ngày là ước lượng.

| GĐ | Ngày dự kiến | Việc | Bậc | Trạng thái |
|---|---|---|---|---|
| P9-0 | 02/12 | Chốt quyết định, sổ quyết định, kế hoạch, roadmap | — | Xong (tài liệu, chưa commit) |
| P9-1 | 03–04/12 | Bảng đặt vé + BookingService (xếp chuyến, khoá, ghi từ chối) | 1 | Xong 02/12, commit `1f3c09d` |
| P9-2 | 05/12 | Form quầy; chặn huỷ chuyến có vé; khoá form sửa | 1 | Chưa làm |
| P9-3 | 06–07/12 | Khách ảo: bước đầu tiên của job đêm | 2 | Chưa làm |
| P9-4 | 08/12 | Đóng khung thôi rót vé; D1 trong dự báo | 2 | Chưa làm |
| P9-5 | 09/12 | Bảng đo ĐV-5 | 3 | Chưa làm |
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

- [ ] Controller và template "Bán vé tại quầy" trong trang quản trị: chọn tuyến, ngày, giờ khung → bảng các chuyến của khung (giờ, xe, vé/ghế, trạng thái; chuyến chờ duyệt ghi "chưa bán được") → số vé, tên, SĐT → kết quả "Đã xếp n vé vào chuyến …" hoặc "Hết chỗ, đã ghi từ chối". Có link từ dashboard Admin.
- [ ] Chặn huỷ (ĐV-3): huỷ một chuyến đang bán có vé > 0 bị từ chối. Khoá dòng chuyến rồi mới kiểm số vé. Ẩn nút Hủy ở danh sách chuyến theo cùng một hàm lý do, giống `deleteRefusalReason` (`TripService.java:1894`) đang làm với nút Xoá (`AdminTripManagementController.java:104-110`).
- [ ] Chặn xoá cũng khoá dòng chuyến rồi mới kiểm (F-4), và viết lại câu từ chối nhánh ACTIVE có vé (đang khuyên "Hủy chuyến … hoàn vé", sẽ sai).
- [ ] Khoá form sửa (F-1): `updateManualTrip` khoá dòng chuyến, đọc lại số vé dưới khoá, kiểm "ghế ≥ vé" với số mới, rồi mới lưu.
- [ ] Test: huỷ bị chặn / vẫn huỷ được khi 0 vé; sửa chuyến không làm mất vé vừa bán.
- [ ] Kiểm trên app thật (bản sao DB): kịch bản đoàn 30 người → job 10 giây tạo chuyến thêm trong 10 giây; hai tab cùng bán vào khung còn 2 chỗ.

### P9-3. Khách ảo (bậc 2)

- [ ] Lớp mới cạnh `SimulatedOperations` (gói `config`): với mỗi tuyến của lịch thường lệ và mỗi khung 6/12/18 giờ từ các khung chưa đóng tới N = hôm nay + 7:
  1. D = `HistorySimulation.demand` (cùng seed với bước đóng khung);
  2. số lẽ ra đã đặt tới hôm nay theo ĐV-12; trừ số khách ảo đã ghi; thiếu thì đặt nốt, mỗi khách 1 vé qua BookingService;
  3. khung chưa có chuyến đang bán hay đã khởi hành → bỏ qua đêm nay (ĐV-13).
- [ ] `NightlyDispatchService.run`: thêm bước "Khách ảo đặt vé" **đầu tiên**, cùng điều kiện `simulate-operations` với bước đóng khung (ĐV-11). `NightlyRunDto` thêm số khách đã đặt / bị từ chối; màn hiện kết quả job đêm hiện hai số đó.
- [ ] Test: phép chia 15/25/60 (50 → 3,3,2,6,6,15,15; các D nhỏ giữ tổng); chạy lại cùng đêm không đặt trùng; chạy bù nhiều ngày; khung chờ duyệt thì chờ; thứ tự bước trong job đêm.
- [ ] Đo thời gian lần chạy đầu trên bản sao DB (lần chuyển giao, ĐV-15).

### P9-4. Đóng khung thôi rót vé; D1 (bậc 2)

- [ ] `SimulatedOperations.close`: chuyến giữ đúng số vé đã đặt, không lấy D nữa; vẫn đi hết FSM như cũ. Sửa `SimulatedOperationsTest` theo luật mới.
- [ ] `HistoricalDataBackfill` **không đổi** (lịch sử không có dòng đặt vé, ĐV-3).
- [ ] D1: `ForecastService.aggregateSlots` nhận thêm số bị từ chối theo khung; khung có từ chối → vé = vé + từ chối và khung bị chặn ở đúng mức đó. Nhãn "bán hết" → "bị chặn" trên màn tự chấm.
- [ ] Test (hàm gom là static, test không cần DB): khung không có từ chối giữ nguyên; khung có từ chối bị chặn ở vé + từ chối.
- [ ] Kiểm: trên DB chưa có dòng đặt vé, màn Dự báo, Đề xuất, What-if **giống hệt** trước khi sửa.

### P9-5. Bảng đo ĐV-5 (bậc 3)

- [ ] Một trang nhỏ trong phần phân tích: mỗi khung đã chạy xong trong 7/30 ngày gần nhất — tuyến, ngày, giờ, ghế, vé, bị từ chối, ghế trống; dòng tổng. Dùng câu truy vấn chọn cột (bài học Hidden Cost #4), không nạp entity.
- [ ] Test số liệu một khung dựng sẵn.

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
