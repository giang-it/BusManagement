# Quyết định thiết kế lại Demand Forecast (chốt 2026-10-21)

> **File này là nguồn chuẩn cho các quyết định của đợt thiết kế lại.** Đọc trước khi làm bất kỳ bước nào.
> - Tiến độ từng bước và nhật ký phiên: [`forecast_progress.md`](forecast_progress.md).
> - Lý do, số đo và lịch sử thảo luận: [`forecast_discussion.md`](forecast_discussion.md). Mục 11–12 là phần dẫn thẳng tới các quyết định này.
>
> **Cách duyệt.** Ngày 2026-10-21, Claude đưa bảng 7 điểm (mục 1) cho chủ dự án chốt. Trong cùng phiên, chủ dự án hỏi và được giải thích hai chỗ: G1' + EM, K=0 có phải hồi quy Poisson không, và quy tắc "ít nhất 2 lần". Sau đó chủ dự án trả lời: *"oke, tôi hiểu rồi. tôi duyệt."*
>
> **Phạm vi của chữ "duyệt".** Chỉ những điểm ở mục 1 được duyệt:
> - QĐ-1…QĐ-7: vòng đầu;
> - QĐ-8, QĐ-9: chốt cùng ngày, khi thảo luận GĐ1. Chủ dự án nói *"oke. tôi chọn các ý kiến bạn đề xuất"*, và yêu cầu giá trị cột bằng tiếng Anh.
> - QĐ-10…QĐ-13: chốt cùng ngày, khi thảo luận GĐ2. Chủ dự án nói *"oke. tôi duyệt tất cả"*.
>
> Những dòng ở mục 4 còn ghi "chưa chốt" sẽ được quyết khi thảo luận giai đoạn tương ứng.
>
> **Sửa file này** chỉ khi chủ dự án duyệt thay đổi. Mỗi thay đổi ghi vào mục 6; không xóa im lặng dòng cũ.

---

## 1. Các quyết định

| # | Chủ đề | Quyết định |
|---|---|---|
| QĐ-1 | Thuật toán | **G1' + EM, K=0**: hồi quy Poisson theo lịch, có phạt ridge, học gộp nhiều chuỗi, có EM khôi phục nhu cầu bị chặn trần. Viết tay bằng Java, không thêm thư viện |
| QĐ-2 | Đơn vị dự báo | **B1**: nhu cầu của khung giờ (số khách theo tuyến × giờ khởi hành × ngày), thay cho tỉ lệ lấp đầy từng chuyến |
| QĐ-3 | Lễ và mùa | **C2**: hệ thống tự học từ dữ liệu, không có hệ số nhập tay. Hệ số lễ **luôn được dùng nhưng co về ×1 bằng ridge (λ = 2)**: ít dữ liệu thì kéo mạnh, nhiều dữ liệu thì kéo nhẹ. Đây là quy tắc (b), chốt 2026-10-22, thay quy tắc "ít nhất 2 lần" |
| QĐ-4 | Chiều tuyến | **Thêm thuộc tính "chiều" cho `Route`**. Đây là đổi schema |
| QĐ-5 | Tầm dự báo | **7 ngày** cho thẻ Recommendation và What-if; **đến 35 ngày** chỉ để xem trước. *(Sửa 2026-12-25: 45 và 90 ngày — LD-2, LD-3)* |
| QĐ-6 | Non-Goal §4 | **Chỉ sửa chữ**: "moving average / linear regression" → "mô hình thống kê (hồi quy Poisson theo lịch) viết bằng Java". Vẫn không có mô hình ML, không thêm thư viện |
| QĐ-7 | Dữ liệu | **Viết lại bộ sinh, rồi xóa và sinh lại dữ liệu lịch sử** trong DB thật. Phải backup trước |
| QĐ-8 | Hướng dòng khách dịp lễ (chi tiết của QĐ-4) | Trường `Route.holidayFlow`, kiểu enum `HolidayFlow { LEAVING_HUB, TOWARD_HUB }`. Để trống nghĩa là không theo chiều. Admin chọn, không bắt buộc. **Chỉ gán khi biết chắc chiều đông; không chắc thì để trống** |
| QĐ-9 | Lịch ngày lễ | 5 dịp theo Điều 112 Bộ luật Lao động 2019, neo vào ngày lễ theo luật hoặc âm lịch. Lưu trong một lớp Java dùng chung, kèm bảng ngày âm lịch tra sẵn có ghi nguồn (2023–2032) |
| QĐ-10 | Bộ sinh dữ liệu mới | Từ 01/01/2023, tất định theo ngày; nhu cầu theo xe chuẩn; kỳ nghỉ sinh theo quy tắc; mỗi xe/tài xế 1 chuyến/ngày, bằng lái còn hạn; chuyến thêm chỉ trong số xe rảnh; bão là đóng tuyến; xuất nhu cầu thật ra CSV khi bật tham số |
| QĐ-11 | Chạy thử và tổng duyệt GĐ3 | Bản sao riêng `busmanagement_gd2`; hai script xoá dữ liệu cũ và trừ km ở cả hai cột odometer |
| QĐ-12 | Màn danh sách chuyến | Chuyến chưa kết thúc luôn hiện; chuyến đã kết thúc chỉ trong 7/30/90 ngày (mặc định 30) |
| QĐ-13 | Đo lại bằng Python | Đo lại K, quy tắc "ít nhất 2 lần", λ, EM, cửa sổ lễ, chiều tuyến (kể cả trên dữ liệu Hồng Kông) trên dữ liệu mới |
| QĐ-14 | Cách làm GĐ3 | Sửa bộ sinh để né xe/người của chuyến có sẵn (lỗi #33); sao lưu và khôi phục thử; tổng duyệt lại trên bản sao; làm ngay; xuất nhu cầu thật; sửa tài liệu; giữ bản sao tới hết GĐ5 |
| QĐ-15 | Lõi toán Java (GĐ4) | `SlotDemandModel` và `ArrowSolver`, package-private trong `service`, chưa nối vào app; giải hệ theo khối "mũi tên"; bước E cộng phần đuôi nhị thức âm; phải khớp bản Python đã đo trên dữ liệu thật đóng băng (tới một phần triệu); mục tiêu ≤ 2 giây mỗi lần khớp |
| QĐ-16 | `ForecastService` mới (GĐ5) | Nhu cầu khung từ chuyến `COMPLETED`; khớp lõi GĐ4 và nhớ kết quả trong bộ nhớ; dự báo số khách 7 ngày (thẻ) và 35 ngày (xem trước); cầu nối `predictedOccupancy` cho Recommendation, What-if tới GĐ6 (bỏ ở GĐ6); số chuyến cần = max(1; ⌈nhu cầu ÷ (0,9 × ghế xe chuẩn)⌉) (mẫu số đổi thành số ghế ở QĐ-18, 2026-11-16); tự chấm điểm trên số vé thật bằng min(dự báo; số ghế), so với SN4 sạch |
| QĐ-17 | Recommendation và What-if theo nhu cầu (GĐ6) | Mỗi chuyến thêm một thẻ; chuyến thêm chở **khách tràn kỳ vọng** rơi vào ghế của nó (phân phối nhị thức âm của mô hình); giữ chỗ xe + tài xế giữa các thẻ, xét theo lãi kỳ vọng giảm dần; chuyến lỗ vẫn có thẻ, gắn nhãn; What-if nhân hệ số vào số khách, đếm theo chuyến thêm, có dòng "chỉ chạy chuyến có lãi"; bỏ cầu nối `predictedOccupancy` |

Thứ tự thực hiện (mục 3) đi kèm các quyết định này.

---

## 2. Chi tiết từng quyết định

### QĐ-1. Thuật toán: G1' + EM, K=0

**Là gì.** Bản tham chiếu là code Python của bước 0: `forecast_research/step0/methods.py:378-468` (hàm `slot_glm_task`), lõi IRLS ở `methods.py:126` (hàm `poisson_irls`).
- Với mỗi chuỗi (tuyến × giờ khởi hành) và mỗi ngày:
  ```
  log(nhu cầu kỳ vọng) = mức của chuỗi
                       + hệ số thứ trong tuần (riêng từng chuỗi)
                       + xu hướng gấp khúc (mỗi 182 ngày một khúc)
                       + hiệu ứng (dịp lễ, ngày lệch so với lễ), gộp theo chiều tuyến, kéo về ×1 bằng ridge (λ = 2; QĐ-3)
                       + phần lệch lễ riêng của chuỗi, kéo về mức chung bằng ridge (λ = 2)
  ```
- Mọi chuỗi khớp chung một lần bằng IRLS, trên số đếm đã chia cho trung bình của chuỗi.
- **K = 0**: không có thành phần sin/cos theo năm.
- **Lúc dự báo:**
  - xu hướng giữ nguyên ở giá trị tại ngày dự báo, không kéo ra tương lai;
  - nhân thêm hệ số chỉnh mức = Σ thực tế / Σ mô hình trên 28 ngày gần nhất không có lễ.
- **EM**, 5 vòng (chủ dự án chốt ngày 2026-10-22, ý 2 của M-15; ban đầu là 15 vòng):
  - Một khung bán hết vé chỉ cho biết "nhu cầu ≥ số ghế".
  - Bước E thay số đó bằng E[nhu cầu | nhu cầu ≥ số ghế], tính theo phân phối nhị thức âm.
  - Bước M khớp lại mô hình Poisson.
  - Đây là EM dạng thực dụng, không phải EM chính xác (`forecast_discussion.md` §12.7).

**Cài đặt.**
- Viết tay bằng Java 17 (`pom.xml:30`), không thêm thư viện. **Đã viết ở GĐ4 (QĐ-15):** `service/SlotDemandModel` và `service/ArrowSolver`, khớp bản Python tới 10⁻⁸. Smile có Poisson GLM, nhưng bản đó cần Java 21 (§11).
- Python chỉ dùng để nghiên cứu và đối chứng, nằm ngoài app.

**Vì sao chọn** (§12.3–12.6):
- **Dữ liệu mô phỏng có chặn trần:** tốt nhất ở cả 3 seed. Thắng app hiện tại 3,7–4,2 điểm WAPE; thắng Prophet, G2 và LightGBM 1,2–2,8 điểm.
- **Dữ liệu thật (Hồng Kông):** nhóm hai. Thắng seasonal naive, Holt-Winters và LR; ngang Prophet; thua LightGBM.
- **Giải thích được:** hệ số đọc thẳng ra thành bảng, ví dụ "Tết D−3, chiều về ×1,9".

**Phải kiểm lại ở bước 1, trên dữ liệu sinh mới với seed mới:**
- K = 0 được chọn *sau khi* xem kết quả (§12.5).
- λ = 2 và 15 vòng EM chưa tinh chỉnh (§12.7).
- **Đã kiểm ở GĐ2** (`forecast_discussion.md` §13): K = 0 và λ = 2 giữ nguyên. 5 vòng EM cho kết quả như 15 vòng nên chốt 5 vòng; số lần khớp giảm từ 16 xuống 6.

**Hệ quả đã biết.**
- Tính toán nặng: bản Python mất 10–25 giây cho mỗi lần khớp. Bản Java (GĐ4) chỉ mất khoảng 0,2–0,6 giây nhờ giải theo khối.
- Dự báo được 3 màn gọi: màn Dự báo gọi `buildForecastPage()` (`ForecastController.java:47`); `RecommendationService.java:134` và `WhatIfSimulationService.java:159` gọi `buildForecast()`.
- Vì vậy phải nhớ kết quả. Cách làm đã chốt ở QĐ-16 (G5-4): nhớ trong bộ nhớ, khớp lại khi lịch sử đổi; phần tự chấm điểm chỉ màn Dự báo trả.

### QĐ-2. Đơn vị: nhu cầu của khung giờ (B1)

**Là gì.** Dự báo số khách *muốn* đi theo tuyến × giờ khởi hành × ngày, thay cho tỉ lệ lấp đầy của từng chuyến.

**Vì sao** (§11, §12.4):
- Tỉ lệ lấp đầy bị kẹp ở 100%, nên không thấy được nhu cầu vượt quá một xe. Ở thí nghiệm mô phỏng, app hiện tại có recall cờ tăng cường 0,09 và bỏ lại 18,4% khách dịp Tết.
- Chỉ đơn vị nhu cầu mới trả lời được câu "cần mấy chuyến".
- Doanh thu chuyến tăng cường đúng ra là phần khách tràn. Tới GĐ5 code còn tính bằng tỉ lệ × sức chứa; GĐ6 (QĐ-17) đổi sang khách tràn kỳ vọng (`ForecastService.extraTripPassengers`).
- Đã chọn C2 thì bắt buộc phải B1: Tết làm nhu cầu gấp đôi cũng chỉ hiện ra là 100%.

**Hệ quả.**
- **Đảo ngược Developer Note** ở roadmap §9: *"Why Demand Forecast predicts the occupancy RATE and not `ticketsSold`"* (câu chốt *"Do not 'improve' this into a ticket-count forecast"*).
  - Lập luận chính của note đó: ngưỡng 0,90 (`Trip.needsReinforcement()`) phải là định nghĩa **duy nhất** của "chuyến nóng".
  - **Bước 3 phải trả lời lập luận này**, không được tạo thêm ngưỡng thứ hai (M-4).
  - Note được giữ nguyên tới khi bước 2–3 xong, vì nó vẫn đúng với code hiện tại.
- Số vé ghi trong DB = min(nhu cầu, số ghế), nên bắt buộc phải có EM (QĐ-1).
- Phải viết lại bộ sinh cùng lúc (QĐ-7). Nếu không, dự báo trên dữ liệu hiện tại sẽ tệ hơn (§0.2).

### QĐ-3. Lễ và mùa: tự học từ dữ liệu (C2), hệ số lễ co về ×1 (quy tắc (b), chốt 2026-10-22)

**Là gì.**
- Mô hình tự học **độ lớn** hiệu ứng lễ. Không ai nhập hệ số, tức không làm C1 hay C3.
- **Lịch ngày lễ** (ngày nào là Tết, 30/4, 2/9…) vẫn là đầu vào biết trước. Chi tiết lịch đã chốt ở QĐ-9.
- Hệ số tính cho từng cặp (dịp lễ, ngày lệch so với lễ), ví dụ "Tết D−3". Mỗi hệ số gồm phần gộp theo chiều tuyến cộng phần lệch riêng của tuyến (QĐ-1).

**Quy tắc (b): co hệ số lễ về ×1.** Chủ dự án chốt ngày 2026-10-22 (M-15 ý 1, *"oke tôi chọn (b), ghi lại đi"*). Quy tắc này thay quy tắc (a) "ít nhất 2 lần".
- Mọi hệ số (dịp lễ, ngày lệch) **luôn được học và dùng**, kể cả dịp mới thấy 1 lần. Không đếm số lần, không bỏ dữ liệu nào.
- Phần gộp theo chiều tuyến bị ridge kéo về ×1 (tức 0 trên thang log), với **λ = 2**. Đây đúng là con số đã dùng để kéo phần lệch riêng của chuỗi về mức chung (QĐ-1), nên cả hai phần dùng chung một cơ chế. λ không được chỉnh riêng cho phần này.
- **Mức kéo tự thay đổi, không có công tắc:**
  - phạt ridge có độ mạnh cố định, còn sức của dữ liệu tăng theo số quan sát;
  - dịp mới thấy 1 lần thì bị kéo mạnh; dịp đã thấy nhiều lần thì gần như giữ nguyên số đo.
  - Ví dụ minh họa (không phải số đo): dữ liệu cho ×2,5 thì 1 lần → khoảng ×2,2; 3 lần → khoảng ×2,4; 10 lần → gần ×2,5.
- **Cơ sở** (`forecast_discussion.md` §13.2, §13.3, §13.7):
  - **Lịch sử ngắn:** (b) tốt hơn (a) gần như ở mọi chỗ. (a) hỏng nặng hai lần: Tết trên dữ liệu mô phỏng (+6,2 điểm) và ngày thường trên dữ liệu Hồng Kông (+3,3).
  - **Lịch sử đủ dài, như app thật:** (a) không đổi gì. (b) tốt hơn ở lễ nhỏ 0,65–0,83 điểm trên cả hai bộ dữ liệu, ở Tết Hồng Kông 0,68 điểm; ngày thường không đổi.
  - Chỗ (b) kém hơn: Tết trên dữ liệu mô phỏng, +0,15 đến +0,30 điểm.
- **Điều phải nói thật:** (b) được nghĩ ra **sau khi** thấy (a) thất bại trên dữ liệu mô phỏng, giống K = 0 ở bước 0. Bù lại, λ không chỉnh riêng, và (b) thắng trên hai bộ dữ liệu độc lập.
- **Câu nói khi bảo vệ:** "Dịp lễ nào càng ít dữ liệu thì hệ số càng được kéo về ×1; càng nhiều dữ liệu thì càng tin số đo."
- **Tác động trong đồ án:** dữ liệu có ít nhất 3 năm, nên khi app chạy, cái kéo luôn bật nhưng nhẹ. Nó tạo khác biệt lớn nhất ở các mốc backtest đầu tiên (ví dụ Tết 2024 trên dữ liệu mô phỏng) và ở tình huống "triển khai thật mà dữ liệu còn ít".
- Đóng M-6, vì không còn phải đếm số lần.

**Quy tắc cũ (a) "ít nhất 2 lần", đã thay ngày 2026-10-22.**
- Nội dung: dịp mới thấy 0 hoặc 1 lần thì coi là ngày thường (×1), cả lúc học lẫn lúc dự báo; từ 2 lần trở lên thì dùng hệ số.
- Được chọn ngày 2026-10-21 dựa trên dữ liệu thật Hồng Kông: ở Tết 2025, G1', K=0 kém SN4 sạch 2,7 điểm (§12.3).
- Bị thay vì ở GĐ2 nó cho kết quả trái ngược giữa hai bộ dữ liệu (§13).

**Ràng buộc kéo theo:** dùng toàn bộ lịch sử làm dữ liệu học. **Không được cắt ngắn dữ liệu học để chạy nhanh hơn**: càng ít lần lễ thì hệ số càng bị kéo về ×1.

### QĐ-4. Thuộc tính chiều tuyến

**Là gì.** Thêm vào `Route` một thuộc tính cho biết chiều tuyến, ví dụ đi tỉnh / về thành phố. Hiện `Route` không có trường nào như vậy (`domain/Route.java`). Đây là **đổi schema**.

**Vì sao** (§12.4):
- Ở ngày thường, thuộc tính này gần như không đổi gì.
- Ở Tết, nó giảm WAPE 3,8 điểm (Tết 2026) và 5,8 điểm (Tết 2025).
- Trong bảng lên kế hoạch Tết, khách bị bỏ lại là 2,7% so với 4,7% khi không có thuộc tính.

**Chi tiết** (tên trường, kiểu và giá trị, có bắt buộc hay không, nhãn cho các tuyến đang có): **đã chốt ở QĐ-8**.

### QĐ-5. Tầm dự báo

- **7 ngày** cho thẻ Recommendation và What-if, giống hiện tại.
- **Đến 35 ngày** chỉ để xem trước trên màn hình dự báo.
- *(Sửa 2026-12-25, chủ dự án duyệt: thẻ, What-if, Kế hoạch cặp tuyến và vòng dự báo nhìn **45 ngày**, xem trước **90 ngày** — LD-2, LD-3 trong `long_schedule_decisions.md`. Tự chấm điểm vẫn ở tầm 1–7 ngày, khối "Tết vừa qua" vẫn 35 ngày.)*
- **Cơ sở** (§12.6, bảng theo tầm của `report.py`): sai số của G1', K=0 tăng ít khi nhìn xa.
  - Dữ liệu thật (A): từ 10,40 (ngày 1–7) lên 12,28 (ngày 29–35).
  - Dữ liệu mô phỏng (B): từ 22,32 lên 22,48 (bảng này tính cả ngày bão).

### QĐ-6. Non-Goal §4

- Câu cũ: *"Demand Forecast uses simple statistical methods (moving average / linear regression) written in plain Java — no new ML dependency."*
- Sửa thành: mô hình thống kê (hồi quy Poisson theo lịch) viết bằng Java. **Vẫn** không có mô hình ML hay deep learning, **vẫn** không thêm thư viện.
- Đã sửa trong `THESIS_ROADMAP.md` §4 ngày 2026-10-21, kèm ghi chú rằng code vẫn dùng mô hình cũ cho tới khi bước 2 xong.
- LightGBM và Prophet chỉ dùng làm đối chứng bằng Python khi bảo vệ, không đưa vào app.

### QĐ-7. Dữ liệu: bộ sinh mới, xóa và sinh lại

**Là gì.** Viết lại bộ sinh `config/HistoricalDataBackfill.java`, rồi xóa và sinh lại dữ liệu lịch sử trong DB thật.

**Yêu cầu với bộ sinh mới** (§11, §12.2):
- Sinh **nhu cầu** trước, rồi cắt theo số ghế: vé bán = min(nhu cầu, số ghế).
- Có **ít nhất 3 năm** và có Tết, để có 2 lần Tết trước lần Tết dùng kiểm tra.
- **Cố ý khác cấu trúc mô hình**, để tránh bẫy "dữ liệu tự chứng minh" (§4.4):
  - lễ neo theo kỳ nghỉ chính thức, còn mô hình chỉ biết ngày lễ;
  - độ lớn hiệu ứng thay đổi theo năm;
  - mùa có dạng "bướu";
  - mức nhu cầu trôi và nhảy bậc;
  - nhiễu nhị thức âm, có ngày bão.
  - Bản tham khảo: `forecast_research/step0/synth_generator.py`.
- **Không lặp lỗi "xu hướng reset sau mỗi lần chạy bổ sung"** của bộ sinh hiện tại (số dòng dưới đây là của bản trước GĐ2):
  - `HistoricalDataBackfill.java:187` lấy mốc là `today − BACKFILL_DAYS` mỗi lần chạy;
  - `:374` tính xu hướng từ `dayIndex` theo mốc đó;
  - xem `forecast_discussion.md` §2.

**Điều kiện thực hiện:**
- Phải backup DB trước.
- Chủ dự án xác nhận lần cuối **ngay trước** thao tác xóa. Ngày 2026-10-21 chỉ duyệt về nguyên tắc.

**Chưa chốt:** độ lớn các hiệu ứng, số năm cụ thể, phạm vi xóa, cách giữ dữ liệu không do bộ sinh tạo ra (M-8).

### QĐ-8. Hướng dòng khách dịp lễ trên `Route` (chốt 2026-10-21 khi thảo luận GĐ1; đóng M-2)

**Là gì.**
- Thêm trường `Route.holidayFlow`, kiểu enum `HolidayFlow`, lưu bằng `@Enumerated(EnumType.STRING)` vào cột `holiday_flow`. Cột **cho phép null**.
- **Giá trị lưu trong DB là tên hằng tiếng Anh**, theo quy ước chung của mọi enum trong dự án (`IncidentType`, `BusStatus`, `TripStatus`). Chữ tiếng Việt chỉ xuất hiện trên giao diện.

| Giá trị trong DB | Nhãn trên giao diện | Nghĩa |
|---|---|---|
| `LEAVING_HUB` | Rời TP lớn | Tuyến chở khách rời một trung tâm tập trung lao động (Hà Nội, TP.HCM) |
| `TOWARD_HUB` | Về TP lớn | Tuyến chở khách về một trung tâm như vậy |
| `NULL` | Không theo chiều | Hai đầu tuyến cùng cỡ, hoặc tuyến chưa được phân loại |

- Trên form tuyến, ô này tên là "Hướng dòng khách dịp lễ", **không bắt buộc**, có một dòng giải thích.
- **"TP lớn" là phán đoán nghiệp vụ của Admin**, dựa trên nơi tập trung người lao động. Không suy ra từ cấp hành chính: Hải Phòng, Cần Thơ và Huế cũng là thành phố trực thuộc trung ương.

**Cách chọn nhãn** (bổ sung 2026-10-21, chủ dự án chốt):
- **Nhãn thật ra hỏi: tuyến đông vào đầu hay cuối dịp lễ?**
  - "Rời TP lớn" là tuyến đông ở **đầu** dịp lễ, khi người ta rời nơi làm việc để về quê hoặc đi chơi.
  - "Về TP lớn" là tuyến đông ở **cuối** dịp lễ, khi người ta quay lại.
  - Với tuyến giữa hai TP lớn (ví dụ Hà Nội ↔ TP.HCM), chọn theo dòng khách chính nếu biết.
- **Quy tắc: chỉ gán nhãn khi biết chắc chiều đông. Không chắc thì để trống.** Lý do: **nhãn đúng tốt hơn để trống, để trống tốt hơn nhãn sai.**
  - Nhãn quyết định tuyến học chung hệ số lễ với nhóm nào. Hệ số lễ của một tuyến gồm phần chung của nhóm, cộng phần lệch riêng của tuyến (bị kéo về 0).
  - **Nhãn đúng:** tuyến mượn được hình dạng lễ của các tuyến cùng kiểu, nên dự báo tốt ngay cả khi lịch sử riêng còn ít. Các tuyến cùng nhóm cũng có thêm dữ liệu.
  - **Nhãn sai:** tuyến bị kéo về hình dạng ngược, và còn làm nhiễu hệ số chung của cả nhóm.
  - **Để trống:** tuyến học chung với nhóm "Không theo chiều". Mất một ít độ chính xác, nhưng ít hơn đoán sai.
- **Phạm vi ảnh hưởng.**
  - Nhãn chỉ tác động tới những ngày nằm trong cửa sổ lễ, khoảng 67 ngày/năm với cửa sổ hiện tại. Ngày thường không đổi, vì hệ số thứ trong tuần và mức nhu cầu là riêng của từng tuyến.
  - Nhãn quan trọng nhất ở những năm đầu và với tuyến ít dữ liệu. Khi tuyến đã có riêng 2–3 lần Tết, phần lệch riêng sửa lại được phần lớn sai lệch.
  - Mức độ chưa được đo cho trường hợp một tuyến gán sai. Bước 0 mới đo trường hợp nặng nhất (gộp mọi tuyến làm một nhóm): sai số dịp Tết tăng 3,8–5,8 điểm, trên dữ liệu mô phỏng.
- Không đặt tên `direction`, vì trong ngành xe khách "chiều đi / chiều về" thường chỉ lượt đi và lượt về của cùng một tuyến.
- Trường này **chỉ dùng cho dự báo**. Không đụng phân công, validation hay giá vé.

**Dùng thế nào.**
- Mô hình gộp hệ số lễ theo 3 nhóm: `LEAVING_HUB`, `TOWARD_HUB`, và một nhóm chung cho mọi tuyến để trống (giống nhóm "cross" ở bước 0).
- Bộ sinh mới (GĐ2) **đọc nhãn từ `Route`**, không giữ bảng riêng như script Python.
  - Hệ quả: nếu nhãn sai, dữ liệu mô phỏng vẫn "khớp", vì nó được sinh theo chính nhãn đó.
  - Với dữ liệu thật, nhãn sai sẽ làm dự báo kém đi.
- Đổi nhãn có hiệu lực ngay ở lần tính dự báo kế tiếp, vì mô hình khớp lại từ đầu. Không cần chuyển đổi dữ liệu.

**Ràng buộc khi cài.**
- `RouteService.updateRoute()` chép từng field một (`RouteService.java:135-137`). Phải thêm field mới vào đó, kèm test; nếu không, mỗi lần sửa tuyến giá trị sẽ mất im lặng (cùng kiểu lỗi #16).
- Cột cho phép null, để `ddl-auto=update` thêm cột an toàn vào bảng đã có dữ liệu. Tiền lệ: `Trip.createdAt`, `Route.suitableBusType`.
- `DataInitializer` (profile `demo`) gán nhãn cho các tuyến mẫu.

**Nhãn cho 8 tuyến hiện có.** Chủ dự án tự gán qua form thật.

| # | Tuyến | Nhãn | Vì sao |
|---|---|---|---|
| 1 | Mỹ Đình → Niệm Nghĩa | `LEAVING_HUB` | Khách rời Hà Nội |
| 2 | Miền Đông → Đà Lạt | `LEAVING_HUB` | Khách rời TP.HCM |
| 3 | Đà Nẵng → Huế | để trống | Hai đầu cùng cỡ; bước 0 cũng xếp là "cross" |
| 4 | Niệm Nghĩa → Mỹ Đình | `TOWARD_HUB` | Chiều ngược của tuyến 1 |
| 5 | Cần Thơ → Miền Đông | `TOWARD_HUB` | Khách về TP.HCM |
| 6 | Mỹ Đình → Miền Đông (30h) | để trống | Hai đầu đều là TP lớn. Nhãn "Về TP lớn" (đông sau Tết khi người lao động quay lại TP.HCM) có lý nhưng chưa chắc, nên **để trống theo quy tắc trên** (chủ dự án chốt 2026-10-21). Tuyến có 1 chuyến, 0 chuyến hoàn thành, nên nhãn chưa ảnh hưởng gì |
| 8 | Mỹ Đình → Cần Thơ (50h) | `LEAVING_HUB` | Tuyến > 8h chưa có lịch sử, nên nhãn chưa ảnh hưởng gì |
| 9 | A → d | để trống | Dữ liệu thử |

**Đã cài ở GĐ1 (2026-10-21):** enum `domain/HolidayFlow`, trường `Route.holidayFlow`, chép trong `RouteService.updateRoute()`, ô chọn trên form tuyến, cột trên danh sách tuyến, nhãn cho tuyến mẫu trong `DataInitializer`, test `RouteServiceHolidayFlowTest`. Nhãn cho 8 tuyến trên DB thật do chủ dự án tự gán qua form. Đã gán ngày 2026-10-21; kiểm bằng `SELECT`, khớp đúng bảng dưới đây.

**Phải kiểm thêm ở GĐ2.** Lợi ích của nhãn chiều mới chỉ được đo trên bộ sinh do Claude viết (thí nghiệm B), tức là có nguy cơ rơi vào bẫy "dữ liệu tự chứng minh". Ở GĐ2 cần chạy thêm biến thể "không có chiều" trên dữ liệu thật Hồng Kông, vốn có sẵn hai chiều Arrival/Departure.

### QĐ-9. Lịch ngày lễ (chốt 2026-10-21 khi thảo luận GĐ1; đóng M-1)

- **Những dịp nào.** 5 dịp theo Điều 112 Bộ luật Lao động 2019:
  - Tết Dương lịch (1/1);
  - Tết Âm lịch (mùng 1);
  - Giỗ Tổ Hùng Vương (10/3 âm lịch);
  - 30/4 và 1/5, gộp thành một dịp;
  - Quốc khánh (2/9).

  Không thêm Trung thu hay Noel: chưa có căn cứ rằng các dịp này làm tăng khách xe khách, mà lại tốn thêm hệ số.
- **Mốc neo.** Neo vào chính ngày lễ theo luật hoặc âm lịch, không neo vào kỳ nghỉ chính thức (vốn đổi theo từng năm).
  - Bước 0 đã kiểm đúng tình huống này: bộ sinh neo theo kỳ nghỉ, mô hình chỉ biết ngày lễ.
  - Neo theo kỳ nghỉ chính thức để lại làm hướng phát triển: cần nhập lại mỗi năm, và phải tra nguồn cho các năm cũ.
- **Lưu ở đâu.** Một lớp Java dùng chung cho bộ sinh (GĐ2) và bộ dự báo (GĐ5). Không đổi schema, không thêm màn hình.
  - Các lễ dương lịch: tính theo quy tắc ngày cố định.
  - Tết Âm lịch và Giỗ Tổ: lấy từ bảng ngày tra sẵn, **nguồn ghi rõ trong code**.
    - Lịch phủ trọn 01/01/2023 → 31/12/2032. Ngoài phạm vi thì từ chối trả lời (ném lỗi), không trả "ngày thường".
    - Bảng có thêm hai năm biên 2022 và 2033, chỉ để một ngày sát đầu hoặc cuối phạm vi vẫn biết được cửa sổ của năm bên cạnh. (Lúc chốt ghi là "bảng 2023–2032"; khi cài thì thấy cần hai năm biên để phạm vi 2023–2032 đúng tuyệt đối.)
    - Đối chiếu ngày 2026-10-21 với hai nguồn, đủ 24 ngày, khớp hoàn toàn:
      1. thuật toán âm lịch Việt Nam của Hồ Ngọc Đức, tính theo GMT+7, cài lại độc lập ở `forecast_research/holiday_calendar_check.py`;
      2. công cụ lịch âm của Báo Hà Tĩnh (`baohatinh.vn/cong-cu/lich-am/{dd-MM-yyyy}`).
  - Màn dự báo **cảnh báo** khi phải dự báo cho ngày nằm ngoài phạm vi bảng.
  - **Đã cài ở GĐ1 (2026-10-21):** `domain/Holiday` (5 dịp và cửa sổ), `domain/HolidayCalendar` (`covers`, `anchorOf`, `holidaysOn`), test `HolidayCalendarTest`.
- **Vì sao không cho Admin cấu hình.** Ngày lễ là sự thật khách quan, như thứ trong tuần. Nó không phải tham số nghiệp vụ như `CostParameters` (Hidden Cost #5).
- **Không chọn:**
  - tự viết thuật toán đổi lịch âm: dễ sai, khó bảo vệ;
  - bảng trong DB + màn hình Admin: thêm entity và màn hình, mà Admin vẫn phải tự tra ngày Tết;
  - thư viện ICU4J: thêm dependency, và lịch âm Trung Quốc có năm lệch lịch Việt Nam một ngày do múi giờ. Ví dụ nằm ngay trong phạm vi lịch: Tết 2030 theo Trung Quốc (GMT+8) là 03/02, theo Việt Nam (GMT+7) là 02/02.
- **Cửa sổ quanh mỗi dịp.** Tạm dùng số của bước 0 (`step0/run_synth.py:35-41`). Chốt ở GĐ2 bằng số đo.
- **Sự kiện chỉ xảy ra một lần** (ví dụ đại lễ 30/4/2025) không đưa vào lịch. Dù có đưa vào cũng không giúp gì: sự kiện không lặp lại nên không ngày nào trong tương lai dùng tới hệ số đó, và chỉ có 1 lần dữ liệu nên hệ số bị kéo mạnh về ×1 (QĐ-3). Đây là giới hạn cần nói rõ khi bảo vệ.

### QĐ-10. Bộ sinh dữ liệu mới (chốt 2026-10-21 khi thảo luận GĐ2, G2-1…G2-6; đóng M-7, M-8, M-13)

> **Thay một phần bởi QĐ-21** (`route_pairs_decisions.md`; cài ở CT3 ngày 2026-11-17, chưa chạy trên DB thật):
> - bộ sinh nhận danh sách tuyến `backfill.route-ids` (3 cặp quanh Miền Đông), không còn lấy mọi tuyến ≤ 8h;
> - hai chiều của một cặp chung mức tuyến, độ trôi, nhảy bậc, độ lớn lễ; khách dư đợt về = r × đợt đi;
> - **bỏ bất biến "mỗi xe, mỗi tài xế tối đa 1 chuyến/ngày"**: xe và tài xế chạy vòng, có vị trí, nghỉ ≥ 1 giờ / 30 phút, tài xế ≤ 8 giờ mỗi ngày lịch; chuyến tăng cường "về ngay".
>
> Phần còn lại dưới đây (khoảng thời gian, xe chuẩn, hình dạng, bão, hủy 6%, nhu cầu thật) vẫn giữ.

Chủ dự án duyệt toàn bộ đề xuất GĐ2: *"oke. tôi duyệt tất cả"*.

- **Khoảng thời gian (G2-1).** Từ **01/01/2023** tới hôm qua, tức có 4 lần Tết (2023–2026).
  - Mọi con số tất định theo từng ngày: seed trộn theo (tuyến, ngày, khung), mức trôi tính từ mốc cố định. Vì vậy chạy bổ sung nối tiếp liền mạch, và lỗi răng cưa #31 mất từ gốc.
  - Chạy lại thì bỏ qua cả ngày đã có. Bộ sinh **từ chối** chạy khi DB còn dữ liệu của bộ sinh cũ, nhận ra vì ngày 01/01/2023 trống.
  - Không lùi về 2020: COVID, bẫy "dữ liệu tự chứng minh", dữ liệu cũ kém liên quan (thảo luận ngày 2026-10-21).
- **Mức nhu cầu (G2-2).** Tính theo **xe chuẩn** của tuyến (`Route.suitableBusType`).
  - Mức tải ngày thường: 0,72 / 0,58 / 0,77 số ghế ở các khung 06 / 12 / 18 giờ (trung bình 5 tuyến của bước 0), nhân hệ số riêng của tuyến 0,9–1,1.
  - Trên bản sao sinh lại, mức tải trung bình cả năm (tính cả dịp lễ) là 0,73–0,82 số ghế xe chuẩn.
- **Hình dạng (G2-3).** Giữ cấu trúc bộ sinh của bước 0, tổng quát hoá từ "theo id tuyến" sang "theo `Route.holidayFlow`".
  - Gồm: thứ trong tuần theo hướng, khung giờ, mùa dạng bướu, tăng 4%/năm kèm bước ngẫu nhiên, nhảy bậc, nhiễu nhị thức âm (size 40), Tết khoảng ×3.
  - **Kỳ nghỉ chính thức sinh theo quy tắc có dao động**, không phải lịch nghỉ thật:
    - Tết nghỉ từ 2–4 ngày trước mùng 1, dài 7–9 ngày;
    - các dịp khác là ngày nghỉ theo luật, lùi hoặc nới thêm 0–1 ngày, và kéo sang cuối tuần nếu bắt đầu đúng thứ Hai hoặc kết thúc đúng thứ Sáu.
  - **Mọi độ lớn là giả định.**
- **Nhà xe quá khứ (G2-4, đóng M-13).** Mỗi khung một chuyến thường.
  - Xe ưu tiên đúng loại của tuyến, thiếu thì loại khác (giống thứ tự của AI phân công, #26).
  - **Mỗi xe và mỗi tài xế tối đa 1 chuyến/ngày; tuyến ≤ 8h; bằng lái còn hạn vào ngày chạy** (`Driver.isLicenseValid`, đóng gốc lỗi #32).
  - Chuyến tăng cường theo kinh nghiệm quanh các kỳ nghỉ (chép từ bước 0), **chỉ trong số xe và tài xế còn rảnh**: 20 − 15 = 5 xe/ngày.
    - Ưu tiên khung có nhu cầu kỳ vọng cao nhất; dùng xe lớn nhất còn rảnh.
    - Khởi hành sau chuyến gốc 30/40/50 phút, nên vẫn cùng khung giờ; `isExtraTrip = true`, trỏ về chuyến gốc.
  - Vé lấp chuyến thường trước, phần tràn sang chuyến thêm.
- **Bão và hủy chuyến (G2-5, đóng M-7).** Bão là **đóng tuyến cả ngày**: mọi chuyến của tuyến hôm đó `CANCELLED`.
  - Mỗi tuyến mỗi năm có tối đa một đợt, dài 1–3 ngày, xác suất 0,8, phần lớn rơi vào tháng 7–11.
  - Thêm **6%** khung bị hủy ngẫu nhiên, như Phase 5.
  - Khung bị hủy giữ số vé đã bán trước khi hủy, và không có chuyến thêm.
  - Bộ dự báo vốn chỉ học từ chuyến `COMPLETED`, nên ngày bão tự rơi khỏi dữ liệu học, không cần cơ chế mới.
- **Nhu cầu thật (G2-6).** Tham số `-Dbackfill.truth-csv=<đường dẫn>` ghi nhu cầu thật của từng khung ra CSV. File chỉ phục vụ nghiên cứu; không ghi vào DB.
- **Đã cài ở GĐ2 (2026-10-21):**
  - `config/HistorySimulation` (mô phỏng) và `config/HistoricalDataBackfill` (xếp xe, ghi DB) viết lại.
  - `TripRepository.findDepartureTimesByRouteIdsBetween` thay `existsByRouteIdAndDepartureTime`.
  - Test: `HistorySimulationTest` (7), `HistoricalDataBackfillPlanTest` (6, kiểm đủ 1.389 ngày), `HistoricalDataBackfillGenerateTest` (5, chạy trên DB test).
  - **Kết quả trên bản sao:**
    - 20.835 khung, 21.177 chuyến (342 chuyến tăng cường, 1.360 chuyến bị hủy);
    - **21,0% khung bán hết vé**, 5,1% nhu cầu không được phục vụ;
    - **0** vi phạm bất biến;
    - DB và nhu cầu thật mà bộ sinh lên kế hoạch khớp ở **19.475/19.475** khung có chuyến chạy.
- **Bổ sung ở GĐ3 (2026-10-22, G3-1, lỗi #33).** Chuyến **có sẵn** trong DB — Admin tự tạo, hay chuyến thật về sau — giữ xe, tài xế, phụ xe và tài xế phụ của nó trong mọi ngày lịch mà nó chạm tới; hôm đó bộ sinh không xếp thêm chuyến cho họ.
  - "Có sẵn" là mọi trạng thái trừ `CANCELLED`, kể cả `COMPLETED`: với lịch sử, chuyến đã chạy là đã dùng xe. Vì vậy không dùng luật "bận" của `isBusBusy` (chỉ cho chuyến tương lai).
  - Chuyến dạng bộ sinh không bị tính, để lần chạy bổ sung ra đúng như một lần chạy liền.
  - Cài bằng `TripRepository.findResourceUseBetween` (một truy vấn scalar) và tham số `Occupied` của `planDay()`. Thêm 4 test; `mvnw test` 170/170.
  - Trước khi sửa, bản sao có 12 cặp chuyến chạy cùng lúc dùng chung xe hoặc người với chuyến của chủ dự án (4 cặp cùng xe). Sau khi sửa: **0**.

### QĐ-11. Chạy trên bản sao riêng, tổng duyệt GĐ3 (chốt 2026-10-21, G2-7)

- GĐ2 chạy trên bản sao riêng **`busmanagement_gd2`**, không dùng `busmanagement_test`, vì `mvnw test` xoá sạch schema đó.
- **Lần chạy trên bản sao chính là buổi tổng duyệt GĐ3**, bằng hai script trong `forecast_research/`:
  1. `gd3_check_old_history.sql`: chỉ đọc. Kiểm số chuyến cũ, ngày tạo, tham chiếu, odometer, và số km sẽ trừ.
  2. `gd3_delete_old_history.sql`: chạy trong một transaction. Trừ km của các chuyến `COMPLETED` cũ khỏi **cả hai** cột odometer, rồi xoá cứng chúng.
- **Tập bị xoá** được nhận theo hình dạng của bộ sinh cũ **và** ngày tạo thuộc 6 lần chạy bộ sinh cũ: đúng **2.206** chuyến. 19 chuyến của chủ dự án không đụng tới.
- **Kết quả tổng duyệt trên bản sao:**
  - 2.225 → 19 chuyến;
  - tổng odometer giảm đúng **337.860 km**;
  - tổng km kể từ lần bảo dưỡng cuối giữ nguyên **18.355**;
  - sau đó bộ sinh mới chạy khoảng 1 phút.
- **Ở GĐ3 trên DB thật:** backup, rồi chủ dự án xác nhận lần cuối, rồi chạy hai script, rồi chạy bộ sinh. **Đã chạy ngày 2026-10-22** theo QĐ-14; kết quả giống hệt lần tổng duyệt.

### QĐ-12. Màn danh sách chuyến có cửa sổ ngày (chốt 2026-10-21, G2-8)

- Màn `/admin/trip-management/trips` hiện **mọi chuyến chưa kết thúc**, bất kể ngày, cộng **chuyến đã kết thúc khởi hành trong N ngày gần nhất**.
  - "Đã kết thúc" suy từ FSM (`canTransition`): hiện là `COMPLETED` và `CANCELLED`.
  - N chọn được 7 / 30 / 90 ngày, mặc định 30. Không có lựa chọn "tất cả".
- Bộ lọc trạng thái giữ cùng cửa sổ. Mới nhất lên đầu.
- **Lý do:** trang cũ nạp toàn bộ chuyến. Hôm nay đã là 8,4 MB; với khoảng 21 nghìn chuyến sẽ lên khoảng 80 MB.
- **Đã cài ở GĐ2 (2026-10-21):**
  - `TripService.getTripsForList` và `TripRepository.findForTripList`; xoá `findAllWithDetails` vì không còn ai dùng.
  - Controller, template, và test `TripServiceTripListTest` (5).
  - Trên bản sao sinh lại: trang mặc định **1,76 MB** (462 chuyến), lọc COMPLETED trong 90 ngày ra 4,7 MB.
- Đây là một thay đổi riêng của Phase 1 (quản lý chuyến), làm trước GĐ3 theo đề xuất G2-8.

### QĐ-13. Đo lại bằng Python trên dữ liệu mới (chốt 2026-10-21, G2-9)

- **Đo lại các lựa chọn của bước 0** trên dữ liệu do bộ sinh mới ghi vào bản sao, chấm theo nhu cầu thật, mỗi lần đổi một yếu tố quanh mô hình đã chọn:
  - K = 0 so với K = 3;
  - quy tắc "ít nhất 2 lần", cả ba biến thể a/b/c;
  - λ (0,5 / 2 / 8);
  - số vòng EM (0 / 5 / 15);
  - cửa sổ lễ (hẹp / hiện tại / rộng);
  - có hay không thuộc tính chiều tuyến.
- **Thêm biến thể "không có chiều" trên dữ liệu thật Hồng Kông** (việc QĐ-8 để lại).
- **Script:** `forecast_research/gd2/` (`build_dataset.py`, `run_gd2.py`, `report_gd2.py`, `hk_direction.py`).
- **Kết quả:** `forecast_discussion.md` §13. Thay đổi nào so với QĐ-1, QĐ-3 hay QĐ-9 mà kết quả gợi ý đều **phải được chủ dự án duyệt**, không tự áp.
- **Đã chạy ngày 2026-10-21.** Tóm tắt:
  - mô hình chính thắng SN4 sạch và app hiện tại khoảng 2,6–2,9 điểm, thắng 14–16 điểm ở Tết 2025, 2026;
  - **K = 0, λ = 2 và EM được xác nhận**;
  - quy tắc (a) cho kết quả trái ngược giữa dữ liệu thật và dữ liệu mô phỏng, **quy tắc (b) tốt hơn trên cả hai**;
  - 5 vòng EM cho kết quả như 15 vòng;
  - chiều tuyến có ích nhưng nhỏ: 0,2–1 điểm ở Tết;
  - cửa sổ hẹp nhỉnh hơn 0,3 điểm, chỉ trên dữ liệu mô phỏng.
- Hai đề xuất đổi quyết định (**M-15**), chủ dự án đã chốt cả hai ngày 2026-10-22: EM 5 vòng (vào QĐ-1) và quy tắc (b) (vào QĐ-3). Số đo bổ sung cho quy tắc (b) ở §13.7.

### QĐ-14. Thay dữ liệu trên DB thật — cách làm GĐ3 (chốt 2026-10-22, G3-1…G3-7)

Chủ dự án duyệt cả bảy đề xuất (*"oke. tôi chốt và hãy bắt đầu làm đi từ G3-1 đến G3-7"*).

| # | Quyết định |
|---|---|
| G3-1 | Sửa bộ sinh **trước** GĐ3: chuyến có sẵn giữ xe và người của nó (lỗi #33). Chi tiết ở QĐ-10, mục "Bổ sung ở GĐ3" |
| G3-2 | **Sao lưu** bằng `mysqldump` ra `E:\Y4 S2\PRETHESIS\ProjectBackup\db\`, ngoài git, giữ tới khi bảo vệ xong. **Khôi phục thử** file đó vào một bản sao `busmanagement_gd2` mới và so từng bảng với DB thật (số dòng và `CHECKSUM TABLE`) |
| G3-3 | **Tổng duyệt lại** trên bản sao mới đó bằng code đã sửa: phần A, phần B, bộ sinh, rồi script kiểm sau khi sinh `forecast_research/gd3_check_new_history.sql`. Khi chạy trên DB thật, so DB thật với bản sao **từng chuyến** — bộ sinh tất định nên phải giống hệt |
| G3-4 | Làm GĐ3 **ngay**, đúng thứ tự kế hoạch, không dời sau GĐ5 |
| G3-5 | Khi chạy trên DB thật, xuất **file nhu cầu thật** (`-Dbackfill.truth-csv`) để cạnh file sao lưu, không đưa vào git |
| G3-6 | Tài liệu: sửa phần GĐ2 để sót (số dòng trong các bài `docs/study` và câu còn nhắc `findAllWithDetails`, "12 tuần"; `project_report.md` Warn #4) rồi build lại HTML; sau khi chạy: đóng #31, #32, #33 và cập nhật roadmap, QĐ-11, `setup_guide.md` |
| G3-7 | Giữ bản sao `busmanagement_gd2` tới hết GĐ5 làm chỗ thử các thao tác ghi, rồi xoá |

- **Điều kiện trước phần B trên DB thật:** code bản sửa đã commit (dữ liệu sinh ra từ một commit cụ thể); app đang chạy đã tắt; ảnh chụp DB thật vẫn giống lúc sao lưu (nếu khác thì sao lưu lại); **chủ dự án xác nhận lần cuối** ngay trước đó.
- **Quay lại nếu cần:** tạo lại schema `busmanagement` rỗng rồi nạp file sao lưu (`mysql.exe -uroot -p busmanagement < <file sao lưu>`). File không chứa `CREATE DATABASE` hay `USE`, nên nạp vào schema nào là đúng schema đó.
- **Đã làm ngày 2026-10-22 (trước phần B trên DB thật):**
  - G3-1: code, 4 test, 5 lần thử làm hỏng; `mvnw test` 170/170.
  - G3-2: file `busmanagement_2026-10-22_truoc-GD3.sql` (404 KB). Khôi phục vào bản sao mới: cả 11 bảng giống DB thật cả số dòng lẫn checksum.
  - G3-3 trên bản sao: phần A đúng số dự kiến (2.206 chuyến cũ, 2.061 `COMPLETED`, 337.860 km, 0 tham chiếu); phần B 2.225 → 19 chuyến, odometer 356.245 → 18.385 km, km kể từ bảo dưỡng giữ 18.355; bộ sinh chạy 74 giây: **21.192 chuyến** (342 tăng cường, 1.363 hủy), 01/01/2023 → 21/10/2026, 20,9% khung bán hết; script kiểm sau khi sinh: **0 vi phạm** ở mọi mục. Chạy cùng script trên dữ liệu cũ của DB thật thì bắt đúng các lỗi đã biết (69 chuyến của #32, 8 xe + 12 người của #33), nên script không đậu suông.
  - G3-6 phần trước: trong 7 bài học và `Proj_functions_summary.md`, 121 chỗ trích số dòng được ánh xạ lại theo code mới (từng chỗ đã soát với dòng code cũ), 9 chỗ sửa tay; build lại 7 trang HTML.
- **Đã chạy trên DB thật ngày 2026-10-22.**
  - Chủ dự án bảo commit rồi làm DB thật (*"tôi hiểu rồi, bạn commit đi. sau đó bắt đầu làm db thật"*), sau khi đã đọc rằng bước này xoá dữ liệu cũ. Lời đó được coi là xác nhận lần cuối, với điều kiện mọi điều kiện ở trên đều đúng lúc chạy: code đã commit (`09f4a4c`, `71e3486`, `db111c9`), không app nào chạy, DB thật giống hệt lúc sao lưu, phần A giống hệt lần tổng duyệt.
  - Phần A giống từng ký tự lần tổng duyệt. Phần B: 2.225 → 19 chuyến, odometer 356.245 → 18.385 km, km kể từ bảo dưỡng giữ 18.355.
  - Bộ sinh từ commit `09f4a4c`, 92 giây: **21.192 chuyến** (342 tăng cường, 1.363 hủy), 01/01/2023 → 21/10/2026, 20,9% khung bán hết.
  - Phần C: 0 vi phạm ở mọi mục.
  - **So với bản sao tổng duyệt:** cả 21.192 chuyến giống hệt (giờ, tuyến, xe, tài xế, ghế, vé, trạng thái, chuyến gốc của chuyến thêm, giá, giờ đến, ngày mở bán); odometer, mốc bảo dưỡng và trạng thái từng xe giống hệt; file nhu cầu thật giống từng byte. Không có bản ghi mồ côi.
  - `verify`: 17 trang và hai bộ lọc của danh sách chuyến trả 200, log sạch. Danh sách chuyến khớp SQL từng mã chuyến (mặc định 462, 7 ngày 117, 90 ngày 1.370). Màn dự báo cũ: MAPE 22,7% so với baseline 23,90% — trạng thái tạm tới GĐ5.
  - G3-5: file nhu cầu thật `nhu-cau-that_2023-01-01_2026-10-21.csv` để cạnh file sao lưu trong `ProjectBackup\db`.

### QĐ-15. Lõi toán Java của dự báo — cách làm GĐ4 (chốt 2026-10-22, G4-1…G4-8)

Chủ dự án duyệt cả tám đề xuất (*"oke, bạn hãy thực hiện đi, tôi đồng ý hết"*).

| # | Quyết định |
|---|---|
| G4-1 | **Phạm vi:** chỉ lõi toán — dựng các cột theo lịch, hồi quy Poisson có ridge (IRLS), EM, chỉnh mức 28 ngày, dự báo, hệ số lễ. Không đọc DB (M-3), không cache (M-5), không màn hình (M-9): đó là việc của GĐ5 |
| G4-2 | **Vị trí:** code nằm cạnh nơi dùng nó — hai lớp package-private trong `service`: `SlotDemandModel` (mô hình) và `ArrowSolver` (đại số), như `HistorySimulation` nằm cạnh bộ sinh |
| G4-3 | **Vào:** số vé và tổng số ghế của từng khung theo ngày (NaN = không quan sát), nhóm chiều của từng chuỗi, ngày gốc. **Ra:** nhu cầu kỳ vọng theo ngày × chuỗi, hệ số lễ gộp, số liệu chẩn đoán. Cách tính "số vé của khung" từ các chuyến (M-3) để GĐ5 chốt |
| G4-4 | **Giải hệ theo khối "mũi tên"** (bù Schur): mỗi chuỗi một khối riêng; phần lễ gộp của nhóm chiều là cán chung. Chi phí tăng tuyến tính theo số tuyến, kể cả khi mọi tuyến dồn vào một nhóm |
| G4-5 | **Bước E cộng trực tiếp phần ĐUÔI** nhị thức âm từ số ghế trở lên, không lấy 1 − phần dưới. Sửa câu cũ "số ghế ≤ 50": ngưỡng là tổng số ghế của cả khung, kể cả chuyến tăng cường, tới 172 |
| G4-6 | **Chứng minh bằng đối chiếu Python:** lịch sử thật đóng băng thành file test; `forecast_research/gd4/reference.py` chạy đúng `slot_glm` của GĐ2 với cấu hình cuối ở 2 ngày gốc; Java phải khớp mọi dự báo tới một phần triệu, hệ số lễ tới 10⁻⁶ |
| G4-7 | **Tốc độ:** mục tiêu ≤ 2 giây cho một lần khớp đầy đủ; test chặn lỏng 15 giây; chậm hơn mục tiêu thì dừng lại bàn |
| G4-8 | **Test:** bộ giải so với khử Gauss; bước E so với scipy; các tính chất trên dữ liệu dựng tay; đối chiếu Python; tốc độ; thử làm hỏng code |

- **Cấu hình cuối đã được đo chung** (EM 5 vòng cùng quy tắc (b) — ở GĐ2 hai thứ chỉ được đo riêng), trên dữ liệu GĐ2:
  - sai số 22,35% / 22,58% (tầm 1–7 / 15–35 ngày): tốt hơn mô hình chính GĐ2 0,21 / 0,17 điểm, hơn app hiện tại 3,11 / 2,83 điểm;
  - Tết 2024 −2,57, Tết 2025 −0,18, Tết 2026 +0,29; lễ nhỏ −1,11; ngày thường không đổi;
  - tức giống hệt khi đo riêng quy tắc (b): hai thay đổi không ảnh hưởng nhau. Chi tiết ở `forecast_discussion.md` §14.
- **Đã cài ngày 2026-10-22 (commit `c5a830c`):**
  - `service/SlotDemandModel.java`, `service/ArrowSolver.java`. Chưa có nơi nào trong app gọi tới; GĐ5 nối vào `ForecastService`.
  - Dữ liệu test `src/test/resources/forecast/`: `slot_history.csv` (19.487 khung có chuyến hoàn thành, xuất từ DB thật bằng `forecast_research/gd4/export_slot_history.sql`, khớp 19.487/19.487 với file nhu cầu thật của GĐ3) và `routes.csv`; kết quả Python `reference_forecast.csv` (1.050 dự báo), `reference_holiday_effects.csv` (402 hệ số), `reference_nb.csv` (168 giá trị bước E).
  - **Java khớp Python:** 1.050/1.050 dự báo, sai lệch tương đối lớn nhất 9,7·10⁻⁹; 402/402 hệ số lễ; 168/168 giá trị bước E (tới 10⁻⁹).
  - **Tốc độ:** một lần khớp đầy đủ (19.487 quan sát, 4.078 khung bán hết, 18 vòng IRLS cho cả 6 lần khớp) mất 0,22–0,26 giây khi chạy riêng, 0,56 giây khi chạy chung cả bộ test. Python mất 3,5–14 giây.
  - Test: `ArrowSolverTest` (2), `SlotDemandModelTest` (8), `SlotDemandModelReferenceTest` (4). Năm lần thử làm hỏng (tắt ridge phần lễ gộp, 15 vòng EM, xu hướng không đóng băng, bỏ bước bù Schur, cửa sổ chỉnh mức 21 ngày) đều làm đỏ đúng test. `mvnw test` **184/184**, 27 lớp.

### QĐ-16. `ForecastService` mới, cache và màn Dự báo — cách làm GĐ5 (chốt 2026-10-22, G5-1…G5-8; đóng M-3, M-4, M-5, M-9)

Chủ dự án duyệt cả tám đề xuất (*"oke, bạn hãy thực hiện đi, tôi đồng ý hết"*). Số liệu dẫn chứng của vòng thảo luận ở `forecast_discussion.md` §15.

| # | Quyết định |
|---|---|
| G5-1 | **Cầu nối tạm tới GĐ6:** Recommendation và What-if không sửa code. `ForecastPointDto` giữ `predictedOccupancy` = min(1; nhu cầu ÷ số ghế xe chuẩn) và `needsReinforcement` = nhu cầu ÷ số ghế xe chuẩn > 0,90. Ba hệ quả tạm, biết trước: số thẻ Đề xuất đổi theo dự báo mới; doanh thu thẻ vẫn tính "đầy xe × giá vé"; What-if dưới 100% nhu cầu đếm thiếu khung nóng vì tỉ lệ đã bị kẹp 100% trước khi nhân. GĐ6 sửa cả ba |
| G5-2 | **Nhu cầu khung (đóng M-3):** cộng các chuyến `COMPLETED` cùng (tuyến, ngày, giờ khởi hành), kể cả chuyến tăng cường; bán hết khi tổng vé ≥ tổng ghế; khung không có chuyến hoàn thành là *không quan sát được*, không phải 0; trạng thái khác bỏ qua. Dùng lại `TripRepository.findDemandHistoryByStatus`, gom trong Java. Một chuỗi (tuyến, giờ) cần ≥ 28 ngày quan sát. Bỏ dòng ngoài phạm vi lịch lễ hoặc sau hôm nay. Nhóm chiều lấy từ `Route.holidayFlow` |
| G5-3 | **Ngày gốc và tầm:** ngày gốc là ngày cuối có dữ liệu (không quá hôm nay). Dự báo từ ngày mai: 7 ngày cho thẻ (QĐ-5), 35 ngày xem trước *(từ 2026-12-25: 45 và 90, LD-2/LD-3)*. Dữ liệu cũ thì cảnh báo; ngày sau 2032 (hết lịch lễ) thì cắt và cảnh báo |
| G5-4 | **Tính và nhớ (đóng M-5):** mỗi lần gọi vẫn đọc lại lịch sử; đầu vào y hệt lần trước thì dùng lại kết quả đã khớp, khác dù một vé thì khớp lại. Không cron, không bảng mới, không đụng `TripService`. Phần tự chấm điểm tách khỏi `buildForecast()`, nên chỉ màn Dự báo trả chi phí đó |
| G5-5 | **Màn Dự báo (M-9):** thẻ tóm tắt; bảng 7 ngày bằng số khách, kèm xe chuẩn, tô đỏ khi cần tăng cường và ghi số chuyến cần; biểu đồ 35 ngày theo từng chuỗi; bảng hệ số lễ gộp theo chiều; khối tự chấm điểm *(từ 2026-12-25 bảng dài 45 ngày, mỗi lần hiện một tuần; biểu đồ 90 ngày — LD-2/LD-3)*; cảnh báo dữ liệu mô phỏng / dữ liệu cũ / hết lịch lễ |
| G5-6 | **Số chuyến cần (đóng M-4):** max(1; ⌈nhu cầu ÷ (0,9 × số ghế xe chuẩn)⌉). Số này ≥ 2 đúng khi `needsReinforcement`, nên vẫn chỉ một định nghĩa "chuyến nóng" (sự thật 1 của `forecast_progress.md`). **Sửa 2026-11-16 bằng QĐ-18 (`route_pairs_decisions.md`):** mẫu số đổi thành số ghế xe chuẩn. Khung nóng cần max(2, ⌈nhu cầu ÷ ghế⌉) chuyến, nên 40 khách / 22 chỗ ra 2 thay vì 3; định nghĩa "nóng ⇔ ≥ 2 chuyến" giữ nguyên. Xe chuẩn = `Route.suitableBusType`; tuyến chưa có loại xe thì lấy sức chứa trung bình của đội xe, như What-if |
| G5-7 | **Tự chấm điểm (M-9):** 8 mốc cách nhau 7 ngày trong 8 tuần cuối, tầm 1–7 ngày, so với SN4 sạch. Thước đo chính: WAPE của min(dự báo; số ghế đã chạy) so với số vé thật, trên mọi khung. Kèm hai thước đo quyết định: khung bán hết được báo trước, và cờ tăng cường (bắt được / báo đúng). **Không** so nhu cầu dự báo với số vé (phạt mô hình đúng lúc nó đúng), **không** chỉ chấm khung chưa bán hết (chọn mẫu theo kết quả). Thêm khối "Tết vừa qua": học tới Chủ nhật gần nhất cách Tết ít nhất 3 tuần, dự báo 35 ngày |
| G5-8 | **Kiểm chứng và tài liệu:** test mới; đối chiếu số trên màn với `reference_forecast.csv`; chạy app chỉ đọc trên DB thật; cập nhật tài liệu mô tả code ngay ở GĐ5 (phần viết lại lớn vẫn ở GĐ7) |

- **Đã cài ngày 2026-10-22 (commit `b6dced9`):**
  - `service/ForecastService.java` viết lại:
    - gom khung từ `findDemandHistoryByStatus(COMPLETED)`, chọn chuỗi ≥ 28 ngày, khớp `SlotDemandModel` và nhớ kết quả;
    - dự báo 7 và 35 ngày từ ngày mai; cầu nối `predictedOccupancy` / `needsReinforcement`; số chuyến cần; hệ số lễ;
    - tự chấm điểm trong `buildForecastPage()`;
    - inject thêm `BusRepository`, để lấy sức chứa trung bình đội xe cho tuyến chưa có loại xe.
  - Đổi trường của 4 DTO; `ForecastController` gọi `buildForecastPage()`; làm lại `admin/demand-forecast.html` (Chart.js 4.4.1).
  - Không đổi: `RecommendationService`, `WhatIfSimulationService`, `TripRepository`, `SlotDemandModel`.
  - **Test:**
    - `ForecastServiceRulesTest` (8), `ForecastServiceReferenceTest` (4), `ForecastServiceTest` (8, đi qua DB test).
    - File đối chiếu mới `src/test/resources/forecast/reference_backtest.csv`, tạo bằng `forecast_research/gd5/backtest_reference.py`.
    - 11 lần thử làm hỏng đều làm đỏ đúng test. Lần đầu, "tính số chuyến tách khỏi cờ" không làm đỏ test nào, nên đã thêm các giá trị sát ngưỡng (xe 13, 21, 26, 37, 42… chỗ): ở đó hai phép chia làm tròn khác nhau.
    - `mvnw test` **204/204**, 30 lớp.
  - **Chạy app trên DB thật (chỉ đọc):**
    - màn Dự báo 200: lần đầu 3,6–7,3 giây tùy lần đo (gồm 9 lần khớp để tự chấm điểm), lần sau 0,16–0,6 giây (màn ghi "dùng lại kết quả");
    - 510 số của biểu đồ khớp Python (ngày gốc 21/10/2026) tới 9,7·10⁻⁹; khối Tết khớp tới 2,4·10⁻¹³; cả 12 con số tự chấm hiển thị đúng;
    - 41 ô cần tăng cường trên màn Dự báo = 41 thẻ Đề xuất = 41 khung đông của What-if;
    - Đề xuất mất 5,0–6,7 giây với 41 thẻ (trước GĐ5: 14 thẻ, 2,45 giây). What-if ở 70% nhu cầu báo 0 khung đông, trong khi tính theo đơn vị nhu cầu là 2 — hạn chế tạm của cầu nối, GĐ6 sửa;
    - 18 trang trả 200, log sạch; DB thật giữ nguyên (11 bảng, số dòng và `CHECKSUM TABLE`).
- **Cầu nối G5-1 đã bỏ ở GĐ6** (QĐ-17, G6-6): `ForecastPointDto` không còn `predictedOccupancy`.

### QĐ-17. Recommendation và What-if theo đơn vị nhu cầu — cách làm GĐ6 (chốt 2026-10-23, G6-1…G6-7; đóng M-14)

Vòng thảo luận GĐ6 mở ngày 2026-10-22. Chủ dự án nhờ giải thích lại từng điểm kèm ví dụ và ưu nhược, rồi duyệt cả bảy đề xuất (*"oke, bạn hãy thực hiện đi, tôi đồng ý hết"*). Số liệu của vòng thảo luận ở `forecast_discussion.md` §16.

| # | Quyết định |
|---|---|
| G6-1 | **Một chuyến thêm chở khách tràn kỳ vọng (phương án C).** Gọi EO(c) = E[(nhu cầu − c)⁺]: số khách kỳ vọng không có chỗ khi khung chỉ có c ghế, với nhu cầu theo phân phối nhị thức âm quanh dự báo, cùng tham số size mà bước E cuối của lần khớp đã dùng. Chuyến thêm thứ k chở EO(ghế trước nó) − EO(ghế trước nó + ghế của nó); ghế trước nó = xe chuẩn + các chuyến thêm trước nó trong khung. Ghế của một chuyến = sức chứa xe được chọn; chưa chọn được xe thì tính bằng xe chuẩn. Doanh thu = số khách đó × giá vé lịch sử của khung. Không chọn: A — giữ cầu nối "tỉ lệ × sức chứa", coi mọi chuyến thêm là đầy xe (tuần 23–29/10/2026: 41/41 có lãi, +134,8 triệu); B — nhu cầu − số ghế, đơn giản nhưng khung 90–100% luôn ra 0 khách |
| G6-2 | **Mỗi chuyến thêm một thẻ (C),** ghi "chuyến thêm k/(N − 1)", mỗi thẻ có doanh thu biên của riêng nó. Không chọn: A — mỗi khung một chuyến (bỏ sót chuyến thứ hai đáng chạy dịp Tết); B — một thẻ gồm N − 1 chuyến (che mất chuyến thứ hai lỗ) |
| G6-3 | **Giữ chỗ tạm giữa các thẻ (B; đóng M-14):** thẻ đủ điều kiện thì xe + tài xế của nó được thêm vào `AvailabilityContext` như một chuyến `PENDING_APPROVAL` — trạng thái của chuyến tăng cường mới tạo — nên các luật sẵn có của `TripService` coi xe, tài xế đó là bận và cộng giờ lái. `TripService` không đổi một dòng. Bỏ cảnh báo "trùng khung". Cổng kiểm tra cuối chạy SQL nên không thấy chuyến giữ chỗ; việc tránh trùng là của bước chọn. Không chọn: A — giữ thẻ độc lập kèm cảnh báo (41 thẻ của tuần 23–29/10 dùng chung 2 xe và 1 tài xế) |
| G6-4 | **Mọi chuyến thêm đều có thẻ, xét và xếp theo lãi kỳ vọng (C).** Thứ tự xét (và giữ chỗ): lãi kỳ vọng với xe chuẩn, giảm dần, vì lúc đó chưa chọn xe. Thứ tự hiển thị: lợi nhuận với xe được chọn, giảm dần. Thẻ lỗ gắn nhãn "lỗ dự kiến"; phần tóm tắt ghi "X chuyến có lãi · Y chuyến lỗ dự kiến". Ngưỡng 90% vẫn là định nghĩa duy nhất của "cần tăng cường"; chạy hay không do Admin quyết. Nhãn trạng thái `RECOMMENDED` đổi thành "Đủ điều kiện" để không đọc thành "hệ thống khuyên chạy chuyến lỗ". Không chọn: B — chỉ chọn xe cho chuyến có lãi (nhanh hơn, nhưng là chính sách mới: hệ thống tự quyết "không chạy") |
| G6-5 | **What-if theo nhu cầu (A):** hệ số nhân thẳng vào số khách, không kẹp; số chuyến thêm cần = Σ(số chuyến cần − 1), tính bằng chính `ForecastService.tripsNeeded` — bỏ hằng 0,90 khai báo lại trong `WhatIfSimulationService`; độ phủ vẫn đối chiếu theo ngày bằng `coverableSlots`, mỗi chuyến thêm một phần tử; tiền theo G6-1 với xe chuẩn; trong mỗi ngày, kế hoạch phủ được lấy chuyến có lãi cao trước (cùng thứ tự màn Đề xuất); thêm dòng "nếu chỉ chạy chuyến có lãi". Không chọn: B — chỉ sửa lỗi kẹp (vẫn lệch màn Đề xuất); C — như A nhưng không có dòng chuyến có lãi |
| G6-6 | **Bỏ cầu nối `predictedOccupancy`** khỏi `ForecastPointDto`; ba test GĐ5 đang kiểm nó đổi sang `demandRatio` |
| G6-7 | **Kiểm chứng và tài liệu ngay ở GĐ6:** test mới (giữ chỗ, chuyến thêm thứ k, doanh thu biên, thứ tự, hết xe, hạn 8 giờ lái, hàm khách tràn so với scipy); đối chiếu từng thẻ trên màn với Python; chạy app chỉ đọc trên DB thật; viết phần tài liệu What-if còn thiếu; dời số dòng trong các bài học |

- **Giới hạn biết trước, giữ nguyên từ Phase 7/8:** lịch chạy thường lệ của những ngày tới chưa có trong DB, nên xe và tài xế của chuyến chính không bị trừ. Trang Đề xuất chậm theo số thẻ (mỗi thẻ chọn xe, tài xế và qua cổng SQL): tuần thường khoảng 5–7 giây, tuần Tết ước 8–10 giây.
- **Đã cài ngày 2026-10-23 (commit `81b94af`):**
  - `SlotDemandModel.expectedOverflow` (khách tràn kỳ vọng, cùng hằng đẳng thức với bước E); `ForecastService.extraTripPassengers`; `ForecastPointDto` bỏ `predictedOccupancy`.
  - `AvailabilityContext.reserve()` (chỉ thêm dữ liệu); `TripService` không đổi.
  - `RecommendationService` viết lại phần dựng thẻ: lập danh sách chuyến thêm, xét theo lãi kỳ vọng, giữ chỗ, hiển thị theo lợi nhuận; `RecommendationCardDto`, `RecommendationViewDto` (bỏ `sharedSlotContention`, thêm số khung đông và số thẻ lãi/lỗ); `recommendation.html` (bỏ cảnh báo trùng khung, thêm tóm tắt lãi/lỗ, nhãn "chuyến thêm k/N" và "lỗ dự kiến", trạng thái "Đủ điều kiện").
  - `WhatIfSimulationService` đếm theo chuyến thêm, tiền theo khách tràn, kế hoạch phủ được lấy chuyến có lãi trước; bỏ hằng 0,90; `WhatIfOutcomeDto` thêm số chuyến thêm cần và dòng chuyến có lãi; `what-if.html`.
  - **Test:** mới `RecommendationServiceTest` (6) và `WhatIfSimulationServiceTest` (3); thêm vào `ForecastServiceRulesTest` (2), `SlotDemandModelReferenceTest` (1, so với `reference_overflow.csv` do `forecast_research/gd6/overflow_reference.py` tạo bằng scipy), `TripServiceAvailabilityContextTest` (1); `ForecastServiceTest` đổi ba chỗ kiểm cầu nối sang `demandRatio`. 15 lần thử làm hỏng (1 đối chứng + 14 lỗi cài cố ý) đều đúng test đỏ. `mvnw test` **217/217**, 32 lớp.
  - **Chạy app trên DB thật (chỉ đọc), chân trời 24–30/10/2026:** 41 thẻ, 4 có lãi · 37 lỗ dự kiến, cả tuần −19.113.706đ (chỉ chạy chuyến có lãi +1.750.444đ); mọi thẻ khớp Python tới từng đồng; 41 thẻ dùng 5 xe và 9 tài xế, 0 trùng xe, 0 trùng tài xế, không ai quá 8 giờ lái (trước GĐ6: 2 xe, 1 tài xế). What-if khớp phép tính độc lập ở 70/100/130/150% (70%: 2 chuyến thêm thay cho 0). Đề xuất 4,9–6,0 giây, What-if 0,2–0,3 giây. 17 trang 200, log sạch; DB thật giữ nguyên (11 bảng, số dòng và `CHECKSUM TABLE`).

---

## 3. Thứ tự thực hiện

Theo `forecast_discussion.md` §11, duyệt cùng 7 quyết định. **Mỗi bước phải có kế hoạch chi tiết được chủ dự án duyệt trước khi viết code.**

| Bước | Nội dung |
|---|---|
| 0 | Nghiên cứu bằng Python, ngoài app. **XONG 2026-10-20** |
| 1 | Bộ sinh mới; backup; xóa và sinh lại dữ liệu; kiểm lại K=0 và quy tắc "ít nhất 2 lần" trên dữ liệu mới |
| 2 | `ForecastService` bằng Java (Poisson + ridge + EM) và unit test |
| 3 | Recommendation và What-if chuyển sang đơn vị nhu cầu: số chuyến cần, doanh thu từ phần khách tràn |
| 4 | Cập nhật tài liệu |

Từ 2026-10-21, bước 1–4 được chia thành 7 giai đoạn GĐ1–GĐ7. Xem `forecast_progress.md` mục 2–3.

Các nguyên tắc kiến trúc ở roadmap §3 vẫn giữ nguyên:
- Demand Forecast độc lập với Business Rule Validation.
- Recommendation Engine là bộ điều phối, không tự dự báo.
- What-if chỉ tính ở mức tổng hợp.

---

## 4. Chưa chốt: quyết khi lập kế hoạch

| Mã | Câu hỏi | Ghi chú |
|---|---|---|
| M-1 | ~~Lịch lễ trong app~~ | **ĐÃ CHỐT 2026-10-21, thành QĐ-9.** Cửa sổ trước/sau mỗi dịp đã đo ở QĐ-13: cửa sổ hẹp nhỉnh hơn 0,3 điểm, nhưng chỉ trên bộ sinh của chính ta. Đề xuất **giữ cửa sổ hiện tại** (`forecast_discussion.md` §13.5) |
| M-2 | ~~Chiều tuyến: chi tiết của QĐ-4~~ | **ĐÃ CHỐT 2026-10-21, thành QĐ-8** |
| M-3 | ~~"Nhu cầu khung giờ" và "bán hết vé" đo thế nào trên DB~~ **ĐÃ CHỐT 2026-10-22, thành QĐ-16 (G5-2).** Câu hỏi cũ: gộp các chuyến cùng (tuyến, giờ, ngày), kể cả chuyến tăng cường; tính những trạng thái nào; xử lý chuyến `CANCELLED` ra sao | Hiện Phase 6 chỉ tính `COMPLETED` (roadmap §9). **Dữ liệu GĐ2 đã sinh theo cách hiểu này**, và lần đo lại QĐ-13 dùng đúng nó: cộng các chuyến `COMPLETED` cùng (tuyến, ngày, HOUR); chuyến thêm ở phút 30/40/50 nên tự rơi vào đúng khung; bán hết khi vé ≥ tổng số ghế; khung bị hủy là không quan sát được. Định nghĩa chính thức cho `ForecastService` chốt ở GĐ5 |
| M-4 | ~~Ngưỡng 0,90 và số chuyến cần~~ **ĐÃ CHỐT 2026-10-22, thành QĐ-16 (G5-6),** sớm hơn kế hoạch (GĐ6) vì cờ cầu nối của GĐ5 chính là quy tắc này. Câu hỏi cũ: giữ một định nghĩa "chuyến nóng" duy nhất như thế nào | Bước 0 đo bằng: số chuyến cần = max(1, ⌈nhu cầu / (0,9 × số ghế xe chuẩn)⌉) (§12.2) |
| M-5 | ~~Tính toán và cache~~ **ĐÃ CHỐT 2026-10-22, thành QĐ-16 (G5-4).** Câu hỏi cũ: tính một lần mỗi ngày? Lưu ở đâu? Ai kích hoạt? | QĐ-1, hệ quả. GĐ4 đo được 0,2–0,6 giây một lần khớp đầy đủ, nhẹ hơn dự kiến nhiều; vẫn chốt ở GĐ5 |
| M-6 | ~~Đếm "ít nhất 2 lần" theo toàn hệ thống hay theo từng tuyến~~ | **ĐÃ ĐÓNG 2026-10-22:** không còn đếm số lần, vì QĐ-3 đổi sang quy tắc (b) |
| M-7 | ~~Ngày bão, lũ~~ | **ĐÃ CHỐT 2026-10-21, thành QĐ-10:** bão là đóng tuyến, mọi chuyến hôm đó `CANCELLED`; không dùng Incident |
| M-8 | ~~Bộ sinh: độ lớn, số năm, phạm vi xóa~~ | **ĐÃ CHỐT 2026-10-21, thành QĐ-10 và QĐ-11** |
| M-9 | ~~Màn hình dự báo~~ **ĐÃ CHỐT 2026-10-22, thành QĐ-16 (G5-5, G5-7).** Câu hỏi cũ: hiển thị gì (bảng hệ số lễ, xem trước 35 ngày), backtest so với mốc nào, đo bằng WAPE hay MAPE | |
| M-10 | ~~Ghi lỗi "xu hướng reset"~~ | **ĐÃ CHỐT 2026-10-21:** ghi thành #31 trong `current_bugs_found.md`, cùng lỗi #32 (69 chuyến tài xế hết hạn bằng). Gốc ở code đã bỏ ở GĐ2; đóng khi GĐ3 xoá dữ liệu cũ |
| M-11 | **Vé đặt trước (câu F)** | Đề xuất ngày 20/10: không làm trong đợt này; khi thiết kế Booking ở Phase 9 thì lưu thời điểm đặt vé. Chưa duyệt riêng. *(2026-12-03: Phase 9 lưu thời điểm đặt ở `Booking.bookedAt` — khách ảo mang giờ chạy của job đêm, người thật mang giờ bấm Bán. Dự báo theo tốc độ đặt vé (D2, `booking_decisions.md` ĐV-4) vẫn là hướng phát triển.)* |
| M-12 | **Thứ tự so với Phase 9** (Customer Portal) | Chưa quyết. *(2026-10-23: GĐ1–GĐ7 đã xong; GĐ7 commit và push ngày 2026-11-10 — câu hỏi chỉ còn là việc gì làm sau đợt này.)* |
| M-13 | ~~Thiếu xe dịp Tết trong bộ sinh~~ | **ĐÃ CHỐT 2026-10-21, thành QĐ-10:** giữ "mỗi xe 1 chuyến/ngày"; chuyến thêm chỉ trong số xe rảnh (5/ngày) |
| M-14 | ~~Nhiều chuyến tăng cường cho cùng một khung~~ **ĐÃ CHỐT 2026-10-23, thành QĐ-17 (G6-2, G6-3).** Câu hỏi cũ: Recommendation đánh giá từng thẻ độc lập, nên các thẻ cùng khung sẽ đề xuất cùng một xe. Giữ chỗ xe và tài xế đã chọn giữa các thẻ, hay mỗi khung chỉ một thẻ ghi "cần N chuyến"? | Chốt cả hai vế: mỗi chuyến thêm một thẻ, và giữ chỗ giữa các thẻ. Phát hiện ngày 2026-10-21 |
| M-15 | ~~Hai đề xuất sau lần đo lại GĐ2~~ (`forecast_discussion.md` §13.5): (1) quy tắc (b) thay quy tắc (a) "ít nhất 2 lần"; (2) EM 5 vòng thay vì 15 | **ĐÃ CHỐT CẢ HAI NGÀY 2026-10-22.** Ý 2 vào QĐ-1, ý 1 vào QĐ-3 (viết lại); đóng M-6. Số đo bổ sung cho ý 1: §13.7 |
| M-16 | **Chạy bổ sung lịch sử về sau:** chuyến Admin tạo tay đúng 06:00/12:00/18:00 (phút 0, 30, 40, 50) trên một tuyến ≤ 8 giờ sẽ bị bộ sinh coi là chuyến của nó, nên ngày đó bị bỏ qua cả ngày và lịch sử ngày đó chỉ còn chuyến tay. Đánh dấu chuyến bộ sinh (cột mới) hay nhận diện chặt hơn? | Phát hiện khi rà GĐ3 (2026-10-22). GĐ3 không bị: 19 chuyến của chủ dự án không có giờ nào như vậy. Chỉ cần khi chạy bổ sung trước buổi demo sau này. *(2026-10-23: DB thật không có chuyến nào sau 21/10/2026, nên một lần chạy bổ sung lúc này chưa bị; cách kiểm ghi ở `setup_guide.md` §4.3.)* |

---

## 5. Đã cân nhắc nhưng không chọn

| Phương án | Vì sao không chọn |
|---|---|
| Giữ LR + hệ số thứ trong tuần (code hiện tại) | Trên dữ liệu thật thua seasonal naive 3,4 điểm WAPE (§12.3). Trên dữ liệu có chặn trần gần như không bao giờ gắn cờ (§12.4) |
| Holt-Winters | Không nhận được biến ngày lễ. Thua G1' ở cả hai thí nghiệm |
| LightGBM | Cần thư viện ML, trái Non-Goal. Không xử lý được chặn trần. Sụp khi mới có 1 Tết. Thua 2,8 điểm ở B. Là hộp đen. Giữ làm đối chứng Python |
| Prophet | Là thư viện Python. Ngang G1' ở A, thua 1,2 điểm ở B. Giữ làm đối chứng Python |
| C1 / C3 (Admin nhập hệ số lễ) | Chủ dự án chọn C2 |
| Giữ đơn vị tỉ lệ lấp đầy | Xem QĐ-2 |

---

## 6. Lịch sử thay đổi

| Ngày | Thay đổi |
|---|---|
| 2026-10-21 | Tạo file. Ghi 7 quyết định chủ dự án duyệt trong phiên 2026-10-21 |
| 2026-10-21 (sau) | Thảo luận GĐ1: thêm QĐ-8 (hướng dòng khách, giá trị cột bằng tiếng Anh theo yêu cầu của chủ dự án) và QĐ-9 (lịch lễ); đóng M-1, M-2; thêm M-13, M-14 |
| 2026-10-21 (cài GĐ1) | QĐ-9: bảng âm lịch thêm hai năm biên 2022 và 2033 để phạm vi 2023–2032 đúng tuyệt đối; ví dụ lệch lịch Trung Quốc đổi sang Tết 2030 (nằm trong phạm vi). Ghi nguồn đối chiếu. QĐ-8, QĐ-9: thêm dòng "Đã cài". Các quyết định khác giữ nguyên |
| 2026-10-21 (sau GĐ1) | QĐ-8: thêm mục "Cách chọn nhãn". Nhãn hỏi tuyến đông vào đầu hay cuối dịp lễ; tuyến giữa hai TP lớn chọn theo dòng khách chính; **chỉ gán khi biết chắc, không chắc thì để trống**. Tuyến 6 giữ để trống theo quy tắc này. Chủ dự án chốt, không thêm giá trị mới cho enum |
| 2026-10-21 (GĐ2) | Thảo luận GĐ2, chủ dự án duyệt tất cả: thêm QĐ-10 (bộ sinh mới), QĐ-11 (bản sao, tổng duyệt GĐ3), QĐ-12 (màn danh sách chuyến), QĐ-13 (đo lại bằng Python). Đóng M-7, M-8, M-10, M-13; M-3 có cách hiểu dùng cho dữ liệu và lần đo lại, chính thức chốt ở GĐ5; M-1 (cửa sổ) chờ kết quả QĐ-13 |
| 2026-10-21 (GĐ2 xong) | QĐ-10, QĐ-11, QĐ-12: thêm phần "Đã cài" kèm số đo trên bản sao. QĐ-13: tóm tắt kết quả. M-1: đề xuất giữ cửa sổ hiện tại. Thêm M-15 (quy tắc (b) thay (a); EM 5 vòng), chờ chủ dự án |
| 2026-10-22 | M-15 ý 2: chủ dự án duyệt EM 5 vòng; sửa QĐ-1. M-15 ý 1 (quy tắc (b)) còn chờ; thêm số đo tách theo tình huống (`forecast_discussion.md` §13.7) |
| 2026-10-22 (sau) | M-15 ý 1: chủ dự án chọn quy tắc (b). Viết lại QĐ-3 (giữ mô tả quy tắc cũ (a) và lý do thay); sửa bảng mục 1, công thức QĐ-1, ghi chú "sự kiện một lần" ở QĐ-9, tóm tắt QĐ-13. Đóng M-6 và M-15 |
| 2026-10-22 (GĐ3) | Thảo luận GĐ3, chủ dự án duyệt G3-1…G3-7: thêm QĐ-14 và dòng của nó ở mục 1; QĐ-10 thêm "Bổ sung ở GĐ3" (lỗi #33, chuyến có sẵn giữ xe và người); QĐ-7 ghi rõ số dòng là của bản trước GĐ2. Thêm M-16 (nhận diện chuyến bộ sinh khi chạy bổ sung) |
| 2026-10-22 (GĐ3 trên DB thật) | QĐ-11, QĐ-14: ghi kết quả chạy trên DB thật (giống hệt bản sao tổng duyệt tới từng chuyến) |
| 2026-10-22 (GĐ4) | Thảo luận GĐ4, chủ dự án duyệt G4-1…G4-8: thêm QĐ-15 và dòng của nó ở mục 1. QĐ-1: ghi bản Java và tốc độ đo được. M-5: ghi tốc độ GĐ4 đo được |
| 2026-10-22 (GĐ5) | Thảo luận GĐ5, chủ dự án duyệt G5-1…G5-8: thêm QĐ-16 và dòng của nó ở mục 1; đóng M-3, M-4 (sớm hơn kế hoạch), M-5, M-9. QĐ-16: thêm "Đã cài" kèm số đo. QĐ-1: ghi nơi gọi dự báo sau GĐ5 |
| 2026-10-23 (GĐ6) | Thảo luận GĐ6 (mở 2026-10-22), giải thích lại từng điểm kèm ví dụ và ưu nhược; chủ dự án duyệt G6-1…G6-7: thêm QĐ-17 và dòng của nó ở mục 1; đóng M-14. QĐ-16: ghi cầu nối G5-1 đã bỏ. QĐ-17: thêm "Đã cài" kèm số đo |
| 2026-10-23 (GĐ7) | Không có quyết định mới. Ghi chú thêm vào M-12 và M-16; phụ lục so với LightGBM và Prophet ở `forecast_discussion.md` §17 (QĐ-6: chỉ bằng Python, ngoài app) |
| 2026-11-16 | Đợt mới "cặp tuyến và điều độ theo dự báo" ghi quyết định ở `route_pairs_decisions.md` (QĐ-18…QĐ-27, số nối tiếp file này). QĐ-16 G5-6: phần mẫu số thay bằng QĐ-18, đã cài ở CT1 |
| 2026-11-17 (CT3) | QĐ-10: thêm ghi chú đầu mục — phần bị QĐ-21 thay (danh sách tuyến, chung mức theo cặp, bỏ "1 chuyến/ngày" vì xe chạy vòng). Không có quyết định mới |
