# Quyết định Phase 9: đặt vé làm đầu vào cho dự báo và điều chuyến

> **Sổ quyết định của Phase 9.**
> - Kế hoạch, tiến độ và nhật ký: [`booking_progress.md`](booking_progress.md).
> - Mã **ĐV-** (đặt vé) là duy nhất trong cả project; không trùng QĐ-/CM- của hai đợt trước.
> - Quyết định mới hay thay đổi quyết định: ghi vào mục 6 (lịch sử). Không đổi im lặng trong code.
> - Nguồn: các phiên 2026-11-30 (`fc174776…`), 2026-12-01 (`0fcf9de9…`, `0221c2af…`) và 2026-12-02 (`bd1a1200…`). Các phiên đó chỉ thảo luận, không sửa code.
> - Ký hiệu: **[CODE]** = đã kiểm trong code; **[GIẢ ĐỊNH]** = số tự đặt ra, phải nói rõ khi bảo vệ.

---

## 1. Vì sao có đợt này

[CODE] Hiện nay số vé chỉ được ghi ở ba chỗ: dữ liệu demo (`DataInitializer`), bộ sinh lịch sử (`HistoricalDataBackfill`) và bước đóng khung của job đêm (`SimulatedOperations.close`, rót vé **sau khi xe đã chạy**). Form sửa chuyến chỉ hiển thị số vé. Hệ quả:

1. Suốt 7 ngày mở bán, chuyến luôn 0 vé, nên job 10 giây không bao giờ có tín hiệu.
2. Dự báo chỉ thấy "bán hết", không biết bao nhiêu người không có chỗ.
3. Không ai biết vé được đặt lúc nào (mục M-11 của đợt dự báo).

Phase 9 cũ trong roadmap là "Customer Portal" (tìm chuyến, xem chỗ, đặt vé, tra lịch sử). **Chủ dự án bỏ hướng đó** (ĐV-6): nó lệch với trọng tâm điều độ và lập lịch của đồ án. Phần đặt vé ở đây **không phải cửa hàng**: không thanh toán, không chọn số ghế, không huỷ vé. Nó chỉ ghi lại **ai muốn đi khung nào, lúc nào, và có chỗ hay không**.

**Từ ngữ:**
- **Khung** = tuyến + ngày + giờ tròn. Khung "Đà Lạt, 10/12, 18 giờ" gồm cả chuyến 18:00 lẫn chuyến 18:30.
- **Chuyến chính** = chuyến của lịch thường lệ. **Chuyến thêm** = chuyến tăng cường (vòng dự báo: chạy đúng giờ khung; job 10 giây: chạy sau 30 phút).
- **Khách ảo** = khách do máy mô phỏng. **Người thật** = lượt bán ở quầy.
- **Bị từ chối** = muốn đặt mà cả khung không còn chuyến nào đủ chỗ cho cả nhóm.
- **N** = ngày xe chạy của khung.

---

## 2. Bảng quyết định

| ĐV | Nội dung ngắn | Tên lúc bàn | Chốt |
|---|---|---|---|
| ĐV-1 | Khách chọn khung, máy xếp chuyến (A2) — cho cả khách ảo **và** người thật | A2, T1 | 2026-12-02 |
| ĐV-2 | Khách ảo đặt dần + cửa cho người thật, chung một BookingService (B3) | B3 | 2026-12-02 |
| ĐV-3 | `tickets_sold` là bộ đếm; khoá cả khung; chặn huỷ chuyến đang bán đã có vé (C1) | C1, T2 | 2026-12-02 |
| ĐV-4 | Khung có người bị từ chối: nhu cầu "ít nhất = vé + số bị từ chối" (D1) | D1 | 2026-12-02 |
| ĐV-5 | Bảng đo sau khi khung chạy xong: ghế, vé, bị từ chối, ghế trống — **có làm** | ĐV-5, T3 | 2026-12-02 |
| ĐV-6 | Form "Bán vé tại quầy" (F2). **Không** làm trang khách (F3) | F2, T4 | 2026-12-02 |
| ĐV-7 | Vé người thật **cộng thêm** vào số khách ảo, không thế chỗ | Điểm 1 | 2026-12-02 |
| ĐV-8 | Khách ảo của cả ngày đặt dồn vào lần chạy 01:00 | Điểm 2 | 2026-12-02 |
| ĐV-9 | Mỗi khách ảo đúng 1 vé | Điểm 3 | 2026-12-02 |
| ĐV-10 | Chạy bù đặt dồn mọi ngày bị lỡ; khách ảo được đặt bù cả sau giờ xe chạy | Điểm 4, T8 | 2026-12-02 |
| ĐV-11 | Bước đặt vé đứng **đầu** job đêm; ba bước cũ giữ thứ tự | Điểm 5 | 2026-12-02 |
| ĐV-12 | Đường đặt vé 15/25/60 [GIẢ ĐỊNH], chia bằng phép tính, ngày lễ dùng chung | T5 | 2026-12-02 |
| ĐV-13 | Khung chưa có chuyến đang bán: khách ảo chờ; không bao giờ mở bán thì bỏ | T7 | 2026-12-02 |
| ĐV-14 | Quầy: không huỷ vé; nhóm lớn hơn chuyến lớn nhất là lỗi nhập; tên/SĐT không bắt buộc | T9 | 2026-12-02 |
| ĐV-15 | Không viết code riêng cho ngày chuyển giao; bật ít nhất 7 ngày trước demo | T10 | 2026-12-02 |

Thứ tự làm (T6) chưa được trả lời riêng: nằm trong kế hoạch ở `booking_progress.md`, chờ duyệt cùng kế hoạch.

---

## 3. Chi tiết từng quyết định

Ví dụ chung [minh hoạ]: **Miền Đông → Đà Lạt, 18 giờ ngày 10/12, xe 40 chỗ, 50 khách ảo.**

### ĐV-1. Máy xếp chuyến (A2)

- Khách (ảo hay thật) chỉ chọn **khung**. Máy thử các chuyến **đang bán** của khung theo thứ tự: chuyến chính trước, rồi chuyến thêm theo giờ đi, rồi theo id. Đây cũng là thứ tự bước đóng khung đang dùng [CODE `SimulatedOperations.java:177-180`].
- Một nhóm luôn đi **chung một chuyến**. Không chuyến nào đủ chỗ cho cả nhóm → ghi **từ chối**.
- Người thật **không** chọn được chuyến (T1). Form vẫn **hiện** các chuyến của khung (giờ, xe, vé/ghế) để nhân viên xem; sau khi bán báo "Đã xếp n vé vào chuyến …".
- Ví dụ: 18:00 đang 39/40, 18:30 đang 0/40. Mua 1 vé → 18:00. Mua 2 vé → 18:30.
- **Lý do:** máy luôn xếp vào chuyến sớm nhất còn đủ chỗ; "bị từ chối" chỉ có một nghĩa; job 10 giây, dự báo và đóng khung đều tính theo khung; bớt một nhánh code trong quỹ 10 ngày.

### ĐV-2. Ai đặt vé (B3)

- **Khách ảo:** tổng số khách D của khung lấy từ `HistorySimulation.demand`, **đúng bộ sinh** mà bước đóng khung đang dùng để rót vé [CODE `SimulatedOperations.java:169-170`]. Tổng khách giữ nguyên; chỉ khác là khách đến dần trong 7 ngày mở bán.
- [CODE] D của một khung không phụ thuộc ngày dựng bộ sinh: bộ sinh luôn chạy tới hết năm sau (`HistorySimulation.java:175-177, 203`), nên đêm nào tính D cho khung 10/12 cũng ra cùng một số.
- **Người thật:** form quầy (ĐV-6).
- Cả hai đi qua **cùng một BookingService**: cùng luật xếp, cùng khoá, cùng cách ghi từ chối.
- **Loại:** B1 (chỉ người thật: quá ít dữ liệu, vẫn phải giữ rót vé nên có hai nguồn vé chồng nhau); B2 (chỉ ghi thêm dòng đặt vé lúc đóng khung: job 10 giây vẫn không chạy, thời điểm đặt là giả).

### ĐV-3. Bộ đếm, khoá, chặn huỷ (C1)

1. **Bộ đếm.** Giữ cột `trips.tickets_sold`. Mỗi lượt đặt thành công cộng vào cột **và** ghi một dòng đặt vé, trong cùng một giao dịch. Không bỏ cột: 26.670 chuyến lịch sử không có dòng đặt vé nào; đếm dòng thì chúng thành 0 vé.
2. **Khoá cả khung.** Mỗi lượt đặt khoá (`SELECT … FOR UPDATE`) mọi chuyến đang bán của khung, **theo id tăng dần**, rồi mới đọc số vé và quyết định. Mỗi khung chỉ phục vụ một người một lúc.
   - Ví dụ: 18:00 đang 39/40, hai quầy cùng bán 1 vé. Không khoá: cả hai thấy còn 1 chỗ → 41 người trên xe 40 chỗ. Có khoá: quầy thứ hai chờ, đọc lại thấy 40/40, được xếp sang 18:30 hoặc bị từ chối.
   - Đây là phần mục IV.2 của đề cương yêu cầu.
   - **Form sửa chuyến cũng xếp hàng chung** (xem mục 4, phát hiện F-1).
3. **Chặn huỷ chuyến đang bán đã có vé.** Dự án không có hoàn vé; huỷ chuyến đang có 12 vé thì 12 dòng đặt vé trỏ vào chuyến đã huỷ.
   - [CODE] Luật chặn **xoá** đã có (`TripService.java:1905`); luật chặn **huỷ** chưa có.
   - [CODE] Mọi chỗ máy tự huỷ chuyến chỉ đụng chuyến **chờ duyệt** (chưa có vé): đóng khung (`SimulatedOperations.java:111-112`), vòng dự báo (`ForecastLoopService.java:116`), Admin từ chối (`TripService.java:1470, 2706`). Nên luật mới không làm hỏng job đêm.
   - **Bổ sung 2026-12-18 (lỗi #38, ruling của chủ dự án): chuyến đã có vé cũng không đổi tuyến, giờ đi, giờ đến.** Mỗi dòng đặt vé ghi tuyến và khung giờ lúc khách mua; ĐV-3 ban đầu chỉ chặn huỷ, xoá, nên form Sửa vẫn dời được chuyến có vé sang khung khác, tuyến khác. Nay `TripService.updateManualTrip(trip, before)` đếm vé dưới khoá (cùng khoá với F-1) và từ chối mọi thay đổi tuyến, giờ trước khi ghi; giá, số ghế (≥ vé), xe và kíp vẫn đổi được. Cần giờ khác thì phải chạy đúng giờ đã bán — dời chuyến kèm báo khách, chuyển vé là hướng phát triển.

### ĐV-4. Dự báo dùng số bị từ chối (D1)

- Khung có người bị từ chối thì dự báo coi nhu cầu là **"ít nhất = vé + số bị từ chối"** (khung bị chặn), thay vì "đúng bằng số vé".
- Ví dụ dịp Tết [minh hoạ]: 60 vé trên 80 ghế, 6 người bị từ chối (chuyến thêm được duyệt muộn). Không có D1: mô hình hiểu nhu cầu = 60. Có D1: "ít nhất 66".
- Chỉ sửa phần gom dữ liệu (`ForecastService.aggregateSlots`, :385-405) và nhãn của màn tự chấm: "bán hết" → "bị chặn" (`ForecastService.java:639, 738-746`). Không sửa `SlotDemandModel`: mô hình đã coi khung có vé ≥ chỗ là bị chặn (`SlotDemandModel.java:194`).
- Lịch sử cũ không có ai bị từ chối → các con số dự báo hiện nay **không đổi**.
- D2 (dự báo theo tốc độ đặt vé) để làm hướng phát triển.
- *Cách cài ở P9-4 (2026-12-02):* `BookingRepository.sumQuantityBySlotWithOutcome(REFUSED)` (một câu chọn cột, mọi nguồn: khách ảo lẫn quầy) → `ForecastService.aggregateSlots(chuyến, dòng từ chối, hôm nay)`. Khung đã có chuyến COMPLETED mà có người bị từ chối thành `{vé + từ chối, vé + từ chối}`; mô hình coi "số thấy được ≥ mức chặn" là bị chặn nên tự hiểu "ít nhất bằng đó". Dòng từ chối của khung chưa chạy xong bị bỏ (không tạo khung). `SlotDemandModel` không đổi một dòng code.
  - [CODE] Mức chặn có thể **thấp hơn số ghế**: hai chuyến cùng còn 3 chỗ, đoàn 5 người bị từ chối → 74 vé / 80 ghế thành `{79, 79}`. Vẫn đúng: chắc chắn có ít nhất 79 người muốn đi.
  - Nhãn "bán hết" → **"bị chặn"** ở màn Dự báo (cột Lịch sử, ô tổng, phần tự chấm, biểu đồ Tết, dòng mô hình); phần tự chấm so `min(dự báo; mức chặn)` với vé + số bị từ chối. Tên trường DTO (`soldOutDays`, `soldOutSlotDays`) giữ nguyên, javadoc ghi nghĩa mới.
  - Kiểm trên bản sao (code trước và sau P9-4, cùng dữ liệu): không có dòng từ chối → Dự báo, Đề xuất, What-if, Kế hoạch cặp tuyến giống hệt từng số. DB thật lúc đó có đúng một khung bị từ chối (tuyến 2, 12:00 ngày 02/12, 22/22 + 18) → chỉ chuỗi đó tăng (có ngày 92% xe chuẩn, cần 2 chuyến); số lãi của các khung khác xê dịch vài đồng vì độ phân tán nhị thức âm là chung cho mọi chuỗi.

### ĐV-5. Bảng đo sau khi khung chạy xong

- Mỗi khung đã chạy xong: **ghế, vé, số người bị từ chối, ghế trống**.
- Ví dụ: khung 10/12, dự báo trượt (1 xe): 40 / 40 / 10 / 0. Dự báo trúng (2 xe): 80 / 50 / 0 / 30.
- Trả lời câu "dự báo và điều chuyến phục vụ được bao nhiêu phần nhu cầu" cho chương đánh giá. Làm lộ ra mục 4A (khung chạy xe nhỏ hơn xe chuẩn của tuyến).
- Chủ dự án chốt **có làm** (2026-12-02); làm sau cùng vì cần dữ liệu từ chối của ĐV-2 và ĐV-4.
- *Cách cài ở P9-5 (2026-12-03):* màn **"Khung đã chạy"** (`/admin/analytics/slot-outcomes`, 7 hay 30 ngày), `SlotOutcomeService`. Khung = các chuyến COMPLETED cùng tuyến, ngày, giờ, như dự báo gom. Ngoài bốn cột của ĐV-5 có thêm số chuyến và **ghế xe chuẩn** của tuyến; khung có tổng ghế < một xe chuẩn mang nhãn "dưới xe chuẩn" (mục 4A). Dòng tổng: lấp đầy, **phục vụ được = vé ÷ (vé + bị từ chối)**.
  - [CODE] Khung không có dòng đặt vé nào (lịch sử mô phỏng, khung chạy trước 02/12) hiện "—" ở cột bị từ chối và không vào tỉ lệ phục vụ: lịch sử chỉ ghi `min(khách, ghế)`, người dư không được ghi, nên coi là 0 sẽ thổi phồng tỉ lệ.
  - Số đo trên bản sao DB thật (03/12, 7 ngày): 106 khung, lấp đầy 76,1%; 6 khung có dữ liệu đặt vé, phục vụ 89,1% (147 ÷ 165); 9 khung chạy dưới một xe chuẩn, và cả 18 người bị từ chối nằm ở một khung như vậy (tuyến 2, 12:00 ngày 02/12, xe 22 chỗ, xe chuẩn 40 chỗ).

### ĐV-6. Form quầy (F2), không làm trang khách (F3)

- Form "Bán vé tại quầy" trong trang quản trị: chọn tuyến, ngày, giờ khung → xem các chuyến của khung → nhập số vé (tên, SĐT không bắt buộc) → Bán.
- Lời chủ dự án (2026-12-02): F2 *"đúng thực chất đang hỗ trợ dự án"*; tìm chuyến, đặt vé, tra lịch sử *"đã cũ và hơi lệch với đồ án điều hướng và lập lịch"*.
- Hệ quả tài liệu: mục Phase 9 của `THESIS_ROADMAP.md` §5 phải viết lại theo hướng này.

### ĐV-7. Vé người thật cộng thêm (điểm 1)

- Đoàn 30 người mua ở quầy → khung có 50 + 30 = **80** khách, không phải 50.
- **Hệ quả:** lượt bán lúc demo trở thành lịch sử mà dự báo học. **Sao lưu DB trước khi demo, demo xong khôi phục.**
- Chỉ đúng từ khi bước đóng khung thôi rót vé (bậc 2). Trước đó bước đóng khung lấy `max(vé đã có, phần rót)` [CODE `SimulatedOperations.java:182`], nên vé thật bị tính lẫn trong D.
- *Cách cài ở P9-4 (2026-12-02):* `SimulatedOperations.close` chỉ còn cho từng chuyến đi hết FSM với đúng số vé nó có; bộ sinh không còn được dựng ở bước đóng khung. `Trip` mang `@DynamicUpdate` (P9-2), nên đổi trạng thái không ghi lại cột vé.

### ĐV-8. Khách ảo đặt dồn vào 01:00 (điểm 2)

- Khách ảo của một ngày đều đặt trong lần chạy 01:00 của job đêm. Giờ đặt trong ngày là giả; dự báo không dùng giờ đặt.
- Lần chạy bù (ĐV-10) ghi thời điểm chạy thật.

### ĐV-9. Mỗi khách ảo 1 vé (điểm 3)

- Không mô phỏng đi theo nhóm (sẽ phải bịa thêm tỉ lệ nhóm). Trường hợp "nhóm bị từ chối dù ghế lẻ ở hai chuyến cộng lại đủ" chỉ xảy ra với người thật.

### ĐV-10. Chạy bù (điểm 4, T8)

- [CODE] Job đêm tự chạy bù khi app khởi động (`NightlyDispatchService.java:65-70`). Tắt máy vài ngày → khách của mọi ngày bị lỡ đặt **cùng một lúc**; job 10 giây chỉ thấy kết quả cuối. **Chấp nhận, ghi vào phần giới hạn.**
- **Sau giờ xe chạy** (T8): [CODE] chuyến vẫn "đang bán" tới khi Admin bấm khởi hành hoặc bước đóng khung chạy (`SimulatedOperations.java:57, 186-187`).
  - Khách ảo được đặt bù vào chuyến **đang bán hoặc đã khởi hành** (hai trạng thái bước đóng khung xử lý), rồi bước đóng khung mới chốt. Ví dụ tắt máy tối 08/12, bật 10:00 ngày 11/12: 30 khách của 09 và 10/12 vẫn đặt → 40 vé, 10 bị từ chối. Không cho thì chốt 20 vé, dự báo học sai.
  - Người thật chỉ đặt chuyến **đang bán và chưa tới giờ chạy**.

### ĐV-11. Bước đặt vé đứng đầu job đêm (điểm 5)

- Thứ tự mới: **khách ảo đặt vé → đóng khung → lịch thường lệ → vòng dự báo** [CODE thứ tự cũ `NightlyDispatchService.java:103-134`].
- Phải đứng trước đóng khung: nếu đóng trước, khách của ngày xe chạy không còn chuyến để đặt và biến mất.
- Cái giá: đêm N-7 chuyến của khung N chưa tồn tại lúc bước đặt vé chạy. ĐV-12 vì thế cho nhóm sớm bắt đầu từ N-6. *(Từ 2026-12-25 lịch có trước 45 ngày — LD-1 — nên cái giá này không còn; N-6 giữ nguyên cho ngày thường.)*
- Bước đặt vé chạy cùng điều kiện với bước đóng khung (`dispatch.nightly.simulate-operations`).
- *Đo ở P9-6 (2026-12-03, tổng duyệt nhiều đêm):* khung mà chuyến của nó được lịch thường lệ tạo **trong chính lần chạy** nhận khách ảo vào **đêm sau**, vì bước đặt vé chạy trước bước lịch. Ngày thường không thấy: lịch tạo chuyến của ngày N từ đêm N-7, khách bắt đầu đặt từ N-6. Chỉ lộ khi lịch bị chậm vì lỡ đêm — ví dụ lỡ 01:00 ngày 03/12 thì đêm 04/12 tạo chuyến 10/12 sau bước đặt vé, phần N-6 của khung 10/12 được đặt đêm 05/12. Không khách nào mất: đêm sau đặt đủ số tới hạn.
- *Hệ quả, cài ở P9-4 (2026-12-02):* **bước khách ảo lỗi thì lần đó không đóng khung.** Cùng lý do như trên: bước đóng khung không còn tự thêm vé, và chuyến COMPLETED không nhận khách nữa, nên đóng một khung mà khách ảo chưa đặt xong (một khung lỗi làm dừng các khung sau nó) sẽ để khung đó thiếu khách mãi mãi. Lần chạy sau đặt nốt rồi mới đóng, như chạy bù. Lịch thường lệ và vòng dự báo vẫn chạy. Cái giá: lần đó Bảng điều hành còn chuyến "trễ giờ" và chuyến chờ duyệt quá giờ chưa bị huỷ; trang Đề xuất hiện dòng đỏ nêu lý do.

### ĐV-12. Đường đặt vé 15/25/60 [GIẢ ĐỊNH] (T5)

- **Ba nhóm ngày:** sớm 15% (N-6, N-5, N-4); vừa 25% (N-3, N-2); muộn 60% (N-1, N).
- **Chia bằng phép tính, không bốc thăm.** 50 khách: 7,5 / 12,5 / 30 → làm tròn giữ tổng (phần lẻ trao cho nhóm sớm hơn) → 8 / 12 / 30; mỗi nhóm chia đều cho các ngày của nhóm, phần dư cho ngày sớm hơn:

  | Ngày | N-6 | N-5 | N-4 | N-3 | N-2 | N-1 | N |
  |---|---|---|---|---|---|---|---|
  | Đặt thêm | 3 | 3 | 2 | 6 | 6 | 15 | 15 |
  | Cộng dồn | 3 | 6 | 8 | 14 | 20 | 35 | 50 |

- Mỗi đêm máy hỏi: "tới hôm nay khung này lẽ ra đã có bao nhiêu khách ảo đặt; đã ghi bao nhiêu; thiếu thì đặt nốt". Cách hỏi này tự lo chạy bù (ĐV-10), khách phải chờ (ĐV-13) và chạy lại không trùng.
- *(Sửa 2026-12-25, LD-6 trong `long_schedule_decisions.md`: lịch nay mở bán trước 45 ngày, nên khung trong cửa sổ Tết có 60% khách đặt từ N-30 tới N-7. Các ngày lễ khác vẫn theo dòng dưới.)*
- **Ngày lễ dùng chung tỉ lệ.** Chuyến chỉ mở bán 7 ngày trước [CODE `RegularTimetableService.java:69`], nên đường riêng cho lễ chỉ thêm một số bịa. Để làm hướng phát triển.
- **Đo được ở P9-3 (2026-12-02, job đêm thật trên bản sao DB thật):** lần chạy đầu đặt 1.135 khách, từ chối 18, ở 116 khung; các khung còn ≥ 72 giờ đầy tối đa 20%, không khung nào > 90%, job 10 giây không tạo chuyến nào — đúng hệ quả dưới đây.
- **Hệ quả:** tới mốc 72 giờ (18:00 ngày N-3) mới có 14/50 = 28% khách ảo đặt. Job 10 giây cần > 90% ghế [CODE `Trip.java:166-167`, `TripService.java:46`], nên khung 40 chỗ phải có trên ~130 khách. **Job 10 giây gần như chỉ chạy nhờ vé người thật.** Câu nói khi bảo vệ: *dự báo lo phần nhu cầu đoán trước được; job 10 giây bắt những đợt đặt sớm bất thường mà dự báo không thấy.*

### ĐV-13. Khung chưa có chuyến đang bán (T7)

- [CODE] Lịch thường lệ tạo chuyến chính ở trạng thái **chờ duyệt** khi không có xe hoặc tài xế đứng đúng bến (`RegularTimetableService.java:49`). Chuyến chờ duyệt chưa bán được.
- Khách ảo của khung chưa có chuyến đang bán (hay đã khởi hành, ĐV-10) **chờ đêm sau**, không ghi từ chối. Ví dụ chuyến 10/12 chờ duyệt tới 07/12: 8 khách của 04–06/12 đặt cùng 6 khách của đêm 07/12.
- **Lý do không từ chối ngay:** khi chạy bù, bước đặt vé chạy trước bước tạo chuyến (ĐV-11), nên khung sắp được tạo sẽ bị ghi từ chối oan.
- Khung tới giờ chạy mà chưa từng có chuyến được bán → khách của khung **bỏ đi**, không ghi gì (giống hôm nay).
- Người thật: khung chưa có chuyến đang bán → form báo "chưa mở bán", không ghi gì.

### ĐV-14. Quầy: gõ nhầm (T9)

- **Không huỷ vé** — giữ phạm vi đã ghi trong roadmap (`THESIS_ROADMAP.md:52`). Lúc demo đã có bản sao lưu (ĐV-7).
- Nhóm **lớn hơn số ghế của chuyến lớn nhất trong khung** → lỗi nhập liệu, **không ghi gì**. Ví dụ gõ 300 thay vì 30: nếu ghi "từ chối 300", D1 sẽ cho dự báo học "ít nhất 340 chỗ".
- Nhóm vừa một chuyến nhưng khung hết chỗ → vẫn ghi từ chối.
- Tên và SĐT khách không bắt buộc, chỉ lưu vào dòng đặt vé.

### ĐV-15. Ngày chuyển giao (T10)

- Không viết code riêng. Lần chạy đầu tiên với code mới = một lần chạy bù lớn (ĐV-10, ĐV-12): mọi khung đang mở bán nhận một lần toàn bộ khách ảo lẽ ra đã đặt; chuyến đã chạy mà chưa đóng cũng được đặt đủ rồi mới đóng, nên lịch sử không hổng ngày nào.
- Hệ quả: đêm đầu số vé nhảy vọt. **Bật tính năng trên DB thật ít nhất 7 ngày trước buổi demo**, sao lưu trước khi bật.

---

## 4. Phát hiện khi lập kế hoạch (2026-12-02)

- **F-1. Form sửa chuyến có thể ghi đè số vé vừa bán.** [CODE] `AdminTripManagementController.updateTrip` (:360-439) đọc chuyến từ DB **ngoài** giao dịch, chép các ô của form vào, rồi `TripService.updateManualTrip` (:1077-1095) `save` cả dòng. `Trip` không có `@DynamicUpdate` hay `@Version`, nên câu UPDATE ghi **mọi cột**, gồm `tickets_sold` đọc lúc đầu request. Nếu một lượt đặt vé commit giữa lúc đọc và lúc lưu (trong cùng một request POST), số vé vừa bán bị ghi đè. Hôm nay không lộ vì chưa màn nào ghi vé. Cách xử lý nằm trong ĐV-3: `updateManualTrip` khoá dòng chuyến rồi đọc lại số vé trước khi kiểm và lưu.
  - *Cách cài ở P9-2 (2026-12-02):* gốc rộng hơn form Sửa — mọi lối nạp chuyến → đổi một trường → lưu (bấm "Xuất phát", duyệt, sửa…) đều ghi lại số vé cũ. Hai bước: (1) `@DynamicUpdate` trên `Trip`: câu UPDATE chỉ ghi cột thật sự đổi, nên đổi trạng thái hay giá không đụng tới `tickets_sold`; (2) `updateManualTrip` lấy số vé bằng `TripRepository.lockTicketsSold` (`SELECT tickets_sold … FOR UPDATE`) trước mọi kiểm tra, để "ghế ≥ vé" và "xe đủ chỗ" so với số mới nhất. Test làm hỏng cho thấy (1) cũng cần cho chính (2): Hibernate flush phiên ngay trước câu SQL thuần, và không có `@DynamicUpdate` thì lần flush đó chép lại số vé cũ rồi câu khoá đọc lại đúng số cũ ấy.
- **F-2. Khoá theo id, không khoá theo điều kiện.** InnoDB khoá mọi dòng nó quét khi `SELECT … FOR UPDATE` theo điều kiện (tuyến, giờ, trạng thái), có thể khoá cả nghìn chuyến của tuyến. Cách làm: đọc thường để lấy id các chuyến của khung, rồi khoá đúng các id đó theo thứ tự tăng dần, và kiểm lại trạng thái sau khi khoá.
- **F-3. Đối tượng cũ trong phiên.** App bật open-in-view (mặc định của Spring Boot), nên một chuyến đã nạp trước đó trong cùng request có thể giữ số vé cũ dù câu khoá đọc được số mới. BookingService phải đọc lại chuyến dưới khoá (refresh), không dùng bản đã nạp.
  - *Cách cài ở P9-1 (2026-12-02):* F-2 và F-3 gộp làm một bước — `refresh(chuyến, PESSIMISTIC_WRITE)` từng chuyến theo id tăng dần. Đó là một lần đọc **có khoá** theo khoá chính: khoá đúng dòng đó, và lấy số mới nhất đã commit, ghi đè cả bản cũ trong phiên lẫn ảnh chụp REPEATABLE READ của giao dịch. Một `refresh` thường thì không đủ: nó đọc từ ảnh chụp, có thể vẫn là số cũ.
- **F-4. Luật chặn xoá cũng kiểm số vé mà không khoá** (tìm ra ở P9-1). [CODE] `TripService.deleteTrip` (:1862-1876) đọc chuyến bằng `findById` rồi mới hỏi `deleteRefusalReason`. Một lượt đặt vé commit giữa hai bước đó thì chuyến đang có vé vẫn bị xoá mềm — cùng kẽ hở với luật chặn huỷ. Xử lý ở P9-2 cùng chỗ với luật chặn huỷ: khoá dòng chuyến rồi mới kiểm. Kèm theo: câu từ chối nhánh ACTIVE hiện khuyên *"dùng chức năng 'Hủy chuyến' … để hệ thống xử lý hoàn vé"* (:1904-1909), sẽ sai sau P9-2 vì huỷ cũng bị chặn và dự án không có hoàn vé; phải viết lại (chuyến đã có vé thì phải chạy; hỏng xe thì đổi xe ở form Sửa).
  - *Cách cài ở P9-2 (2026-12-02):* `deleteTrip` và lệnh huỷ ACTIVE → CANCELLED trong `updateTripStatus` đếm vé bằng `lockTicketsSold`; chính sách huỷ thành `TripService.cancelRefusalReason(trip)` (cùng khuôn `deleteRefusalReason`) cho mọi lớp mời: danh sách chuyến, bảng điều hành, form Sửa. Câu từ chối xoá đã viết lại.

---

## 5. Giới hạn sẽ ghi vào báo cáo

1. Khách ảo là mô phỏng: tổng khách lấy từ bộ sinh lịch sử; tỉ lệ đặt sớm/muộn là giả định (ĐV-12).
2. Giờ đặt trong ngày của khách ảo là giả, dồn vào 01:00 (ĐV-8).
3. Khách ảo không đi theo nhóm (ĐV-9).
4. Tắt máy thì khách của các ngày bị lỡ đặt dồn một lần; job 10 giây có thể phản ứng muộn (ĐV-10). Khung có chuyến được lịch tạo trong chính lần chạy bù thì nhận khách vào đêm sau (ĐV-11). Tổng duyệt P9-6: tắt máy 3 đêm, lần chạy bù đặt 1.868 khách và đóng đủ 72 chuyến, không khách nào mất.
5. "Nhu cầu ≥ vé + số bị từ chối" chỉ chính xác trong mô phỏng: người thật bấm thử lại 3 lần bị đếm 3 lượt từ chối.
6. Nhóm có thể bị từ chối dù ghế lẻ ở hai chuyến cộng lại đủ, vì nhóm không bị tách (ĐV-1).
7. Không huỷ vé, không trang cho khách (ĐV-6, ĐV-14).
8. Job 10 giây hầu như chỉ được kích hoạt bởi vé người thật (hệ quả ĐV-12).
9. Dự báo trúng mà thẻ đề xuất bị lỗ thì vòng dự báo không được tạo, nên vẫn có người bị từ chối (lần đo GĐ6: 37/41 thẻ lỗ).
10. **"Khung đông" đo theo ghế của xe chuẩn của tuyến, không theo xe thật chạy khung** (mục 4A, phát hiện phiên 26/11, `RecommendationService` bỏ qua khung không đông theo xe chuẩn). Khung chạy xe nhỏ hơn có thể có người bị từ chối mà dự báo không báo nóng. Màn "Khung đã chạy" (ĐV-5) làm lộ ra: ngày 02/12, tuyến 2 lúc 12:00 chạy xe 22 chỗ (xe chuẩn 40 chỗ), 18 người bị từ chối. Chưa sửa, để làm hướng phát triển.

---

## 6. Lịch sử quyết định

| Ngày | Thay đổi |
|---|---|
| 2026-11-30 | Đưa ra gói ĐV-1…ĐV-6 (phiên `fc174776`), chưa chốt |
| 2026-12-01 | Luồng chạy theo ngày và 5 điểm cần chốt; câu hỏi chọn chuyến cho người thật (phiên `0fcf9de9`, `0221c2af`) |
| 2026-12-02 | Chủ dự án chốt A2, B3, D1, F2 và 5 điểm; sau đó chốt T1–T5, T7–T10 → ĐV-1…ĐV-15. Ghi F-1…F-3 khi lập kế hoạch |
| 2026-12-02 | Chủ dự án duyệt kế hoạch (*"duyệt kế hoạch, bắt đầu P9-1 đi"*). P9-1: ghi cách cài F-2/F-3; thêm F-4 (luật chặn xoá không khoá), xử lý ở P9-2 |
| 2026-12-02 | P9-2: ghi cách cài F-1 (thêm `@DynamicUpdate` trên `Trip`, ngoài kế hoạch, vì gốc của F-1 rộng hơn form Sửa) và F-4 |
| 2026-12-02 | P9-3: ghi số đo của ĐV-12 trên bản sao; ghi rằng P9-3 phải bật trên DB thật cùng P9-4 (bước đóng khung còn rót vé) |
| 2026-12-02 | P9-4: ghi cách cài ĐV-4 (D1, mức chặn có thể dưới số ghế, nhãn "bị chặn") và ĐV-7; thêm hệ quả của ĐV-11: bước khách ảo lỗi thì lần đó không đóng khung |
| 2026-12-03 | P9-6: ghi điều tổng duyệt nhiều đêm đo được ở ĐV-11 (khung có chuyến vừa tạo trong lần chạy nhận khách đêm sau khi lịch bị chậm) và bổ sung giới hạn 4 |
| 2026-12-03 | P9-5: ghi cách cài ĐV-5 (khung không có dữ liệu đặt vé hiện "—", không vào tỉ lệ phục vụ; cột xe chuẩn); thêm giới hạn 10 = mục 4A, có ví dụ trên dữ liệu thật |
