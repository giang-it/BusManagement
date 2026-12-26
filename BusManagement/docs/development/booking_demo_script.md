# Kịch bản demo Phase 9: đặt vé làm đầu vào cho dự báo và điều chuyến

> Viết ở P9-6 (2026-12-03) và **đã tổng duyệt nguyên kịch bản trên bản sao DB thật** cùng ngày (mục 7).
> Quyết định nền: [`booking_decisions.md`](booking_decisions.md) (ĐV-1…ĐV-15). Tiến độ: [`booking_progress.md`](booking_progress.md).
> Thời lượng: khoảng 10 phút. Mọi lượt bán trong buổi demo trở thành dữ liệu dự báo học (ĐV-7), nên **sao lưu trước, khôi phục sau**.

---

## 0. Những ngày trước buổi demo

- **Mở app mỗi ngày** (hoặc ít nhất vài lần). Job đêm chỉ chạy khi app đang chạy: lúc 01:00, và một lần chạy bù mỗi khi mở app. Từ 02/12/2026 DB thật đã có khách ảo; ĐV-15 cần ít nhất 7 ngày dữ liệu đặt vé trước buổi demo. Lỡ vài ngày cũng không mất khách: lần mở app sau đặt bù một lần (đã tổng duyệt: tắt máy 3 đêm → chạy bù đặt 1.868 khách, đóng đủ 72 chuyến).
- **Không sửa code khi app đang chạy.** DevTools sẽ tự khởi động lại app, và mỗi lần khởi động là một lần chạy bù ghi vào DB.
- **Không chọn profile `demo`** — nó xoá sạch DB.

## 1. Ngay trước buổi demo: sao lưu

Tắt app nếu đang chạy, rồi sao lưu. Lệnh `mysqldump` sẽ hỏi mật khẩu MySQL.

**PowerShell** (terminal của VS Code). Dùng `--result-file`, **không dùng dấu `>`**: trong PowerShell 5.1, `>` ghi file dạng UTF-16, và bản sao lưu đó không nạp lại được.

```powershell
$bin = "C:\Program Files\MySQL\MySQL Server 8.0\bin"
& "$bin\mysqldump.exe" -uroot -p --default-character-set=utf8mb4 --single-transaction --routines `
  "--result-file=E:\Y4 S2\PRETHESIS\ProjectBackup\db\busmanagement_truoc-demo.sql" busmanagement
& "$bin\mysql.exe" -uroot -p -N -e "CHECKSUM TABLE busmanagement.trips, busmanagement.bookings;"
```

Ghi lại hai số checksum vừa in. Sau đó mở app như mọi ngày (Spring Boot Dashboard của VS Code, hay `./mvnw spring-boot:run`). Lần chạy bù khi khởi động sẽ đặt khách ảo và đóng các chuyến đã chạy.

## 2. Chọn khung để demo

Mở **Bán Vé Tại Quầy** (ô trên Bảng điều khiển, `/admin/bookings/counter`).

1. Chọn tuyến **Miền Đông ↔ Cần Thơ** (xe 50 chỗ) hoặc **Miền Đông ↔ Vũng Tàu** (xe 22 chỗ, dễ có xe nhất), rồi chọn ngày **cách hôm nay ít nhất 4 ngày**. Đừng chọn Đà Lạt: lượt về phải sang hôm sau nên thường không có xe trống. Job 10 giây chỉ đề xuất cho chuyến còn ≥ 72 giờ mới chạy.
2. Chọn khung có **đúng một chuyến "Đang bán"** (chưa có chuyến tăng cường). Màn hình ghi sẵn vé / ghế của khung.
3. Tính số vé cần bán để khung đạt **≥ 95%**: `số vé cần bán = ⌈0,95 × ghế⌉ − vé đang có`.
   - Ví dụ: xe 50 chỗ đang có 5 vé → bán 48 − 5 = 43, khung thành 48/50 (96%), còn đúng 2 chỗ cho bước hai tab.
   - Tại sao 95%: job 10 giây cần khung đầy > 90%. Nếu chuyến mở bán chưa đủ 48 giờ thì cần ≥ 95%. Bán tới 95% thì luôn đủ điều kiện.

## 3. Các bước trước hội đồng

| # | Làm | Thấy | Nói |
|---|---|---|---|
| 1 | Bán **đoàn 30 người** (tên đoàn, SĐT không bắt buộc), rồi bán nốt phần còn thiếu (ví dụ 13) | Thông báo xanh *"Đã bán 30 vé khung 18:00 …: xếp vào chuyến #… (18:00, chuyến chính) — chuyến này giờ 35/50 vé"*, rồi *"… 48/50 vé"* | Khách chọn **khung**, máy chọn **chuyến**: chuyến chính trước, rồi chuyến tăng cường theo giờ đi. Một đoàn luôn đi chung một chuyến |
| 2 | Chờ khoảng 10 giây, mở **Chuyến chờ phê duyệt** (`/admin/trips/pending`) | Ở **cuối danh sách**, hai dòng mang nhãn **"Vòng theo vé bán #…"**: chuyến thêm **lúc 18:30** cùng khung, và lượt đi kèm đưa xe tới hoặc đưa xe về. Cùng xe, cùng tài xế, có nút **✅ Xác nhận** | Job 10 giây thấy khung > 90% (≥ 72 giờ trước giờ chạy) nên đề xuất thêm xe. Nó tìm xe cho **cả vòng đi và về**, để xe không nằm lại bến xa và vẫn kịp chuyến sau. Admin vẫn là người duyệt |
| 3 | **Hai tab:** mở màn quầy của cùng khung ở hai tab; cả hai cùng thấy *"còn 2 chỗ"*. Tab A bán 2 vé, rồi tab B bán 2 vé | Tab A: xanh, *"… 50/50 vé"*. Tab B: vàng, *"Hết chỗ: không chuyến nào của khung … còn đủ 2 chỗ cho cả nhóm … Đã ghi 2 vé bị từ chối"* | Màn hình cũ không làm bán quá ghế: mỗi lượt bán khoá các chuyến của khung rồi đọc lại số vé mới nhất. Người bị từ chối được **ghi lại**: dự báo hiểu nhu cầu ≥ vé + số bị từ chối. Chuyến tăng cường còn chờ duyệt chưa bán được |
| 4 | Ở hàng chờ duyệt, bấm **✅ Xác nhận** (nếu chuyến ghi "cần phân công thủ công" thì bấm "Xem & Phân công") | *"✅ Chuyến tăng cường #… đã được kích hoạt thành công! Cả vòng cũng được kích hoạt: #…, #…"* | Duyệt một lượt là duyệt cả vòng |
| 5 | Quay lại màn quầy, bán một nhóm 6 người | *"… xếp vào chuyến #… (18:30, tăng cường) — chuyến này giờ 6/… vé"*; khung hiện hai chuyến | Chuyến chính đã đầy, máy xếp sang chuyến tăng cường vừa duyệt |
| 6 | *(Tuỳ chọn)* Ở **Quản lý chuyến**, tìm chuyến chính vừa đầy 50 vé và mở form Sửa của nó; ở màn quầy, gõ 300 vé | Chuyến có vé **không có nút Hủy và Xóa** (cả trên Bảng điều hành); form Sửa chỉ mời "Đang bán" và ghi vì sao chưa Xuất phát được (*"Chưa tới giờ: …"*). 300 vé → lỗi nhập, **không ghi gì** | Chuyến đã có vé thì phải chạy: dự án không có hoàn vé. Nếu ai đó gửi lệnh hủy bằng tay, máy chủ vẫn chặn, đếm vé dưới khoá (test `TripServiceTicketGuardTest`). Gõ nhầm 300 không được ghi thành "300 người bị từ chối", nếu không dự báo sẽ học một nhu cầu ảo |
| 7 | Mở **Khung Đã Chạy** (`/admin/analytics/slot-outcomes`, 7 hay 30 ngày) | Mỗi khung đã chạy: ghế, xe chuẩn, vé, bị từ chối, ghế trống; ô "Phục vụ được x%" và "Chạy dưới một xe chuẩn" | Trả lời câu *"dự báo và điều chuyến phục vụ được bao nhiêu phần nhu cầu"*. Ví dụ thật: 02/12, Miền Đông → Đà Lạt 12:00 chạy xe 22 chỗ trên tuyến xe chuẩn 40 chỗ, **18 người bị từ chối** — "khung đông" được đo theo xe chuẩn (giới hạn 10). "—" là khung chưa có dữ liệu đặt vé (lịch sử mô phỏng) |
| 8 | Mở **Dự Báo Nhu Cầu**, rồi trang **Đề Xuất Tăng Cường** | Màn Dự báo ghi "bị chặn". Khung **Job đêm** trên trang Đề xuất: *"khách ảo đặt X vé (Y bị từ chối) ở Z khung; đóng N chuyến (M vé) …"* | Khung có người bị từ chối được hiểu là "ít nhất = vé + số bị từ chối" (D1). Mỗi đêm khách ảo đặt dần trong 7 ngày mở bán (15/25/60), rồi các chuyến đã chạy được đóng với đúng số vé đã đặt |

**Muốn cho xem nút Xuất phát, Hoàn thành** (luật giờ, 2026-12-26): khung demo còn ít nhất 4 ngày nên chưa có hai nút này. Mở **Bảng điều hành**, dùng một chuyến ở nhóm "Trễ giờ", hoặc chuyến còn dưới 30 phút nữa là chạy. Bấm Xuất phát xong, dòng đó ghi "Hoàn thành từ …": nút Hoàn thành chỉ mở 30 phút trước giờ đến dự kiến. Các chuyến chưa tới giờ ghi "Xuất phát từ …".

Khung demo (bước 1–5) chưa chạy nên chưa hiện ở màn "Khung đã chạy". Bước 7 dùng các khung đã chạy thật.

## 4. Sau buổi demo: khôi phục

Tắt app trước, nếu không job 10 giây và job đêm có thể ghi trong lúc nạp. Rồi khôi phục: lệnh đầu xoá DB và tạo lại rỗng, lệnh sau nạp bản sao lưu.

```powershell
$bin = "C:\Program Files\MySQL\MySQL Server 8.0\bin"
& "$bin\mysql.exe" -uroot -p -e "DROP DATABASE busmanagement; CREATE DATABASE busmanagement CHARACTER SET utf8mb4;"
& "$bin\mysql.exe" -uroot -p --default-character-set=utf8mb4 busmanagement `
  -e "source E:/Y4 S2/PRETHESIS/ProjectBackup/db/busmanagement_truoc-demo.sql"
& "$bin\mysql.exe" -uroot -p -N -e "CHECKSUM TABLE busmanagement.trips, busmanagement.bookings;"
```

Hai checksum phải **giống hệt** hai số ghi ở mục 1. Mở lại app như thường: lần chạy bù sẽ chạy tiếp từ dữ liệu đã khôi phục.

## 5. Nếu có gì không như kịch bản

| Hiện tượng | Lý do thường gặp | Làm gì |
|---|---|---|
| Không có chuyến tăng cường sau 10–20 giây | Khung chưa > 90% (hay < 95% khi chuyến mở bán chưa đủ 48 giờ); còn < 72 giờ trước giờ chạy; khung đã có một chuyến tăng cường chờ duyệt | Bán thêm cho tới ≥ 95%, hoặc chọn khung ngày xa hơn / khung khác |
| Màn quầy báo *"không có chuyến nào đang bán"* | Khung chưa mở bán (quá 45 ngày), chuyến còn chờ duyệt (chưa có xe hay tài xế đứng đúng bến), hoặc khung đã chạy | Chọn khung khác. Các trường hợp này **không ghi gì** |
| Hàng chờ duyệt ghi "Cần phân công thủ công" | Không có xe hay tài xế nào chạy được cả vòng đi và về | "Xem & Phân công", chọn từ danh sách (đúng bến xếp đầu) |
| App tự khởi động lại giữa chừng | Có file code vừa được lưu (DevTools) | Chờ app lên lại; job đêm chạy bù không đặt trùng (đã kiểm: chạy lại +0) |
| Tab B lại bán được | Tab A bán chưa xong, hay khung còn hơn 2 chỗ | Kiểm vé / ghế trên màn quầy trước bước 3 |

## 6. Câu hỏi có thể gặp

- **Khách ảo có phải dữ liệu thật?** Không. Tổng khách mỗi khung lấy từ bộ sinh lịch sử (cùng hạt giống); đường đặt 15/25/60 là giả định (ĐV-12); giờ đặt dồn vào 01:00 (ĐV-8). Người thật duy nhất là vé bán ở quầy.
- **Hai người bấm đúng cùng một mili-giây?** Mỗi lượt bán khoá các chuyến của khung theo id tăng dần (`SELECT … FOR UPDATE`), lượt sau chờ rồi đọc lại. Test `BookingServiceLockTest` cho hai giao dịch thật tranh nhau chỗ cuối: một bán, một bị từ chối. Bước hai tab ở trên cho thấy màn hình cũ không làm bán quá ghế.
- **Sao job 10 giây ít khi tự chạy?** Tới mốc 72 giờ mới có khoảng 28% khách ảo đặt, nên khung khó vượt 90% sớm. Job 10 giây gần như chỉ phản ứng với vé người thật (giới hạn 8). Dự báo lo phần nhu cầu đoán trước được; job 10 giây bắt những đợt đặt sớm bất thường.
- **Tắt máy vài ngày thì sao?** Lần mở app sau đặt bù một lần mọi khách đã tới hạn, kể cả vào chuyến đã khởi hành mà chưa đóng (ĐV-10). Khung có chuyến vừa được lịch tạo trong chính lần chạy bù thì nhận khách vào đêm sau (bước đặt vé đứng trước bước lịch, ĐV-11).
- **Sao không có hoàn vé, trang khách hàng?** Phạm vi đã chốt (ĐV-6, ĐV-14): đặt vé ở đây để làm dữ liệu cho dự báo và điều chuyến, không phải cửa hàng.

Các giới hạn đầy đủ để ghi vào báo cáo: `booking_decisions.md` §5.

## 7. Đã tổng duyệt (2026-12-03, bản sao DB thật, app mở với job đêm bật như ngày thật)

- Sao lưu bản sao → khung #51713 (tuyến 13, 18:00 ngày 08/12, 5/50 vé).
  - Đoàn 30 + nhóm 13 → 48/50.
  - **Job 10 giây đề xuất #51753 lúc 18:30 sau 12 giây**, đã có xe và tài xế.
  - Hai tab: tab A 50/50; tab B bị từ chối, ghi 2 vé bị từ chối.
  - ✅ Xác nhận → chuyến tăng cường mở bán; nhóm 6 người được xếp sang #51753 (6/22).
  - Màn "Khung đã chạy", Dự báo, Đề xuất, Bảng điều hành đều mở được.
- Tắt app, khôi phục: checksum `trips`, `bookings`, `buses`, `drivers` **giống hệt** lúc trước demo.
- Lệnh PowerShell ở mục 1 và mục 4 đã chạy thử trên bản sao, kể cả đường dẫn có dấu cách; checksum khớp.
- **Sau LD-12 (2026-12-25, bản sao DB thật, lịch 45 ngày):** diễn lại bước 1–5 với khung Miền Đông → Cần Thơ 18:00 12/01 (0/50 vé): đoàn 30 + 18 → 48/50; sau 9 giây có vòng 18:30 đi, 06:00 hôm sau về, cùng xe 50 chỗ; tab A 50/50, tab B bị từ chối 2 vé; duyệt cả vòng; nhóm 6 người vào chuyến 18:30 (6/50). Bước 6–8 và phần khôi phục chưa diễn lại. Thử thêm từng khung khác, bán đầy 95%: Miền Đông → Vũng Tàu 12:00 30/12 và 06:00 13/01, Vũng Tàu → Miền Đông 12:00 31/12, Cần Thơ → Miền Đông 06:00 30/12, Miền Đông → Cần Thơ 06:00 13/01 đều có vòng đủ xe và tài xế sau 9–13 giây. Miền Đông → Đà Lạt 06:00 31/12: có đề xuất nhưng không có xe.
- **Sau A2–A4 (2026-12-26, bản sao DB thật đã dọn dữ liệu thử):** diễn lại bước 1–5 với cùng khung Miền Đông → Cần Thơ 18:00 12/01: đoàn 30 + 18 → 48/50; sau 11 giây có vòng 18:30 đi, 06:00 hôm sau về, cùng một xe, cùng tài xế; tab A 50/50, tab B bị từ chối 2 vé; duyệt cả vòng; nhóm 6 người vào chuyến 18:30 (6/50). Log 0 dòng ERROR. Tên người và biển số trên màn là tên mới (`data_cleanup/a4_data_cleanup.md`).
