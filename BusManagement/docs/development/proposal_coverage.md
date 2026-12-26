# Đối chiếu đề cương với hệ thống hiện tại

> Kiểm ngày 2026-12-26 bằng cách đọc code và mở ứng dụng trên bản sao DB thật.
> Hai nguồn: **(A)** danh sách chức năng ban đầu (`.agent_instructions/03_functional_spec.md`) và **(B)** phiếu đăng ký đề tài ký ngày 11/09/2026 (bản PDF giữ ở `docs/reports/`, không đưa vào git vì có số điện thoại và chữ ký).
> Ba mức: **Đã làm** · **Làm khác** (có, nhưng không đúng câu chữ đề cương) · **Chưa làm**.

---

## 1. Phiếu đăng ký đề tài (B) — những chỗ hội đồng dễ hỏi nhất

Phiếu là bản đã ký, nên các chỗ khác với phiếu cần nói thẳng trong báo cáo.

### Chưa làm

| Mục | Phiếu ghi | Thực tế |
|---|---|---|
| 9 | Cổng khách hàng: tìm chuyến theo điểm đi, điểm đến, ngày; xem chi tiết chuyến; tự đặt vé; tra lịch sử đặt vé bằng số liên hệ và mã | Không có trang nào cho khách. Chủ dự án đổi hướng ngày 2026-12-02 (`booking_decisions.md`): đặt vé dùng để **nuôi dự báo và điều chuyến**. Có màn Bán vé tại quầy cho nhân viên và khách mô phỏng trong job đêm |
| 1 | CRUD loại xe | **Không có màn quản lý loại xe.** Ba loại (Limousine 22, Giường nằm 40, Ghế ngồi 50) nằm sẵn trong DB; form xe và form tuyến chỉ chọn trong ba loại đó |
| 1 | Bản ghi đã có lịch sử thì *đánh dấu ngừng dùng* | Đúng với tài xế (khóa). Xe có thể chuyển sang "Bảo trì". **Tuyến và bến chỉ bị từ chối xóa**, không có dấu ngừng dùng. Cách làm ít sửa code nhất: `data_cleanup/a4_data_cleanup.md` mục 2 |

### Làm khác

| Mục | Phiếu ghi | Thực tế | Lý do |
|---|---|---|---|
| 6 | Dự báo **tỉ lệ lấp đầy** bằng chỉ số thứ trong tuần và **hồi quy tuyến tính** | Dự báo **số khách muốn đi** bằng **hồi quy Poisson theo lịch** (thứ, lễ, xu hướng), xử lý riêng khung bán hết vé | Tỉ lệ lấp đầy dừng ở 100% nên không thấy nhu cầu vượt một xe. Ví dụ: 80 người muốn đi, xe 40 chỗ chỉ bán được 40 vé, mô hình cũ chỉ thấy "100%". Đo lại thì mô hình cũ thua cả cách lấy trung bình 4 tuần (`forecast_discussion.md`, `forecast_decisions.md` QĐ-1…QĐ-7) |
| 6, 10 | Chấm bằng **MAPE**, so với mức phẳng; hiện kèm trung bình trượt | Chấm bằng **WAPE**, so với trung bình 4 ngày cùng thứ gần nhất, bỏ ngày lễ | MAPE bỏ qua khung có 0 vé và phóng đại khung ít vé |
| 6 | Dữ liệu mô phỏng *vài tuần* | Từ 01/01/2023, gồm bốn dịp Tết | Cần nhiều năm mới học được ngày lễ |
| 4 | Tạo một chuyến tăng cường cho chuyến đông | Tạo **cả vòng đi và về**, cùng xe, cùng tài xế | Xe đi rồi phải có đường về (LD-12) |
| 7 | Mọi màn hỗ trợ quyết định **chỉ đọc**, không tạo gì | Mở trang thì không ghi gì. Nhưng **job đêm tạo sẵn vòng tăng cường "Chờ duyệt"** từ dự báo, và nút "Chạy ngay" ở màn Đề xuất gọi job đó | Quyết định QĐ-24. Admin vẫn phải duyệt từng vòng |
| 8 | Mỗi nhóm thống kê có một biểu đồ | 5 trong 6 tab có; tab **Nhu cầu** không có, biểu đồ nằm ở màn Dự báo | LD-8 |

### Đã làm

- **Mục 1:** CRUD xe, tài xế (tạo cùng tài khoản), bến; tuyến là danh sách bến có thứ tự, ít nhất 2 bến.
- **Mục 2:** xếp chuyến thủ công; máy trạng thái đúng 5 trạng thái của phiếu; xuất phát thì xe thành "Đang chạy", hoàn thành thì xe sẵn sàng và cộng km; chỉ sửa được trước khi chạy; xóa mềm; bảng điều hành ba nhóm.
- **Mục 3:** một bộ luật cho mọi cửa vào, có bản không ném lỗi (dry-run). Ngoài phiếu còn có: ngày nghỉ trong tháng, giờ được bấm Xuất phát và Hoàn thành, chống trùng biển số, bến, số bằng, tuyến.
- **Mục 4:** quét 10 giây; ngưỡng 90%, còn ít nhất 72 giờ, mở bán ít nhất 48 giờ (bỏ qua khi đầy từ 95%); không đề xuất trùng; duyệt thì kiểm lại toàn bộ luật.
- **Mục 5:** sự cố gắn với xe, có loại, trạng thái, giờ báo và giờ xử lý tự ghi; được dùng để xếp hạng thay xe.
- **Mục 7:** thẻ đề xuất ba kết quả, doanh thu, chi phí theo tham số, lợi nhuận có thể âm; đề xuất tài xế; xếp hạng thay xe; What-if chỉ ra thiếu xe hay thiếu tài xế.
- **Mục 9, phần khóa:** hai quầy không thể cùng bán chỗ cuối (khóa bi quan, có test hai giao dịch thật).
- **Mục 10:** dữ liệu giữ qua các lần khởi động, profile riêng cho dữ liệu mẫu, DB riêng cho test.

### Số liệu cho phần đánh giá (mục 10), đo ngày 2026-12-26

**Sai số dự báo**, đọc từ màn Dự báo trên bản sao DB thật. Dữ liệu là mô phỏng:

| | Mô hình | Trung bình 4 tuần |
|---|---|---|
| 8 tuần gần nhất | **15,6%** | 18,4% |
| Tết 2026 (dự báo 35 ngày) | **17,8%** | 39,6% |

**Test tự động:** 529 test, 0 lỗi, 1 bỏ qua. Trong đợt sửa #51–#54, 25 lần cố ý làm hỏng code đều có test báo đỏ.

**Thời gian mở trang**, bản sao DB thật đã dọn (khoảng 28.000 chuyến của 6 tuyến, gồm lịch 45 ngày tới), máy của chủ dự án, đo từ dòng lệnh, chưa tính thời gian trình duyệt vẽ. "Lần sau" là trung vị của 3 lần:

| Màn | Lần đầu | Lần sau | Dung lượng |
|---|---|---|---|
| Trang chủ | 0,08 s | 0,06 s | 9 KB |
| Bảng điều hành | 0,30 s | 0,30 s | 50 KB |
| Quản lý chuyến (7 ngày tới) | 0,90 s | 0,83 s | 3,1 MB |
| Dashboard & Analytics | 2,7 s | 2,2 s | 55 KB |
| Dự báo | 4,3 s | 0,29 s | 405 KB |
| What-if | 0,59 s | 0,56 s | 21 KB |
| **Đề xuất Tăng Cường** | **8,9 s** | **8,6 s** | 814 KB |
| **Kế hoạch cặp tuyến** | **8,9 s** | **8,9 s** | 96 KB |

Hai màn cuối chậm vì mỗi lần mở đều tính lại xe và tài xế cho 45 ngày. Khi demo nên mở sẵn.

---

## 2. Danh sách chức năng ban đầu (A)

### Admin

| Mục | Nội dung | Trạng thái |
|---|---|---|
| I.1.a | Quản lý xe: biển số, số ghế, loại, hãng, trạng thái | Đã làm (số ghế theo loại xe) |
| I.1.b | Quản lý tài xế: hồ sơ, bằng lái, liên lạc | Đã làm |
| I.1.c | Quản lý tuyến: điểm đi, đến, trạm dừng, quãng đường | Đã làm |
| I.1.d | Giá vé theo tuyến, loại xe, khung giờ | **Chưa có màn quản lý giá.** Giá nhập ở từng chuyến; lịch thường lệ lấy giá gần nhất của cùng tuyến, cùng giờ |
| I.2.a | Lập lịch: xe + tài xế + tuyến + khung giờ | Đã làm, cả bằng tay và tự động 45 ngày |
| I.2.b | Chặn quá 8 giờ/ngày, chưa nghỉ đủ 2 ngày/tháng, nghỉ giữa chuyến, xe đang bảo trì | Đã làm (ngày nghỉ: 2026-12-25, LD-13). Giờ lái tính theo **ngày khởi hành**, chưa tách phần qua nửa đêm (giới hạn #34) |
| I.2.c, d | Đầy hơn 90% thì gợi ý chuyến phụ, máy tự gán xe, tài xế, phụ xe | Đã làm |
| I.2.e | Chuyến quá 8 giờ cần thêm tài xế | Đã làm |
| I.3.a | Liệt kê xe chạy quá 5.000 km từ lần bảo trì cuối | Đã làm |
| I.3.b | Dashboard hiện ai nghỉ đủ, chưa đủ 2 ngày/tháng | Đã làm (2026-12-25) |
| I.4.a | Biểu đồ doanh thu theo **ngày, tháng, năm** | **Chưa làm.** Chỉ có tổng doanh thu và doanh thu theo tuyến |
| I.4.b | Tuyến đông khách nhất | Đã làm một phần: xếp hạng theo **số chuyến**, kèm doanh thu; chưa xếp theo số khách |
| I.4.c | Hiệu suất tài xế: giờ lái, đánh giá của khách | **Làm một phần:** có giờ lái trong ngày và ngày nghỉ; không có đánh giá của khách |

### Tài xế

| Mục | Nội dung | Trạng thái |
|---|---|---|
| II.1–II.4 | Xem lịch cá nhân, check-in QR, cập nhật trạng thái, nhật ký lái xe | **Chưa làm** (ngoài phạm vi: cần đăng nhập) |
| II.5 | Báo sự cố về trung tâm | **Làm khác:** Admin ghi thay tài xế |

### Khách hàng

| Mục | Nội dung | Trạng thái |
|---|---|---|
| III.1–III.2 | Tìm chuyến, đặt vé, chọn ghế, thanh toán trực tuyến | **Chưa làm.** Thay bằng bán vé tại quầy; không có số ghế, không có thanh toán |
| III.3 | Lịch sử giao dịch, hủy vé, email QR | **Chưa làm** (dự án không có hoàn vé: ĐV-6, ĐV-14) |
| III.4 | Đánh giá, phản hồi | **Chưa làm** |

### Hệ thống tự động

| Mục | Nội dung | Trạng thái |
|---|---|---|
| IV.1 | Đăng nhập, phân quyền | **Chưa làm** (ngoài phạm vi). Mọi trang mở được không cần đăng nhập; mật khẩu lưu chưa mã hóa |
| IV.2 | Hai người không đặt trùng một chỗ | Đã làm, theo số chỗ còn lại của khung |
| IV.3 | 00:00 hằng ngày đặt lại giờ lái, cập nhật lịch bảo trì | **Làm khác:** không cần đặt lại, vì giờ lái được cộng từ các chuyến của đúng ngày đang xét. Job đêm chạy lúc 01:00, có đặt và ghi nhận ngày bảo trì |
| IV.4 | Email/SMS xác nhận vé, nhắc tài xế | **Chưa làm** (ngoài phạm vi) |

Các mục ngoài phạm vi và lý do: `THESIS_ROADMAP.md` §4.
