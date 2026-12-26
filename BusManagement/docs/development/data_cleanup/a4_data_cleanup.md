# A4: dọn dữ liệu thử trước khi viết báo cáo

> Viết ngày 2026-12-26. **DB thật CHƯA chạy file nào ở đây**: mọi kết quả bên dưới đo trên bản sao. Chủ dự án duyệt rồi mới chạy.

| File | Việc |
|---|---|
| `a4_check.sql` | Chỉ đọc. Chạy trước và sau để so |
| `a4_1_apply.sql` / `a4_1_undo.sql` | Phần 1: những việc đã được giao (tên người, giờ giả, số bằng, chuyến và tuyến thử) |
| `a4_2_apply.sql` / `a4_2_undo.sql` | Phần 2, **tự chọn**: tên thử của xe và chữ gõ thử trong sự cố |

Mỗi câu lệnh chỉ đổi dòng còn đúng giá trị cũ. Vì vậy chạy lại nhiều lần không hỏng, và không đè lên thứ bạn đã tự sửa.
Ví dụ: `UPDATE users SET full_name = 'Alex John' WHERE id = 33 AND full_name = 'TX Quá 8h (11h)'`. Chạy lần hai thì tên cũ không còn, nên lệnh không đổi gì.

---

## 1. Chạy trên DB thật

**Tắt ứng dụng trước** (kể cả app mở từ VS Code). Mở PowerShell; mỗi lệnh sẽ hỏi mật khẩu MySQL.

```powershell
$bin = "C:\Program Files\MySQL\MySQL Server 8.0\bin"
$sql = "E:/Y4 S2/PRETHESIS/BusManagement/BusManagement/docs/development/data_cleanup"

# 1. Sao lưu
& "$bin\mysqldump.exe" -uroot -p --default-character-set=utf8mb4 --single-transaction --routines "--result-file=E:\Y4 S2\PRETHESIS\ProjectBackup\db\busmanagement_2026-12-26_truoc-A4.sql" busmanagement

# 2. Xem số trước khi dọn
& "$bin\mysql.exe" -uroot -p --default-character-set=utf8mb4 -t busmanagement -e "source $sql/a4_check.sql"

# 3. Phần 1
& "$bin\mysql.exe" -uroot -p --default-character-set=utf8mb4 busmanagement -e "source $sql/a4_1_apply.sql"

# 4. Phần 2 (tự chọn)
& "$bin\mysql.exe" -uroot -p --default-character-set=utf8mb4 busmanagement -e "source $sql/a4_2_apply.sql"

# 5. Xem số sau khi dọn
& "$bin\mysql.exe" -uroot -p --default-character-set=utf8mb4 -t busmanagement -e "source $sql/a4_check.sql"
```

Bảng đầu của `a4_check.sql` phải đổi như sau:

| Mục | Trước | Sau |
|---|---|---|
| Tên kiểu dữ liệu thử (TX …) | 36 | 0 |
| Tên trùng nhau | 0 | 0 |
| Số bằng trùng nhau (cặp) | 8 | 0 |
| Người có giờ lái giả | 13 | 0 |
| Người đang bị khóa | 3 | 3 |
| Người đã hết bằng | 2 | 2 |
| Chuyến đang bán đã qua giờ đến hơn một ngày | 6 | 0 |
| Tuyến thử, bến thử | 5 | 0 |

Con số "chuyến đang bán đã qua giờ" và bảng vân tay của 6 tuyến có thể khác nếu bạn đã mở app giữa chừng, vì job đêm ghi thêm chuyến và vé.

**Hoàn tác:** chạy `a4_2_undo.sql` rồi `a4_1_undo.sql` bằng đúng kiểu lệnh trên. Đã thử trên bản sao: checksum 8 bảng trở lại **giống hệt** lúc chưa dọn.

---

## 2. Đã quyết gì, vì sao

1. **Tên người.** 36 tài xế, phụ xe có tên tiếng Anh, không ai trùng ai. Id, tên đăng nhập và lịch chạy giữ nguyên. Tên đăng nhập kiểu `tx_qua8h_3` vẫn hiện ở màn Quản Lý Tài Xế, vì yêu cầu là giữ nguyên username.
2. **Giờ lái giả về 0 cho cả 13 người.** Giờ này nằm trong hồ sơ tài xế, **chỉ được cộng cho ngày hôm nay**, và không màn hình nào nói nó từ đâu ra.
   - Ví dụ: Alex John (tên cũ "TX Quá 8h (11h)") không có chuyến nào hôm nay nhưng bị loại vì "đã lái 11 giờ". Khi tên cũ còn thì người xem đoán được; đổi tên xong thì không ai hiểu.
   - Sau khi về 0: màn Đề xuất tài xế ngày 26/12 có 31 người còn giờ lái, thay vì 26.
3. **Giữ người để demo luật chặn:** 3 người bị khóa (Charles Dean, William Webb, Kenneth Wood) và 2 người hết bằng (Leonard Stone, Michael Grant).
4. **Số bằng trùng:** 8 cặp. Người có id nhỏ hơn giữ số cũ, người kia nhận số mới B2-031 … B2-038 (chưa ai dùng).
5. **Ẩn 9 chuyến** ngoài ba cặp tuyến bằng xóa mềm (bảng ở mục 4). Đã kiểm: không có vé đặt (`bookings`) nào trỏ tới các chuyến này, và dự báo vốn đã bỏ qua các tuyến đó vì quá ít ngày.
6. **Giữ lại chuyến #1 và #12.** Sự cố #9 và #14 trỏ tới hai chuyến này. Ẩn chuyến thì màn Sự cố sẽ ghi "Ngoài hành trình", và lưu lại form sự cố sẽ làm mất liên kết.
7. **Chuyến #51908 được ghi "Hoàn thành", không ẩn.** Đây là lượt về Vũng Tàu → Miền Đông (01:25 ngày 19/12) của chuyến đi #51907 đã hoàn thành. Bản đầu của tôi ẩn nó, và màn Quản lý chuyến lập tức báo *"Người không ở bến đi: Gordon Hayes (đang ở Bến xe Vũng Tàu)"*: ẩn lượt về thì hệ thống tưởng xe và người còn ở Vũng Tàu. File SQL làm đúng việc của nút Hoàn thành: đổi trạng thái và cộng 100 km vào xe 51B-001.32 (biển cũ 12345.123).
8. **Xóa hẳn tuyến thử #9 (A → b → c → d) và 4 bến A, b, c, d.** Không chuyến nào (kể cả đã xóa mềm), vé, xe hay tài xế nào trỏ tới chúng. Nếu sau này có gì trỏ tới thì lệnh tự không xóa.
9. **Phần 2 nằm ngoài danh sách được giao** nên tách riêng: 5 biển số kiểu 51B-QUA.BT, biển 12345.123, các hãng xe "Thaco-Mới7", "Giang", "test", và 3 mô tả sự cố gõ thử ("sâsaas", "break", "xxxxxxxx" → "Xe hỏng"). Lý do đề xuất: không chạy phần này thì tên thử vẫn hiện ở màn Xe, Bảng điều hành, Sự cố.

### Chưa làm, chỉ đề xuất

- **Ẩn các tuyến 1, 3, 4, 6, 8 khỏi danh sách.** Đây là địa danh thật, và (trừ tuyến 8) có chuyến cũ đã xóa mềm trỏ tới, nên không xóa. Cách ít sửa code nhất: thêm cột `is_deleted` cho `Route` và một dòng `@SQLRestriction("is_deleted = false")`, giống hệt cách `Trip` đang làm. Phải kiểm thêm chuyến #1 và #12, vì hai chuyến còn hiện này thuộc tuyến 1 và 4.
- **Xe 51B-001.19 (biển cũ 51B-DAG.CH) vẫn mang trạng thái "Đang chạy" mà không có chuyến nào.** Để nguyên: nó dùng để demo luật chặn (TC_FSM_007), và đổi sang "Sẵn sàng" sẽ thêm một xe vào mọi kế hoạch.

---

## 3. Bảng đổi tên

| Id | Tên đăng nhập | Tên cũ | Tên mới | Số bằng | Giờ lái giả | Ghi chú |
|---|---|---|---|---|---|---|
| 2 | `driver_a1` | TX R?nh 0h (A1) - edit name | **Adam Baker** |  |  |  |
| 3 | `tx_ranh2` | TX Rảnh 0h (A2) | **Brian Cole** |  |  |  |
| 4 | `tx_ranh3` | TX Rảnh 0h (A3) | **Charles Dean** |  |  | đang khóa |
| 5 | `tx_ranh4` | TX Rảnh 0h (A4) | **Daniel Evans** |  |  |  |
| 6 | `tx_ranh5` | TX Rảnh 0h (A5) | **Edward Foster** |  |  |  |
| 7 | `tx_ranh6` | TX Rảnh 0h (A6) | **Frank Gibson** |  |  |  |
| 8 | `tx_ranh7` | TX Rảnh 0h (A7) | **Grace Harris** |  |  |  |
| 9 | `tx_ranh8` | TX Rảnh 0h (A8) | **Henry Irving** |  |  |  |
| 10 | `tx_ranh9` | TX Rảnh 0h (A9) | **Ian Jackson** |  |  |  |
| 11 | `tx_ranh10` | TX Rảnh 0h (A10) | **Jack Kelly** |  |  |  |
| 12 | `tx_ranh11` | TX Rảnh 0h (A11) | **Kevin Lambert** |  |  |  |
| 13 | `tx_ranh12` | TX Rảnh 0h (A12) | **Liam Mason** |  |  |  |
| 14 | `tx_ranh13` | TX Rảnh 0h (A13) | **Martha Nolan** |  |  |  |
| 15 | `tx_ranh14` | TX Rảnh 0h (A14) | **Nathan Owens** |  |  |  |
| 16 | `tx_ranh15` | TX Rảnh 0h (A15) | **Oliver Parker** |  |  |  |
| 17 | `tx_ranh16` | TX Rảnh 0h (A16) | **Peter Quinn** |  |  |  |
| 18 | `tx_ranh17` | TX Rảnh 0h (A17) | **Robert Russell** |  |  |  |
| 19 | `tx_ranh18` | TX Rảnh 0h (A18) | **Samuel Turner** |  |  |  |
| 20 | `tx_ranh19` | TX Rảnh 0h (A19) | **Thomas Underwood** |  |  |  |
| 21 | `tx_ranh20` | TX Rảnh 0h (A20) | **Victoria Vance** |  |  |  |
| 22 | `tx_4h` | TX Đã lái 4h | **William Webb** | B2-010 → B2-031 | 4 → 0 | đang khóa |
| 23 | `tx_6h` | TX Đã lái 6h | **Aaron York** | B2-011 → B2-032 | 6 → 0 |  |
| 24 | `tx_7h` | TX Đã lái 7h | **Benjamin Shaw** | B2-012 → B2-033 | 7 → 0 |  |
| 25 | `tx_1h` | TX Đã lái 1h | **Calvin Price** |  | 1 → 0 |  |
| 26 | `tx_2h` | TX Đã lái 2h | **David Miller** | B2-002 → B2-034 | 2 → 0 |  |
| 27 | `tx_3h` | TX Đã lái 3h | **Erica Palmer** | B2-003 → B2-035 | 3 → 0 |  |
| 28 | `tx_5h` | TX Đã lái 5h | **Felix Morgan** | B2-004 → B2-036 | 5 → 0 |  |
| 29 | `tx_8h` | TX Đã lái 8h | **Gordon Hayes** | B2-006 → B2-037 | 8 → 0 |  |
| 30 | `tx_sat8h` | TX Sát 8h (7.9h) | **Harold Fisher** | B2-020 → B2-038 | 7,9 → 0 |  |
| 31 | `tx_qua8h_1` | TX Quá 8h (9h) | **Isaac Porter** |  | 9 → 0 |  |
| 32 | `tx_qua8h_2` | TX Quá 8h (10h) | **Jason Reed** |  | 10 → 0 |  |
| 33 | `tx_qua8h_3` | TX Quá 8h (11h) | **Alex John** |  | 11 → 0 |  |
| 34 | `tx_khoa` | TX Bị Khóa | **Kenneth Wood** |  |  | đang khóa |
| 35 | `tx_hethan` | TX Bằng Lái Sắp Hết | **Leonard Stone** |  | 2 → 0 | bằng hết hạn 17/07/2026 |
| 36 | `tx_expired` | TX Bằng Lái Đã Hết | **Michael Grant** |  |  | bằng hết hạn 09/07/2026 |
| 37 | `tx_moi` | TX Mới 0 Năm KN | **Nora Bennett** |  |  |  |

**Xe (phần 2):**

| Id | Biển cũ | Biển mới | Hãng cũ → "Thaco" |
|---|---|---|---|
| 1–12, 14, 15 | *(giữ nguyên)* | *(giữ nguyên)* | Thaco-Mới, Thaco-Mới6 … Thaco-Mới15 |
| 16 | 51B-SAT.BT | **51B-001.16** | Xe Sát Bảo Trì |
| 17 | 51B-QUA.BT | **51B-001.17** | Xe Quá Bảo Trì |
| 18 | 51B-SUA.XE | **51B-001.18** | Xe Đang Sửa |
| 19 | 51B-DAG.CH | **51B-001.19** | Xe Đang Chạy |
| 20 | 51B-MOI.00 | **51B-001.20** | Xe Mới Tinh |
| 23 | 11A-111.11 | *(giữ nguyên)* | Giang |
| 32 | 12345.123 | **51B-001.32** | test |

---

## 4. Số chuyến bị ẩn theo tuyến

| Tuyến | Ẩn | Chuyến bị ẩn | Còn hiện |
|---|---|---|---|
| 1. Mỹ Đình → Niệm Nghĩa | 7 | #6, #9, #13, #2535, #3340, #3492, #3493 | #1 (sự cố #9 dùng) |
| 3. Đà Nẵng → Huế | 1 | #11 | 0 |
| 4. Niệm Nghĩa → Mỹ Đình | 0 | | #12 (sự cố #14 dùng) |
| 6. Mỹ Đình → Miền Đông | 1 | #14 | 0 |
| 8. Mỹ Đình → Đà Nẵng → Cần Thơ | 0 | | 0 (chưa từng có chuyến) |
| **Tổng** | **9** | | **2** |

Năm trong chín chuyến này (#14, #2535, #3340, #3492, #3493) là chuyến "Đang bán" cũ đã quá giờ. Cộng #51908 là đủ 6 chuyến quá giờ được xử lý.

---

## 5. Đã kiểm trên bản sao

- **Job đêm chạy thật trên hai bản sao, một đã dọn và một chưa dọn:** cùng 846 chuyến thường lệ và 114 chuyến tăng cường từ 25/12 trở đi, cùng xe, cùng tài xế, từng chuyến một. Cùng 551 vé khách ảo, cùng đóng 8 chuyến, 0 lỗi.
- **So 30 màn trước và sau:**
  - Dự báo: số khách của 6 tuyến không đổi. Chỉ khác câu "bỏ qua … nhóm thiếu dữ liệu", vì các tuyến thử đã ẩn.
  - What-if, hàng chờ duyệt, trang chủ, chi phí: không khác dòng nào.
  - **Đề xuất Tăng Cường khác một chút:** 43 → 44 vòng khả thi, 124 → 123 vòng thiếu xe hoặc người; hai vòng đổi xe 29A-001.10 ↔ 11A-111.11 (01/02 và 02/02); một vòng 03/01 có thêm được xe 29A-001.12.
    Lý do: năm chuyến cũ chưa đóng vẫn bị tính là "km sắp chạy" của xe. Ví dụ chuyến #14 (Mỹ Đình → Miền Đông, 1.700 km, từ 01/08) làm xe 29A-001.07 luôn bị coi là sắp chạy thêm 1.700 km nên máy ngại chọn. Ẩn chuyến đó đi thì km của xe mới đúng.
  - Dashboard: tổng số giảm đúng phần bị ẩn (bớt 21 vé và 630.000 đ, của chuyến #3492). Bảng điều hành: "Trễ giờ" 14 → 8 chuyến, mất 6 chuyến cũ.
  - Khung Đã Chạy: thêm một dòng cho #51908 (22 ghế, 0 vé).
- **Kịch bản demo bước 1–5** diễn lại trên bản đã dọn: bán 30 + 18 vé → 48/50; sau 11 giây có vòng 18:30 đi, 06:00 hôm sau về, cùng một xe, cùng tài xế Nora Bennett; tab B bị từ chối 2 vé; duyệt cả vòng; nhóm 6 người vào chuyến tăng cường.
- **Diễn đúng trình tự trên DB thật:** chạy phần 1 và 2 → mở app có job đêm (khoảng 1 phút rưỡi) → bấm "Chia lại ngày nghỉ" ở màn Lịch Thường Lệ (17 giây): số lượt người thiếu ngày nghỉ **24 → 0**, bấm lần hai không đổi ai, 10 màn chính mở được.
- Không màn nào còn tên thử. Log 0 dòng ERROR.
- Code đã sửa cho khớp: `DataInitializer` (dữ liệu của profile `demo`) dùng cùng tên người, tên xe, giờ lái 0 và số bằng không trùng. **Không chạy profile demo** để thử, chỉ biên dịch và chạy toàn bộ test: 529 test, 0 lỗi, 1 bỏ qua.
