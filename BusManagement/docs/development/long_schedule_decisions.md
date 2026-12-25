# Lịch 45 ngày: lên lịch và bán vé sớm để đón Tết

> **Sổ quyết định, kế hoạch và kết quả của đợt "lịch dài".**
> - Mã **LD-** (lịch dài) là duy nhất trong cả project; không trùng QĐ- / CM- / ĐV- của ba đợt trước.
> - Bàn bạc: 2026-12-24 và 2026-12-25. Chủ dự án duyệt 2026-12-25.
> - Ký hiệu: **[CHỐT]** = chủ dự án đã duyệt; **[CÁCH CÀI]** = chi tiết chọn khi làm, chủ dự án có thể đổi; **[GIẢ ĐỊNH]** = số tự đặt ra, phải nói rõ khi bảo vệ.

---

## 1. Vì sao có đợt này

Lịch nghỉ Tết biết trước 1–3 tháng, và nhà xe thật mở bán vé Tết trước 50–70 ngày. App thì chỉ lên lịch trước 7 ngày. Hệ quả:

1. Ngày 25/12/2026, khách chưa mua được vé về quê ngày 02/02/2027.
2. Admin chỉ biết ngày nào thiếu xe trước một tuần.
3. Xe đầy quá trễ. Job 10 giây chỉ thêm chuyến khi còn ít nhất 72 giờ, mà 60% khách ảo đặt trong 2 ngày cuối.

**Câu trả lời khi bảo vệ:** *lịch, xe, tài xế và vé được mở trước 45 ngày; dự báo xem trước 90 ngày; mỗi đêm hệ thống dự báo lại và đề xuất thêm chuyến.*

---

## 2. Bảng quyết định

| LD | Nội dung | Loại |
|---|---|---|
| LD-1 | Lịch thường lệ có xe, có tài xế, mở bán trước **45 ngày** (cũ: 7) | [CHỐT] |
| LD-2 | Thẻ Đề xuất, What-if, Kế hoạch cặp tuyến và vòng dự báo của job đêm cùng nhìn 45 ngày đó | [CÁCH CÀI] |
| LD-3 | Màn Dự báo xem trước **90 ngày** (cũ: 35) | [CHỐT] |
| LD-4 | Các mốc 7 và 35 ngày có ý nghĩa khác thì **giữ nguyên** | [CÁCH CÀI] |
| LD-5 | Mỗi xe ghi được **nhiều ngày bảo trì** dự kiến (cũ: một ngày) | [CHỐT] |
| LD-6 | Khách ảo đặt vé Tết rải từ **30 ngày** trước; ngày thường giữ như cũ | [CHỐT]; tỉ lệ là [GIẢ ĐỊNH] |
| LD-7 | Thêm **5 xe**: 3 xe 50 chỗ và 2 xe 40 chỗ | [CHỐT] tăng xe; số lượng và loại là [CÁCH CÀI] |
| LD-8 | Tab "Lấp đầy" của Analytics bỏ tỉ lệ lấp đầy trung bình và biểu đồ | [CHỐT] |
| LD-9 | **Không** tăng giá vé Tết, **không** thêm tài xế | [CHỐT] bỏ giá Tết |
| LD-10 | Hai danh sách chuyến mặc định chỉ hiện những ngày gần | [CÁCH CÀI], phát sinh khi làm |
| LD-11 | Khi thiếu lịch nhiều ngày, job đêm làm **từng ngày một**: xếp lịch ngày đó, mở vòng tăng cường của ngày đó, rồi mới sang ngày kế | [CÁCH CÀI], phát sinh khi chạy thử |
| LD-12 | Job 10 giây tìm xe và tài xế cho **cả vòng đi và về**, cùng luật với màn Đề xuất (cũ: một lượt đi) | [CHỐT] hướng sửa; chi tiết ở mục LD-12 là [CÁCH CÀI] |
| LD-13 | Mỗi người có **ít nhất 2 ngày nghỉ mỗi tháng**: máy, ô chọn và cổng lưu cùng giữ; kíp xoay vòng; nút "Chia lại ngày nghỉ" cho lịch đã xếp | [CHỐT] làm luật này (đề cương I.2.b, I.3.b); cách đếm và nút là [CÁCH CÀI] |
| LD-14 | What-if **trừ các chuyến đã có trong lịch** trước khi nói đội xe còn chở thêm được bao nhiêu (thay cách tính ngày 2026-07-25) | [CHỐT] hướng sửa; chi tiết là [CÁCH CÀI] |

---

## 3. Chi tiết

### LD-1. Lịch thường lệ 45 ngày

- Job đêm giữ lịch đủ từ hôm nay tới D+45. Đêm đầu tạo khoảng 700 chuyến, các đêm sau mỗi đêm một ngày (18 chuyến).
- Ví dụ: đêm 25/12 lịch tới 08/02, qua mùng 1 Tết (06/02). Chuyến quay lại TP.HCM ngày 11/02 mở bán từ đêm 28/12.
- Vì sao 45 mà không phải 30: khách muốn mua vé quay lại cùng lúc với vé về quê. Mua ngày 02/01 cho chuyến 11/02 là 40 ngày.
- Sửa **CM-14, CM-21** (lịch trước 7 ngày, một lần bấm tối đa 14 ngày). Nút "Tạo lịch" nay tối đa 46 ngày: hôm nay cộng 45 ngày.

### LD-2. Mọi màn quyết định cùng một tầm

- Vòng dự báo của job đêm: từ D+3 (hạn 72 giờ) tới D+45. Sửa **QĐ-5** và **QĐ-24** (D+3…D+7).
- Đề xuất và What-if phải cùng tầm, vì hai màn đếm cùng số chuyến thêm (CT7).

### LD-3. Xem trước 90 ngày

- Chỉ để xem, không tạo chuyến. Ngày 25/12/2026 thấy tới 25/03/2027, trọn đợt Tết.
- Sai số tăng ít khi nhìn xa. Mô phỏng, mọi ngày: 21,1% ở tầm 1–7 ngày, 22,1% ở tầm 64–91 ngày.

### LD-4. Những mốc không đổi

| Mốc | Giá trị | Vì sao giữ |
|---|---|---|
| Tự chấm điểm trên màn Dự báo | 8 tuần, tầm 1–7 ngày | Là cách đo, để so được với số đã báo cáo |
| Khối "Tết vừa qua" | 35 ngày | Như trên |
| Giữ xe ở bến xa (CM-31) | tối đa 7 ngày | Chờ lâu hơn thì tiền chờ vượt tiền chạy rỗng về |
| Lịch sử cũ quá thì không tự tạo vòng (CM-10) | 7 ngày | Là độ mới của dữ liệu, không phải tầm nhìn |
| Hạn tăng cường | 72 giờ | Còn ít hơn thì không kịp bán vé |

### LD-5. Nhiều ngày bảo trì cho một xe

- Trước đây mỗi xe chỉ ghi được **một** ngày bảo trì. Xe chạy khoảng 300–450 km mỗi ngày, mốc dừng là 4.500 km, nên trong 45 ngày cần 3–4 lần.
- Đã đo khi chỉ đổi số ngày (bản sao DB, 90 ngày): **1.170 trên 1.620 chuyến không có xe**. Ghi được nhiều ngày: còn **6**.
- **[CÁCH CÀI]** Cột cũ `buses.planned_maintenance_date` vẫn là ngày **gần nhất**. Các ngày sau nằm ở bảng mới `bus_later_maintenance_dates`. Dữ liệu đang có không phải chuyển đổi.
- Km đếm lại từ 0 sau **mỗi** ngày bảo trì. Ví dụ xe bảo trì 05/01 và 19/01: chuyến ngày 12/01 tính km từ 06/01, chuyến ngày 25/01 tính từ 20/01.

### LD-6. Khách ảo đặt vé Tết sớm [GIẢ ĐỊNH]

- Áp dụng cho khung nằm trong cửa sổ Tết của `HolidayCalendar`, cùng cửa sổ mà dự báo dùng.
- **60%** đặt đều từ N-30 tới N-7. **40%** còn lại đặt trong 7 ngày cuối, theo đúng đường 15/25/60 của ĐV-12.
- Tổng khách của khung **không đổi**, chỉ đổi lúc đặt.
- Cơ sở: khoảng 60% vé Tết tại TP.HCM đã bán khi còn khoảng 11 ngày tới Tết 2026 ([VTV, 06/02/2026](https://vtv.vn/tp-ho-chi-minh-da-ban-khoang-60-ve-xe-tet-100260206160941638.htm)). Bài báo cho **một** con số, còn hình dạng đường đặt vé là giả định.
- Sửa **ĐV-12** ("ngày lễ dùng chung tỉ lệ"). Lý do cũ là chuyến chỉ mở bán 7 ngày trước, nay không còn đúng.

### LD-7. Thêm 5 xe

Tính trên giấy, 4.590 khách rời TP.HCM từ 28/01 tới 05/02:

| Số xe chạy được | Chở được |
|---|---|
| 17 (hiện nay) | 94% |
| 20 (+3) | 99% |
| 22 (+5) | 99% |

- 3 xe là đủ chở, 2 xe thêm để thay khi có xe hỏng hoặc bảo trì. Ngày thường 17 xe đã đủ.
- Loại xe: 50 chỗ cho Cần Thơ, 40 chỗ cho Đà Lạt, là hai tuyến thiếu ghế nhiều nhất dịp Tết.
- Đây là dữ liệu, không phải code: thêm ở màn Quản Lý Xe.
- Phép tính bỏ qua bảo trì và vị trí của kíp xe, nên là mức trần. **Chạy thử thật thấp hơn nhiều** (22 xe: 80% khách rời TP.HCM), xem mục 5.

### LD-8. Bỏ tỉ lệ lấp đầy trung bình

- Lịch 45 ngày có hàng trăm chuyến mới mở, 0 vé, nên con số trung bình không còn ý nghĩa. Dự báo cũng đã chuyển sang tính số khách từ QĐ-1.
- **Giữ** phần "một khung bán quá 90% ghế": đó là tín hiệu của job 10 giây.

### LD-9. Những gì không làm

- **Giá Tết:** chủ dự án bỏ ngày 2026-12-25. Khách ảo không phản ứng với giá, nên doanh thu tăng sẽ là số ảo.
- **Thêm tài xế:** ngày đông nhất cần khoảng 25 người, app có 33.
- **Đổi xe hàng loạt** khi một xe hỏng: để làm sau. Mỗi xe giữ khoảng 40 chuyến sắp tới thay vì 10, và app bắt đổi từng chuyến.

### LD-10. Danh sách chuyến chỉ hiện những ngày gần

Lịch 45 ngày có khoảng 800 chuyến sắp tới, trước đây khoảng 130. Hai chỗ từng liệt kê hết nay được thu lại:

- **Danh sách chuyến:** chuyến đang mở bán chỉ hiện 7 ngày tới. Chọn được 30 ngày hay tất cả; trang ghi rõ đang ẩn bao nhiêu chuyến. Chuyến chờ duyệt và đang chạy **luôn hiện**, vì Admin phải xử lý. Sửa **QĐ-12** ("chuyến chưa kết thúc luôn hiện").
- **Form sự cố:** ô chọn chuyến chỉ mời chuyến từ 7 ngày trước tới 7 ngày sau hôm nay. Sự cố gắn với chuyến đang chạy hay vừa chạy, không gắn với chuyến tháng sau.

Phần kỹ thuật đi kèm, để máy không chậm:

- Bộ chọn xe và tài xế nạp danh sách xe, người và chuyến **một lần** cho cả đêm, rồi tra theo từng xe, từng người. Luật chọn không đổi: chạy trước và sau khi sửa ra đúng cùng 1.052 chuyến.
- Thêm chỉ mục `idx_trips_forecast_loop` cho cột `trips.forecast_loop_id`. Thiếu nó, trang danh sách chuyến mất 26 giây.

### LD-11. Xếp bù từng ngày một

- **Vấn đề, thấy khi chạy thử tới Tết:** đêm đầu, job xếp một lèo lịch thường lệ của 46 ngày rồi mới mở vòng tăng cường. Lúc đó lịch thường lệ đã giữ gần hết xe của những ngày sát Tết. Đêm đầu tính từ 25/12 phủ tới 08/02, tức trọn đợt cao điểm.
- **Cách sửa:** thiếu từ hai ngày trở lên (lần đầu, hoặc máy tắt nhiều đêm) thì xếp từng ngày, ngày nào mở vòng tăng cường của ngày đó trước khi xếp ngày kế. Đây đúng là thứ tự của những đêm bình thường, khi mỗi đêm chỉ thêm một ngày.
- **Lợi ích đo được: có, nhưng nhỏ.** Số lượt tăng cường cho 28/01–05/02 sau đêm đầu: 17 xe từ 45 lên 51, 22 xe từ 70 lên 76. Với 17 xe, từ 25/12 tới 08/02 chở thêm 223 khách. Đổi lại, lần chạy đầu lâu hơn (khoảng 3 phút thành 6–9 phút).
- Đêm bình thường không đổi gì. Sau phần xếp bù, hai bước cũ vẫn chạy một lần trên cả tầm, nên việc giữ và rút vòng không đổi.
- Nút "Tạo lịch" **không** có phần này: nó chỉ tạo chuyến thường lệ. Lần đầu nên để job đêm hoặc nút "Chạy ngay" làm, đừng bấm "Tạo lịch" 46 ngày trước.
- Code: `NightlyDispatchService.fillDayByDay`, `RegularTimetableService.unplannedDays`, `ForecastLoopService.addLoops`.

### LD-12. Job 10 giây tìm xe cho cả vòng

- **Vấn đề (lỗi #48), thấy khi rà soát trước báo cáo:** trên lịch 45 ngày, job 10 giây đề xuất chuyến mà không gán được xe nào. Thử trên bản sao DB thật ngày 25/12: bán 95% ghế cho 53 khung của 29–31/12, job đề xuất 53 chuyến, **0 chuyến có xe**.
- **Lý do:** job tìm xe cho **một lượt đi**. Xe đang đứng ở Miền Đông nào cũng có chuyến kế tiếp đi từ Miền Đông. Nếu xe chạy lượt đi rồi nằm lại Vũng Tàu thì nó lỡ chuyến kế tiếp, nên luật vị trí (QĐ-23) loại hết. Màn Đề xuất từng gặp đúng chuyện này và đã sửa ở CT7c (CM-24).
- **Cách sửa:** chọn **cả vòng một lần**, một xe và một tài xế. Ví dụ khung Miền Đông → Vũng Tàu 06:00 ngày 30/12 đầy vé: xe chạy thêm lúc 06:30, về bằng khung 12:00 của Vũng Tàu, tới Miền Đông 14:00, kịp chuyến 18:00 đã xếp sẵn.
- Khung đầy đi từ **bến xa** thì ngược lại: xe chạy từ bến nhà tới trước bằng khung muộn nhất còn kịp, rồi chạy chuyến thêm. Xe đang đứng sẵn ở bến xa thì chỉ cần một lượt, như trước.

**Giữ nguyên:** khi nào đề xuất (đầy trên 90% ghế, còn ít nhất 72 giờ, mở bán đủ 48 giờ hoặc đầy từ 95%), chuyến thêm chạy sau giờ khung 30 phút, và Admin luôn là người duyệt.

**Chi tiết chọn khi làm [CÁCH CÀI]:**

1. Lượt đi kèm là một chuyến tăng cường thật của khung chiều ngược: chạy đúng giờ khung, bán đúng giá của khung đó, số ghế theo xe.
2. Hai lượt nối với nhau như vòng dự báo, nên mọi luật "cả vòng" có sẵn áp dụng luôn: xác nhận, từ chối, hủy, xóa đều theo cả vòng; đổi xe một lượt thì được nhắc đổi lượt kia.
3. Không xếp được cả vòng thì đề xuất chuyến **không có xe** để Admin phân công tay. Không chạy một chiều rồi để xe nằm lại bến xa.
4. Vòng này sinh ra từ vé bán thật, nên **không xét lãi** và job đêm **không giữ, không rút** nó theo dự báo. Cột `trips.loop_by_scan` để phân biệt.
5. Không ai duyệt tới lúc lượt đầu khởi hành thì job đêm hủy **cả vòng**.
6. Admin từ chối mà khung vẫn đầy thì job đề xuất lại (luật cũ, TC_AI_009). Muốn người khác lái thì xác nhận trước, rồi đổi ở form Sửa.
7. Vòng không có phụ xe, như vòng dự báo: tuyến từ 8 giờ trở xuống không bắt buộc.
8. Tuyến không có chiều ngược, hoặc dài trên 8 giờ (cần hai tài xế), vẫn tìm xe cho một lượt như trước.

**Kết quả đo:** mục 5.6.

- Code: `LoopChooser` (luật chọn vòng, tách từ `RecommendationService` để dùng chung), `TripService.assignExtra`, `saveExtra`, `cancelExpiredPending`.

### LD-13. Ít nhất 2 ngày nghỉ mỗi tháng

- **Vấn đề (lỗi #49):** đề cương I.2.b ghi *"không cho phép gán tài xế nếu… chưa nghỉ đủ 2 ngày/tháng"*, I.3.b ghi Dashboard hiện ai đủ, ai chưa đủ. Cả hai chưa từng được làm. Trước đây không lộ vì lịch chỉ có 7 ngày; từ LD-1 thì tháng 1/2027 có **24 / 33 người không nghỉ ngày nào**.
- **Vì sao dồn vào 24 người:** máy chọn người ít giờ lái nhất trong ngày. Sáng ra ai cũng 0 giờ, nên người đứng đầu danh sách luôn được chọn.

**Luật:**

1. Tính theo **tháng dương lịch**. Ngày nghỉ là ngày không có chuyến nào chạm vào, dù đi với vai gì (lái chính, lái phụ, phụ xe).
   Ví dụ: chuyến 18:00 ngày 4 tới nơi 00:00 ngày 5 thì ngày 5 vẫn là ngày nghỉ; tới 00:30 thì không.
2. Ngày chờ ở bến xa giữa hai lượt của một vòng là **ngày làm**. Ngày chưa xếp lịch là ngày nghỉ.
3. **Cứng như trần 8 giờ một ngày**, cho mọi vai: máy không chọn, ô chọn không mời, bấm lưu thì bị từ chối.
4. Chỉ hỏi khi chuyến **lấy đi một ngày nghỉ**. Người đã có chuyến sáng ngày 10 thì nhận thêm chuyến chiều ngày 10 được. Sửa giá một chuyến mà không đổi người, không đổi ngày thì được, kể cả khi tháng đó đã thiếu từ trước.
5. **Xoay vòng:** bằng giờ lái trong ngày thì chọn người đã làm ít ngày hơn trong tháng.
6. **Phụ xe:** máy chọn người **hôm đó đã có việc** trước. Chuyến từ 8 giờ trở xuống không bắt buộc có phụ xe, nên không nên lấy ngày nghỉ của ai chỉ để đi phụ. Ví dụ: chuyến 18:00 cần phụ xe, An đã lái chuyến sáng, Bình đang nghỉ thì chọn An.

**Nút "Chia lại ngày nghỉ"** (màn Lịch thường lệ) dành cho lịch đã xếp trước khi có luật:

- Người thiếu ngày nghỉ **nhường nguyên một lượt đi–về** cho người khác, cùng vai. Ví dụ: chuyến 06:00 đi Vũng Tàu và chuyến 12:00 về nhường cùng lúc, nên cả hai người đều bắt đầu và kết thúc ở bến nhà.
- Không đổi xe, giờ, giá, vé. Không đụng chuyến trong 72 giờ tới, chuyến tăng cường, chuyến chờ duyệt.
- Ai không tìm được người thay thì trang nêu tên, và lịch của người đó giữ nguyên.
- **Bản nháp đã bỏ:** xếp lại kíp cho mọi chuyến theo thứ tự giờ. Nó kẹt ngay ở 29/12: ai có vòng tăng cường cuối tháng đều bị luật vị trí (QĐ-23) loại khỏi chuyến lẻ, như chuyện từng gặp ở CM-24.

**Hiển thị:** bảng "Ngày nghỉ" ở tab Tài xế của Analytics (tháng này, tháng sau); số người đủ / thiếu từng tháng ở màn Lịch thường lệ; màn Đề xuất tài xế không mời người cần giữ ngày nghỉ.

- `Driver.monthlyRestDays` vẫn **không dùng**: số ngày nghỉ đếm thẳng từ lịch, nên không thể lệch khi chuyến bị sửa, hủy hay xóa.
- Code: `domain/RestDayRule`, `RestDayService`, `TripService` (`requireRestDays`, `RestLedger`, `personForBlock`, `standInFor`). Kết quả đo: mục 5.7.

### LD-14. What-if trừ lịch đã có

- **Vấn đề (lỗi #50):** What-if so số chuyến thêm với **cả** năng lực đội xe, như thể xe chưa có việc gì. Bớt 20 xe, còn 4 xe, màn vẫn báo "Đủ năng lực".
- **Thay quyết định 2026-07-25** (roadmap §9: không trừ, chỉ ghi rõ trên màn). Lúc đó DB chưa có lịch thường lệ, và lý do là tránh đọc lịch từng khung. Từ CT7 màn này đã đọc lịch để đếm chuyến thêm, nên lý do đó không còn. Nó **vẫn không** chọn xe hay chọn người.

**Cách tính:** năng lực còn lại của **từng ngày** = năng lực một ngày − số chuyến đã có trong lịch ngày đó, không nhỏ hơn 0.
Ví dụ: đội xe chạy được 68 chuyến một ngày, ngày đó lịch có 20 chuyến thì còn 48 cho chuyến thêm. Đội xe chỉ chạy được 13 thì còn 0.

1. "Đã có trong lịch" gồm chuyến thường lệ, chuyến tăng cường và chuyến chờ duyệt, trừ chuyến đã hủy. Khung dự báo chưa có chuyến tính là một.
2. Hai cột (hiện trạng, kịch bản) dùng cùng một lịch: thêm bớt xe không làm lịch thay đổi.
3. Có ngày đội xe không chạy nổi cả lịch đã có thì màn báo thẳng và nêu nút thắt, kể cả khi không cần chuyến thêm nào.
4. Mỗi chuyến thêm vẫn tính là một lượt xe (W1, không đổi).
5. **Vẫn lạc quan:** phép đếm theo ngày không thấy xe đang ở bến khác, hay bận đúng giờ đó. Xếp được thật hay không thì xem màn Đề xuất.

- Code: `WhatIfSimulationService` (`scheduledByDay`, `spareOn`, `coverableSlots`, `selectCoveredTrips`). Kết quả đo: mục 5.8.

---

## 4. Kế hoạch

- [x] Ghi quyết định (file này).
- [x] LD-1…LD-4: tầm lịch và dự báo.
- [x] LD-5: nhiều ngày bảo trì.
- [x] LD-6: khách ảo đặt vé Tết sớm.
- [x] LD-8: tab Analytics.
- [x] LD-10, LD-11: phát sinh khi làm và khi chạy thử.
- [x] Test tự động.
- [x] Chạy thử từng ngày tới Tết trên bản sao DB: 17 xe và 22 xe.
- [x] LD-7: thêm xe vào DB thật (2026-12-25, id 33–37).
- [x] Cập nhật tài liệu liên quan.
- [x] Chủ dự án tự test, rồi mới commit (2026-12-25).

---

## 5. Kết quả kiểm chứng

### 5.1. Cách đo

- Chạy job đêm từng ngày từ 25/12/2026 tới 12/02/2027 (50 đêm) trên **bản sao** DB thật, đồng hồ của app được dời ngày. Mọi vòng dự báo đều được duyệt.
- Khách ảo như nhau ở mọi kịch bản. Đợt 28/01–05/02 có 6.307 khách.
- Đây là khách **mô phỏng**, nên các số dưới dùng để so các phương án với nhau, không phải để dự đoán ngoài đời.

### 5.2. Chở được bao nhiêu khách

| Kịch bản | 28/01–05/02 | Lượt tăng cường 28/01–05/02 | Quay lại 08–14/02 | Ngày thường 01–20/01 |
|---|---|---|---|---|
| Lịch 7 ngày, 17 xe (trước đợt này) | 5.177 (82%) | 71 | không đo | không đo |
| Lịch 45 ngày, 17 xe, chưa có LD-11 | 4.914 (78%) | 47 | 4.016 (83%) | 93% |
| Lịch 45 ngày, 17 xe | 5.023 (80%) | 51 | 3.745 (77%) | 95% |
| **Lịch 45 ngày, 22 xe** | **5.396 (86%)** | **84** | **4.160 (86%)** | **95%** |

Tỉ lệ của 28/01–05/02 tính trên 6.307 khách; hai cột sau tính trên số khách đã đặt hoặc bị từ chối. Đêm cuối là 12/02, nên vé của 13–14/02 còn đang bán.

**Đọc bảng này thế nào:**

- **Lịch dài có giá của nó.** Cùng 17 xe, lịch 45 ngày chở ít khách Tết hơn lịch 7 ngày. Xe đã được giao chuyến cho cả những ngày sau, nên khi cần tăng cường máy ít chỗ xoay hơn: 51 lượt thay vì 71.
- **Vì vậy LD-1 và LD-7 đi với nhau.** Có thêm 5 xe thì vượt lịch cũ. Đừng nói riêng "lịch 45 ngày chở được nhiều khách hơn".
- **Cái được của lịch dài là bán vé sớm:** khách mua được vé về quê trước 45 ngày, và Admin thấy ngày thiếu xe trước hơn một tháng.
- **Vẫn còn từ chối 911 khách** trước Tết với 22 xe, đều là chiều rời TP.HCM. Lý do ở mục 5.2.1.

#### 5.2.1. Vì sao 911 khách bị từ chối

*(Dựng lại 2026-12-25 từ nhật ký MySQL của lần chạy 22 xe; tổng khớp: 5.396 người có chỗ, 911 người bị từ chối. Bản đầu của sổ ghi "xe chạy về rỗng, xe bảo trì sát Tết" — không phải lý do chính.)*

| Ngày | Khách rời TP.HCM | Lượt tăng cường chiều đi | Bị từ chối |
|---|---|---|---|
| 28–30/01 | 1.074 | 15 | 17 |
| 31/01 | 439 | 4 | 53 |
| 01/02 | 636 | 9 | 67 |
| 02/02 | 713 | 8 | 118 |
| 03/02 | 786 | 6 | 218 |
| **04/02** | **771** | **0** | **438** |
| 05/02 | 171 | 0 | 0 |

1. **Dự báo đoán sai ngày 04/02.** Mô hình chỉ biết "còn mấy ngày tới mùng 1", không biết lịch nghỉ từng năm (hướng phát triển đã ghi ở `forecast_decisions.md`). Các năm trước, 2 ngày trước mùng 1 đã vắng; năm 2027 đó lại là ngày nghỉ đầu tiên. Dự báo cho khoảng 150 khách (xem ngày 14/01, ở một lần chạy thử trước đó), bộ mô phỏng cho 771, nên không có lượt tăng cường nào.
2. **Job 10 giây thấy khung đầy nhưng không gán được xe:** 39 lần thấy, 0 lần gán được (17 xe: 60 lần, 0 lần). Nó tìm xe cho **một lượt đi**, mà xe đang đứng ở Miền Đông nào cũng có chuyến kế tiếp đi từ Miền Đông, nên luật vị trí loại hết. Lần chạy thử không phân công tay các chuyến đó; ngoài đời Admin phân công tay được, vì với người thì luật vị trí chỉ nhắc, không chặn. *(Đã sửa bằng LD-12, cùng ngày; các số ở mục 5.2 đo **trước** bản sửa này.)*
3. **Thiếu xe đúng chỗ, đúng giờ.** Tính nhanh cho sáu khung 03–04/02, xe đứng ở Miền Đông: tuyến Đà Lạt không có xe 40 chỗ nào đi–về kịp chuyến kế; tuyến Cần Thơ có xe kịp giờ nhưng đều chạm mốc km bảo trì.

Khách mô phỏng bị từ chối thì bỏ đi, không đổi sang giờ hay ngày khác, nên con số này nghiêng về phía xấu.

### 5.3. Đúng luật và khớp nhau

- Phép kiểm SQL viết riêng, không dùng code của app, trên mọi chuyến từ 25/12 tới hết lịch, ở cả ba lần chạy 45 ngày: **0 vi phạm**. Gồm: trùng xe, trùng người, xe và người đứng đúng bến, chuyến chạm ngày bảo trì, quá 8 giờ lái một ngày, vé quá ghế, ghế quá sức chứa, vé lệch dòng đặt vé, km giữa hai lần bảo trì (lớn nhất 4.480, mốc 4.500).
- 50/50 đêm không bước nào lỗi.
- Màn Đề xuất và What-if ra cùng số: 239 khung đông, còn thiếu 158 chuyến thêm (22 xe, ngày 12/02).
- Bán vé quầy trong lúc job đang xếp lịch đêm đầu: 3 lần, đều được, dưới 0,2 giây mỗi lần.

### 5.4. Thời gian chạy

| Việc | Thời gian |
|---|---|
| Đêm đầu, lấp 45 ngày | 6–9 phút (lần chạy thử 6 phút; bản sao ngày 25/12 gần 9 phút; DB thật khoảng 7 phút) |
| Các đêm sau | từ nửa phút, tới khoảng 3 phút khi sát Tết (nhiều chuyến và vé hơn) |
| Màn Đề xuất | khoảng 6 giây |
| Màn Dự báo | khoảng 3 giây |
| Danh sách chuyến | dưới 1 giây |

Các trang khác vẫn dùng được trong lúc job chạy. Riêng nút "Chạy ngay" thì trang đứng chờ tới khi job xong.

### 5.5. Test tự động

Toàn bộ: **465 ca, 0 lỗi, 1 bỏ qua** (ca tổng duyệt nhiều đêm, chỉ chạy khi yêu cầu). Sau LD-12: **480 ca, 0 lỗi, 1 bỏ qua**. Sau LD-13, LD-14: **507 ca, 0 lỗi, 1 bỏ qua**; 30 chỗ cố ý làm sai trong mã đều làm ít nhất một ca đỏ.

### 5.6. Job 10 giây trước và sau LD-12

Bản sao DB thật ngày 25/12/2026, job đêm tắt. Bán vé quầy tới 95% ghế cho 53 khung của 29–31/12 (mọi khung chưa có chuyến tăng cường), rồi chờ job.

| | Trước | Sau |
|---|---|---|
| Vòng có đủ xe và tài xế | 0 | **11** |
| Khung đầy được thêm ghế | 0 / 53 | **19 / 53** (11 khung có chuyến thêm, 8 khung chiều ngược được lượt đi kèm phục vụ) |
| Chuyến chờ Admin phân công tay | 53 | 34 |

- **Vì sao chưa phải 53/53:** 53 khung cùng đầy trong ba ngày là tình huống nặng nhất, và mỗi vòng giữ một xe. 10 vòng là Miền Đông – Vũng Tàu (mỗi lượt 2 giờ), 1 vòng là Miền Đông – Cần Thơ.
- **Đà Lạt không có vòng nào:** mỗi lượt 6 giờ, tài xế lái tối đa 8 giờ một ngày, nên lượt về phải sang hôm sau. Không xe nào trống lâu như vậy.
- **Bán đầy từng khung một** (như lúc demo), 6 khung trên ba cặp tuyến: 5 khung có xe, sau 9–13 giây; khung không có xe là Đà Lạt.
- **Sát Tết thì giúp ít**, vì xe đã kín lịch. Mô phỏng tới Tết (mục 5.2) chưa chạy lại với LD-12.
- **Thời gian:** cả lượt quét 53 khung dưới 20 giây. Không có khung nào mới thì job không nạp lịch, nên không chậm thêm.
- **Đúng luật:** phép kiểm SQL riêng trên bản sao, 0 vi phạm ở mọi vòng mới: trùng xe, trùng người, sai bến, ngày bảo trì, quá 8 giờ lái, ghế khác sức chứa.
- **Màn khác không đổi:** chín trang (Đề xuất, What-if, Kế hoạch cặp tuyến, Dự báo, Bảng điều khiển…) giống hệt từng chữ giữa mã cũ và mã mới trên cùng dữ liệu.

### 5.7. Ngày nghỉ trước và sau LD-13

**(a) Lịch đã xếp sẵn: bấm "Chia lại ngày nghỉ"** (bản sao DB thật ngày 25/12/2026)

| Tháng 1/2027 | Trước | Sau |
|---|---|---|
| Người dưới 2 ngày nghỉ | 24 / 33 (đều 0 ngày) | **0** |
| Chuyến đổi người | | 62 / 918 |
| Chuyến đổi xe, giờ, giá, vé, trạng thái | | 0 |

Chạy khoảng 16–22 giây. Bấm lần nữa thì không đổi gì.

**(b) Xếp mới từ đầu:** xóa lịch từ 29/12 trên bản sao, để job đêm xếp lại 45 ngày bằng mã cũ và mã mới.

| | Mã cũ | Mã mới |
|---|---|---|
| Chuyến thường lệ đủ xe, đủ người | 774 / 774 | 774 / 774 |
| Ngày nghỉ tháng 1/2027 | 24 người 0 ngày, 9 người 18–31 ngày | mỗi người **7–10 ngày** (hai người hết hạn bằng không chạy) |
| Vòng tăng cường theo dự báo | 65–66 | **54–56** |
| Thời gian lấp cả 45 ngày | khoảng 9 phút | khoảng 11 phút |

- **Cái giá: ít hơn khoảng 10 vòng tăng cường.** Trước đây 9 người gần như không có việc, nên lúc nào cũng có người dự bị. Một vòng Đà Lạt cần tài xế rảnh liền khoảng 30 giờ (chiều hôm trước lên, tối hôm sau về). Khi việc được chia đều, ngày nghỉ nằm rải rác: số người rảnh liền như vậy ở bến nhà giảm từ 4,7 xuống 1,5 người mỗi ngày trong tháng 1. Muốn có lại các vòng đó thì cần thêm tài xế, không phải bắt người khác làm cả tháng.
- **Lịch đã xếp sẵn không mất vòng nào:** nút ở (a) không đụng chuyến tăng cường.
- **Mỗi đêm bình thường** chỉ xếp thêm một ngày, nên chậm thêm vài giây (cổng lưu hỏi thêm ca làm trong tháng của từng người).
- **Đúng luật:** phép kiểm SQL riêng ở mọi lần xếp, 0 vi phạm (trùng giờ, sai bến, quá 8 giờ lái, ngày bảo trì).
- **Chưa đo lại:** mô phỏng tới Tết ở mục 5.2 chạy trước LD-12 và LD-13.

### 5.8. What-if trước và sau LD-14

Bản sao DB thật ngày 25/12/2026: 24 xe `READY`, 33 tài xế, năng lực 68,9 chuyến một ngày. Lịch đã có trung bình 20,4 chuyến một ngày, ít nhất 18, nhiều nhất 31 (khớp với câu SQL viết riêng). Cần 160 chuyến thêm.

| Kịch bản | Trước: phủ được | Sau: phủ được |
|---|---|---|
| Hiện trạng | 160 / 160 | 160 / 160 |
| Bớt 12 xe | 160 | 160 |
| Bớt 14 xe | 160 | 145 |
| Bớt 16 xe | 160 | 119 |
| Bớt 18 xe | 160 | 29 |
| Bớt 20 xe (còn 4 xe, 13,1 chuyến một ngày) | **160, "Đủ năng lực"** | **0, thiếu xe** |
| Bớt 20 tài xế | 160 | 123 |
| Bớt 25 tài xế | 160 | 0 |

- **Hiện trạng không đổi** vì đội xe thật còn dư nhiều tính theo ngày: 68,9 − 20,4 = 48,5 chuyến.
- **160 / 160 không có nghĩa là xếp được cả 160.** Cùng lúc đó màn Đề xuất chỉ tìm được xe và tài xế thật cho 38 chuyến. What-if đếm theo ngày nên không thấy xe đang ở bến khác hay bận đúng giờ đó, và mỗi chuyến thêm chỉ tính một lượt. Dùng What-if để so các phương án thêm bớt xe, dùng màn Đề xuất để biết xếp được hay không.

---

## 6. Lịch sử

- **2026-12-25:** mở sổ, ghi LD-1…LD-9. Làm code, phát sinh LD-10 và LD-11, chạy thử tới Tết, thêm 5 xe. Chủ dự án test trên DB thật, rồi commit và push. Sửa lại lý do 911 khách bị từ chối (mục 5.2.1) và thời gian đêm đầu (mục 5.4).
- **2026-12-25 (tối):** rà soát trước báo cáo; chủ dự án duyệt thứ tự sửa. Làm **LD-12** (lỗi #48), đo lại ở mục 5.6. Commit `79f44fe`.
- **2026-12-26 (đêm):** làm **LD-13** (lỗi #49) và **LD-14** (lỗi #50), đo ở mục 5.7 và 5.8. Commit `50a712e`, `d7bad76`.
