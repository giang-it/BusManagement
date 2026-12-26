# Bài 00 — Toàn cảnh: một vòng vận hành từ đầu đến cuối

> Bài tổng quan, viết ngày 2026-11-27, sau CT9 (code ở `origin/temp` = `9866d0e`). Bài này **không đi
> sâu** vào chức năng nào. Nó kể một câu chuyện liền mạch: Admin mở web, xem dự báo, máy lập sẵn chuyến
> tăng cường, Admin duyệt, xe chạy, số khách thật quay về thành dữ liệu cho lần dự báo sau. Mỗi bước
> ghi rõ màn hình nào, máy làm gì bên trong, và chỗ nào để đọc sâu hơn.
>
> Nhãn: [CODE] đọc thẳng từ code · [SUY LUẬN] người viết suy ra hoặc số minh hoạ, không phải số đo.
>
> **Số liệu thật** trong câu chuyện lấy từ lần chủ dự án test CT8 và CT9 trên DB thật ngày 25/11
> (`docs/development/route_pairs_progress.md` mục 1, `route_pairs_decisions.md` QĐ-24, QĐ-25). Ngày
> 25/11/2026 là thứ Tư, 28/11 là thứ Bảy, 29/11 là Chủ nhật.
>
> Viết tắt: `…/` = `src/main/java/giang/com/BusManagement/`, `TS` = `…/service/TripService.java`.

---

## 1. Dự án này làm gì — nói trong 30 giây

Một nhà xe khách có bến nhà ở **Bến xe Miền Đông** (Sài Gòn), chạy **3 cặp tuyến hai chiều**, mỗi
chiều 3 chuyến một ngày lúc **06:00, 12:00, 18:00** [CODE `…/domain/RegularTimetable.java`].

| Cặp tuyến | Id tuyến (đi / về) | Quãng đường | Thời gian | Loại xe gợi ý | Giá vé lịch sử |
|---|---|---|---|---|---|
| Miền Đông ↔ Đà Lạt | 2 / 12 | 300 km | 6 giờ | Giường nằm 40 | 300.000đ |
| Miền Đông ↔ Cần Thơ | 5 / 13 | 180 km | 3,5 giờ | Ghế ngồi 50 | 180.000đ |
| Miền Đông ↔ Vũng Tàu | 10 / 11 | 100 km | 2 giờ | Limousine 22 | 100.000đ |

Giá vé lịch sử = 1.000đ/km, làm tròn tới 10.000đ [CODE `…/config/HistoricalDataBackfill.java`
`priceFor`]. Quãng đường, thời gian và loại xe là dữ liệu trên DB thật (QĐ-19, CT2).

Đội xe: **20 xe và 36 tài xế**, tất cả có bến nhà Miền Đông (CT5a).

**Hệ thống làm một việc chính:** biết trước khung giờ nào sẽ đông, rồi lập sẵn chuyến tăng cường
(cả xe, tài xế, đường về của xe) để Admin chỉ việc bấm **Xác nhận** hay **Từ chối**. Xe chạy xong thì
số khách thật thành dữ liệu cho lần dự báo sau. Vòng cứ thế lặp lại.

Theo roadmap §1, dự án có ba trụ cột:

1. **Vận hành** (~70–80%): xe, tài xế, bến, tuyến, chuyến, điều độ, kiểm tra luật, sự cố, thống kê.
2. **Hỗ trợ quyết định** (~20–30%): dự báo, đề xuất tăng cường, tính lãi/lỗ, What-if, đề xuất
   thay xe, đề xuất tài xế.
3. **Cổng khách hàng** (Phase 9): **chưa làm**. Vì vậy app không bán vé; số vé hoặc do Admin gõ tay,
   hoặc do bước "vận hành mô phỏng" của job đêm điền (mục 4, bước 9).

Hai điều phải nói đúng khi bảo vệ (roadmap §2, §4):

- Phần máy tự làm là **luật viết sẵn** (rule-based), không phải học máy. Riêng dự báo là một **mô hình
  thống kê** (hồi quy Poisson theo lịch), viết tay bằng Java, không dùng thư viện ML.
- Lịch sử mà dự báo học là **dữ liệu mô phỏng**: 26.670 chuyến từ 01/01/2023 tới 16/11/2026, do bộ
  sinh của dự án tạo ra (CT4).

---

## 2. Bản đồ lớn: một vòng khép kín

Đọc sơ đồ theo chiều mũi tên. Ô viền đậm là chỗ **Admin phải bấm**. Các ô còn lại máy tự làm hoặc chỉ
để xem.

```mermaid
flowchart TD
    A["Danh mục: bến, tuyến, xe, tài xế, tham số chi phí"]:::admin
    B["Lịch thường lệ 06/12/18 cho 45 ngày tới"]
    C["Chuyến chính đang mở bán (ACTIVE)"]
    D["Xe chạy: Xuất phát rồi Hoàn thành"]
    E["Chuyến đã hoàn thành (COMPLETED) kèm số khách thật"]
    F["Dự báo: khung nào sẽ đông, cần mấy chuyến"]
    G["Đề xuất: mỗi chuyến thêm một thẻ, kèm xe, tài xế, đường về, lãi cả vòng"]
    H["Job đêm: biến thẻ có lãi thành vòng chờ duyệt (D+3 tới D+45)"]
    I["Admin duyệt: Xác nhận hoặc Từ chối cả vòng"]:::admin
    J["Job 10 giây: vé thật bán quá 90% thì tạo chuyến tăng cường chờ duyệt"]
    K["What-if và Kế hoạch cặp tuyến: chỉ để xem"]

    A --> B --> C --> D --> E --> F --> G --> H --> I --> C
    C -. vé bán quá nhanh .-> J --> I
    F -.-> K
    G -.-> K

    classDef admin stroke-width:3px
```

Có **bốn cửa** tạo ra một chuyến. Hiểu bảng này là hiểu được nửa dự án:

| Cửa | Khi nào | Ai kích hoạt | Chuyến sinh ra ở trạng thái | Ai chọn xe, tài xế |
|---|---|---|---|---|
| **Lịch thường lệ** | Admin bấm "Tạo lịch", hoặc job đêm giữ lịch đủ 45 ngày | Admin hoặc job đêm | `ACTIVE` (mở bán luôn); không tìm được xe thì `PENDING_APPROVAL` | Máy |
| **Vòng dự báo** | Job đêm, cho các ngày D+3…D+45 | Job đêm (01:00, lúc app khởi động, nút "Chạy ngay") | `PENDING_APPROVAL` | Máy chọn sẵn, Admin xác nhận |
| **Job 10 giây** | Vé thật của khung bán quá 90% | Máy, mỗi 10 giây | `PENDING_APPROVAL` | Máy chọn sẵn; không được thì Admin chọn tay |
| **Tạo tay** | Bất cứ lúc nào | Admin, form Tạo chuyến | `ACTIVE` | Admin (form gợi ý) |

Nguồn: `RegularTimetableService`, `ForecastLoopService`, `TS.scanAndSuggestExtraTrips`,
`AdminTripManagementController` [CODE].

**Dự báo nhìn trước, job 10 giây bắt cái bất ngờ.** Dự báo thấy trước những gì lặp lại: cuối tuần,
dịp lễ, chiều đi trước Tết. Job 10 giây chỉ nhìn vé thật đã bán, nên bắt được những gì dự báo không
thấy, ví dụ một đoàn khách đặt cả xe. Từ CT8c, job 10 giây tính tỉ lệ trên **cả khung** (mọi chuyến
đang bán của khung, kể cả vòng dự báo đã duyệt), nên hai cửa không tạo trùng cho cùng một nhu cầu.

---

## 3. Các màn hình Admin dùng trong câu chuyện

App chạy ở `http://localhost:8080`. Trang chủ của Admin là `/admin/dashboard`. Trang này chỉ có nút
tới các chức năng chính, chia ba nhóm: Danh mục, Vận hành, Hỗ trợ quyết định. Màn phụ (Lịch thường lệ,
Hàng chờ duyệt, Kế hoạch cặp tuyến, What-if…) mở từ trang chính của nó. Đăng nhập đang tắt có chủ
đích: `SecurityConfig` cho qua hết (roadmap §4).

| Màn | Địa chỉ | Dùng để | Ghi DB? |
|---|---|---|---|
| Xe, Tài xế, Bến, Tuyến | `/admin/buses`, `/admin/drivers`, `/admin/stations`, `/admin/routes` | Khai báo danh mục | Có |
| Tham số chi phí | `/admin/cost-parameters` | Giá nhiên liệu/km, lương giờ lái, lương chờ, phí xe nằm bến | Có |
| Lịch thường lệ | `/admin/timetable` | Nút "Tạo lịch" cho N ngày (mặc định 45, tối đa 46) | Có |
| Dự báo nhu cầu | `/admin/analytics/forecast` | Bảng 45 ngày xem từng tuần, biểu đồ 90 ngày, hệ số lễ, tự chấm điểm | Không |
| Đề xuất tăng cường | `/admin/analytics/recommendation` | Thẻ chuyến thêm, lãi cả vòng; khung "Job đêm" với nút "Chạy ngay" | Chỉ nút "Chạy ngay" |
| Kế hoạch cặp tuyến | `/admin/analytics/pair-plan` | Mỗi cặp một bảng theo ngày: xe nào chạy giờ nào, xe nào bị giữ ở bến xa | Không |
| What-if | `/admin/analytics/what-if` | "Nếu khách tăng X% thì sao?" | Không |
| Hàng chờ duyệt | `/admin/trips/pending` | Danh sách chuyến `PENDING_APPROVAL` | — |
| Duyệt một chuyến | `/admin/trips/approve/{id}` | Xác nhận 1 click, chọn tay, hoặc từ chối | Có |
| Bảng điều hành | `/admin/dispatch` | Nút Xuất phát, Hoàn thành, Hủy | Có |
| Sự cố | `/admin/incidents` | Ghi sự cố thay tài xế | Có |
| Thống kê, đề xuất thay xe, đề xuất tài xế | `/admin/analytics`, `…/vehicle-replacement`, `…/driver-recommendation` | Báo cáo | Không |

---

## 4. Câu chuyện: một tuần ở bến Miền Đông

Đây là câu chuyện đã thật sự diễn ra trên DB thật ngày 25/11/2026, kể lại theo thứ tự Admin gặp.

```mermaid
sequenceDiagram
    actor Admin
    participant Web as Màn hình
    participant Job as Job đêm
    participant FC as Dự báo
    participant RE as Đề xuất
    participant DB

    Admin->>Web: Tạo lịch 27/11 tới 03/12
    Web->>DB: 125 chuyến mở bán, 1 chuyến chờ phân công, 3 ngày bảo trì
    Note over Job: 15:32 ngày 25/11, app khởi động, job chạy bù
    Job->>DB: Đóng 6 chuyến đã chạy xong
    Job->>FC: Dự báo 7 ngày tới
    FC-->>Job: T7 28/11 18:00 đi Đà Lạt đông, CN 29/11 12:00 về đông
    Job->>RE: Dựng kế hoạch tăng cường
    RE-->>Job: Vòng giữ xe 11A-111.11, lãi cả vòng 6.174.074đ
    Job->>DB: Tạo vòng chờ duyệt 51616 và 51618, rút 51610 và 51614
    Admin->>Web: Mở Dự báo, Đề xuất, Kế hoạch cặp tuyến
    Admin->>Web: Hàng chờ duyệt, Xác nhận vòng 51616
    Web->>DB: Cả hai lượt thành ACTIVE, mở bán
    Admin->>Web: Từ chối vòng 51618
    Web->>DB: Cả hai lượt thành CANCELLED, khung đó không được đề xuất lại
    Note over Job,DB: Các đêm sau: đóng chuyến đã chạy, dữ liệu mới vào dự báo
```

### Bước 0 — Chuẩn bị (làm một lần)

Admin khai báo bến, tuyến, xe, tài xế. Ba chỗ dễ bỏ sót:

- **Tuyến chiều ngược.** Máy ghép cặp bằng cách đảo bến đi và bến đến. Tuyến không có đúng một tuyến
  chiều ngược thì không có lịch thường lệ (CM-6).
- **Chiều dịp lễ** (`Route.holidayFlow`): tuyến "rời TP lớn" hay "về TP lớn". Trước Tết khách rời Sài
  Gòn, sau Tết khách quay lại; dự báo học hệ số lễ riêng cho từng chiều (QĐ-8).
- **Bến nhà** của xe và tài xế (CT5a). Máy chỉ chọn xe và người **đang đứng ở bến xuất phát**, tính
  theo chuyến cuối cùng của họ (luật vị trí, CT5b).

Tham số chi phí mặc định [CODE `CostParameterService`]: nhiên liệu **6.000đ/km**, lương lái
**50.000đ/giờ**, lương chờ **333.000đ/tài xế/ngày**, phí xe nằm bến **330.000đ/ngày**.

Từ đó, chi phí một lượt Miền Đông → Đà Lạt [CODE `LoopEconomics.tripCost`]:

| Khoản | Phép tính | Tiền |
|---|---|---|
| Nhiên liệu | 300 km × 6.000đ | 1.800.000đ |
| Lương lái | 6 giờ × 50.000đ | 300.000đ |
| **Một lượt** | | **2.100.000đ** |

Một chuyến chở đủ 40 khách thu 40 × 300.000đ = 12.000.000đ. Chuyến thêm thì không đầy: nó chỉ chở
phần khách **tràn** ra khỏi chuyến chính. Vì vậy nó có thể lỗ (bước 4).

### Bước 1 — Admin bấm "Tạo lịch" (đêm 24 rạng sáng 25/11, 00:15)

*(Ví dụ này chạy ngày 25/11/2026, khi lịch còn dài 7 ngày. Từ 25/12/2026 lịch dài 45 ngày — LD-1; cách làm y như vậy, chỉ nhiều ngày hơn.)*

Màn `/admin/timetable`, chọn từ 27/11, 7 ngày, bấm **Tạo lịch**. Kết quả thật: **125 chuyến mở bán +
1 chuyến chờ phân công**, và 3 ngày bảo trì (xe 29A-001.14 ngày 27/11, .03 ngày 29/11, .04 ngày 30/11).

Con số khớp: 6 tuyến × 3 giờ × 7 ngày = **126 khung**, và 125 + 1 = 126.

Máy làm gì [CODE `RegularTimetableService`]:

1. Xếp **mọi khung của mọi tuyến trên cùng một trục giờ, sớm trước**. Chuyến vừa xếp được giữ chỗ tạm,
   nên chuyến sau biết xe đã đi đâu. Nhờ vậy xe tự chạy thành **vòng đi–về**: xe lên Đà Lạt lúc 06:00
   thì 12:00 hay 18:00 được xếp chạy về.
2. Khung nào đã có chuyến chính thì bỏ qua, nên bấm lại không tạo trùng.
3. Xe sắp chạm mốc km bảo trì thì được đặt **một ngày bảo trì** ở bến nhà; hôm đó xe không chạy (CT7d). Lịch 45 ngày thì một xe có 2–4 ngày như thế, km đếm lại từ 0 sau mỗi ngày (LD-5).
4. Mỗi chuyến đi qua **cổng kiểm tra luật** (Bài 06) rồi lưu `ACTIVE`, tức mở bán.
5. Không ai đứng đúng bến, hay cổng từ chối, thì vẫn tạo chuyến nhưng ở `PENDING_APPROVAL`, chưa có xe,
   để Admin chọn tay. Đó là "1 chuyến chờ phân công".

Cổng kiểm tra luật là **một chỗ duy nhất** mà mọi cửa đều đi qua (`validateBusForTrip`,
`validateStaffForTrip` trong `TS`). Xe: không bận, không quá hoặc sắp chạm ngưỡng bảo trì, đủ ghế cho
số vé mở bán. Người: còn bằng lái vào ngày khởi hành, không bận, không vượt **8 giờ lái mỗi ngày**,
nghỉ ít nhất **30 phút** giữa hai chuyến; chuyến trên 8 giờ phải có phụ xe [CODE].

### Bước 2 — Job đêm chạy (25/11, 15:32, lúc app khởi động)

Job đêm chạy lúc **01:00** mỗi đêm. Vì app chạy trên máy cá nhân và đêm thường tắt, nó còn **chạy bù
một lần khi app khởi động**, và Admin có thể bấm **"Chạy ngay"** trên màn Đề xuất [CODE
`NightlyDispatchService`]. Chạy lại bao nhiêu lần cũng an toàn.

Khi thiếu lịch từ hai ngày trở lên (lần đầu, hay máy tắt nhiều đêm), job xếp bù **từng ngày một**: lịch của một ngày,
rồi vòng tăng cường của ngày đó, rồi mới sang ngày kế. Nếu xếp hết lịch trước thì xe của ngày đông đã bị giữ mất
(LD-11).

Ba bước, mỗi bước một transaction riêng; bước nào lỗi thì ghi lại, bước sau vẫn chạy:

| # | Bước | Làm gì | Kết quả thật ngày 25/11 |
|---|---|---|---|
| 1 | Vận hành mô phỏng | Chuyến đã tới giờ đến thì đóng: điền số khách mô phỏng, đi đúng FSM `ACTIVE → DEPARTED → COMPLETED`, cộng km vào xe. Chuyến chờ duyệt đã qua giờ mà không ai duyệt thì `CANCELLED` | Đóng 6 chuyến |
| 2 | Lịch thường lệ | Giữ lịch đủ tới D+45, trước 25/12/2026 là D+7 (khung đã có thì bỏ qua) | Không thêm gì (lịch đã tạo ở bước 1) |
| 3 | Vòng dự báo | Gọi dự báo và đề xuất, rồi tạo, giữ hoặc rút các vòng chờ duyệt cho D+3…D+45 (khi đó: D+7) | Tạo #51616, #51618; rút #51610, #51614; giữ #51612 |

Bước 1 tồn tại vì app không bán vé và không ai bấm "Hoàn thành". Thiếu nó thì dự báo không bao giờ có
quan sát mới, và Bảng điều hành đầy chuyến "trễ giờ" (CM-23).

Bước 3 là chỗ dự báo **biến thành chuyến thật**. Phần còn lại của câu chuyện giải thích nó.

### Bước 3 — Admin mở màn Dự báo

`/admin/analytics/forecast`. Trang hiện **18 chuỗi** (6 tuyến × 3 giờ), mỗi chuỗi là một **khung**:
một tuyến, một giờ khởi hành. Con số dự báo là **số khách muốn đi** của khung, không phải tỉ lệ lấp
đầy, nên Tết làm nhu cầu gấp đôi thì hiện ra gấp đôi (QĐ-2).

Trang có bốn khối: bảng **45 ngày**, xem từng tuần (dùng cho lịch và đề xuất), biểu đồ **90 ngày** (xem trước), bảng **hệ số
lễ** theo chiều tuyến, và khối **tự chấm điểm**: trên DB thật sau CT4, sai số 16,5%, tốt hơn cách đoán
thô "trung bình 4 tuần cùng thứ" (SN4) là 17,9%.

**Luật "khung đông"** [CODE `ForecastService.isHot`, `tripsNeeded`]:

- Khung **đông** khi nhu cầu dự báo > **90%** số ghế của xe chuẩn của tuyến.
- Khung đông cần **max(2, ⌈nhu cầu ÷ ghế⌉)** chuyến; khung không đông cần 1 (QĐ-18).

Ví dụ với Đà Lạt, xe chuẩn 40 giường [SUY LUẬN — số minh hoạ]:

| Nhu cầu dự báo | ÷ 40 | Đông? | Cần mấy chuyến | Chuyến thêm |
|---|---|---|---|---|
| 30 | 0,75 | Không | 1 | 0 |
| 38 | 0,95 | Có | max(2, 1) = 2 | 1 |
| 85 | 2,13 | Có | max(2, 3) = 3 | 2 |

Ngày 25/11, hai ô của cặp Đà Lạt được tô đỏ: **thứ Bảy 28/11 18:00 Miền Đông → Đà Lạt** và **Chủ nhật
29/11 12:00 Đà Lạt → Miền Đông**. Khách đi chơi cuối tuần: tối thứ Bảy lên, trưa Chủ nhật về. [SUY
LUẬN] Ta biết hai khung này đông vì job đã tạo chuyến thêm cho chúng, mà thẻ chỉ có khi khung cần hơn
một chuyến. Con số dự báo chính xác của hai ô không được ghi lại trong tài liệu.

Bên trong [CODE `SlotDemandModel`]: mỗi khung được giải thích bằng mức trung bình, **thứ trong tuần**,
**xu hướng**, và **hệ số dịp lễ** học chung theo chiều tuyến. Khung **bán hết vé** chỉ cho biết "nhu
cầu ≥ số ghế", nên mô hình chạy **EM 5 vòng** để ước lượng phần khách bị từ chối. Chỉ chuyến
`COMPLETED` được học. Mô hình chỉ khớp lại khi lịch sử thay đổi; mở lại trang mà dữ liệu y nguyên thì
dùng lại kết quả cũ. Đọc sâu: **Bài 14**.

### Bước 4 — Admin mở màn Đề xuất tăng cường

`/admin/analytics/recommendation`. Màn này **không tự dự báo** và **không tự đặt luật**. Nó ghép ba thứ
đã có: dự báo (bước 3), bộ chọn xe/tài xế của `TripService`, và cổng kiểm tra luật [CODE
`RecommendationService`, roadmap §3].

**Mỗi chuyến thêm còn thiếu là một thẻ.** Khung cần N chuyến, đã có M chuyến chưa hủy, thì có N − M
thẻ. Trên mỗi thẻ: xe đề xuất, tài xế đề xuất, số khách kỳ vọng, **lượt đi kèm**, doanh thu, chi phí
và **lãi cả vòng**.

**Vì sao là "cả vòng"?** Xe tăng cường rời bến nhà thì phải quay về. Có bốn kiểu lượt đi kèm [CODE
`LoopLegKind`]:

| Kiểu | Khi nào | Ví dụ |
|---|---|---|
| Về ngay | Chuyến thêm rời bến nhà | Lên Đà Lạt 18:00 T7, về bằng khung 06:00 CN, gần như rỗng |
| Đưa xe tới | Chuyến thêm về bến nhà, mà ở bến xa không có xe rảnh | Một xe lên Đà Lạt 18:00 T7 gần như rỗng, để 12:00 CN chạy chuyến thêm về |
| Không cần | Xe đang đứng sẵn ở bến xa | Xe nhà đang rảnh ở Đà Lạt chạy chuyến thêm về |
| Giữ xe | Chuyến thêm đi và một chuyến thêm về sau đó của cùng cặp, chạy bằng một xe, một kíp; xe chờ ở bến xa | Ví dụ thật ngay dưới đây |

Thẻ xếp theo lãi cả vòng **giảm dần**. Thẻ nào đủ điều kiện thì xe và tài xế của nó được **giữ chỗ
tạm**, nên thẻ sau không chọn trùng. Cả danh sách là một kế hoạch chạy được cùng lúc. Thẻ **lỗ** vẫn
hiện (gắn nhãn "lỗ dự kiến"); chạy hay không là việc của Admin.

#### Ví dụ thật: vòng giữ xe #51616

Lúc đầu máy có **hai vòng riêng**, mỗi vòng có một lượt gần như rỗng:

- **#51610:** lên Đà Lạt 18:00 T7 28/11 (chuyến thêm), về 06:00 CN 29/11 (lượt về ngay, gần rỗng).
- **#51614:** lên Đà Lạt 18:00 T7 28/11 (lượt đưa xe tới, gần rỗng), về 12:00 CN 29/11 (chuyến thêm).

Hai vòng = bốn lượt chạy, hai lượt gần như rỗng. Tổng lãi hai vòng: **2,21 triệu**.

CT9 nhận ra: chỉ cần **một xe** lên chuyến thêm tối thứ Bảy, **chờ ở Đà Lạt**, rồi về bằng chuyến thêm
trưa Chủ nhật. Job rút #51610 và #51614, tạo **vòng giữ xe #51616**: xe **11A-111.11**, một tài xế,
không phụ xe (tuyến 6 giờ không bắt buộc).

```mermaid
gantt
    title Vòng giữ xe 51616, xe 11A-111.11
    dateFormat YYYY-MM-DD HH:mm
    axisFormat %d/%m %H:%M
    section Xe 11A-111.11
    Chạy Miền Đông lên Đà Lạt, chuyến thêm     :a1, 2026-11-28 18:00, 6h
    Đợi khung về sớm nhất 06h00                 :a2, after a1, 6h
    Chờ thêm (tính tiền chờ)                    :crit, a3, after a2, 6h
    Chạy Đà Lạt về Miền Đông, chuyến thêm       :a4, after a3, 6h
```

Đọc dòng thời gian:

- 18:00 T7 xe rời Miền Đông, 00:00 CN tới Đà Lạt.
- Khung về sớm nhất là **06:00 CN**: nếu "về ngay" thì xe đi lúc đó [CODE `LoopEconomics.earliestReturn`].
- Xe ở lại tới **12:00 CN**, tức **chờ thêm 6 giờ** so với về ngay. Chỉ 6 giờ này bị tính tiền chờ.
- 12:00 CN xe chạy chuyến thêm về, 18:00 CN tới Miền Đông.
- Tài xế lái 6 giờ ngày 28/11 và 6 giờ ngày 29/11, mỗi ngày dưới 8 giờ.

Tiền của vòng:

| Khoản | Phép tính | Tiền | Nguồn |
|---|---|---|---|
| Chi phí hai lượt | 2 × 2.100.000đ | 4.200.000đ | [CODE] |
| Tiền chờ | (333.000đ × 1 tài xế + 330.000đ) × 6 ÷ 24 | 165.750đ | [CODE] công thức CM-8 |
| **Lãi cả vòng** | do job tính | **6.174.074đ** | số thật |
| Doanh thu suy ngược | 6.174.074 + 4.200.000 + 165.750 | ≈ 10.539.824đ | [SUY LUẬN] |
| Số khách kỳ vọng của cả hai chuyến thêm | 10.539.824 ÷ 300.000đ | ≈ 35 khách | [SUY LUẬN], giả định giá 300.000đ |

So với hai vòng riêng: **6,17 triệu thay cho 2,21 triệu**. Phần lợi gần bằng hai lượt rỗng không phải
chạy (2 × 2,1 = 4,2 triệu), trừ 165.750đ tiền chờ.

Máy chỉ ghép khi lãi vòng giữ lớn hơn lãi hai vòng riêng [CODE `LoopEconomics.pairHolds`], và chờ tối
đa **7 ngày**. Luật gốc của chủ dự án (QĐ-25): giữ xe ở bến xa khi tiền chờ còn lại nhỏ hơn lợi ích
của việc chờ. Lợi ích tối đa là **2 × chi phí một chiều**, vì chờ đắt hơn mức đó thì cho xe về rỗng
rồi sau gửi xe khác lên còn rẻ hơn. Với Đà Lạt: 4,2 triệu ÷ 663.000đ/ngày ≈ 6,3 ngày chờ là hết lời.

### Bước 5 — Admin xem Kế hoạch cặp tuyến (tuỳ chọn)

`/admin/analytics/pair-plan`. Trang này **không tính gì mới**, chỉ sắp xếp lại chuyến đã có, thẻ đề
xuất và dự báo thành một bảng cho mỗi cặp, mỗi ngày: hai chiều đặt cạnh nhau ở mỗi giờ 06/12/18, mỗi xe
một hàng, chuyến thêm có dấu ★ kèm lượt đi kèm [CODE `PairPlanService`].

Câu hỏi của thầy hướng dẫn mà trang trả lời: **"nhìn vào là thấy chiều nào được tăng cường, xe lấy từ
đâu, đi rồi về thế nào, cả vòng lãi bao nhiêu"**. Với #51616, mục "xe được giữ ở bến xa" ghi xe
11A-111.11 chờ ở Đà Lạt ngày 29/11.

### Bước 6 — Admin thử What-if (tuỳ chọn)

`/admin/analytics/what-if`. Admin hỏi "nếu khách tăng 120% (hay giảm 70%) thì sao?". Máy nhân nhu cầu
dự báo với hệ số đó rồi tính lại: bao nhiêu khung đông, cần bao nhiêu chuyến thêm, đội xe có đủ không,
lãi bao nhiêu. Phép ghép vòng giữ xe giống hệt màn Đề xuất (CT9a).

What-if **chỉ ước lượng ở mức thống kê**. Nó cố ý không chạy lại bộ chọn xe trên một đội xe giả định,
vì đó là thay đổi rủi ro nhất mà roadmap đã loại (§3).

### Bước 7 — Admin duyệt

`/admin/trips/pending`. Hàng chờ có cả chuyến của **job đêm** (nhãn "🔁 Vòng dự báo #id") lẫn của **job
10 giây** và chuyến lịch thường lệ chưa có xe.

| Admin bấm | Điều xảy ra | Ví dụ thật |
|---|---|---|
| **Xác nhận** (chuyến máy đã chọn đủ xe và tài xế) | Cổng kiểm tra luật **chạy lại một lần nữa**, rồi **cả vòng** thành `ACTIVE`: mở bán, đóng dấu giờ mở bán | Xác nhận #51616: hai lượt `ACTIVE` |
| **Duyệt tay** (chuyến chưa có xe) | Admin chọn xe, tài xế, phụ xe trong dropdown; người ở bến khác có ghi chú; cổng kiểm tra rồi `ACTIVE` | Duyệt #51493 (Đà Lạt → Miền Đông 12:00 27/11) bằng xe .15 và tài xế 18, người duy nhất ở Đà Lạt rảnh giờ đó |
| **Từ chối cả vòng** | Mọi lượt thành `CANCELLED`. Máy hiểu là Admin đã nói "không" cho khung đó, nên **không đề xuất lại** | Từ chối #51618 (Cần Thơ): hai lượt `CANCELLED` |

Phân biệt hai kiểu "bỏ" [CODE `ForecastLoopService`]:

- **Máy tự rút** một vòng chưa ai duyệt khi dự báo giảm, hoặc khi chỉ còn dưới **72 giờ** (không kịp bán
  vé). Đó là **xoá mềm**, nên dự báo tăng lại thì khung vẫn được đề xuất lại.
- **Admin từ chối** thì là `CANCELLED`, và khung đó bị bỏ qua từ đó về sau.

Vì sao kiểm tra lại lúc xác nhận? Giữa đêm tạo vòng và sáng bấm duyệt, tài xế có thể đã bị xếp việc
khác, xe có thể đã vào xưởng. Chọn xong rồi kiểm tra lại là khuôn có từ trước trong
`confirmAutoAssignedTrip` (roadmap §3).

### Bước 8 — Vé bán ra, job 10 giây canh chừng

Chuyến `ACTIVE` đang mở bán. Vì chưa có cổng khách hàng, số vé được Admin gõ ở form sửa chuyến.

Mỗi **10 giây**, `TS.scanAndSuggestExtraTrips` xét từng khung đang bán. Nó tạo một chuyến tăng cường
khi **đủ cả năm điều kiện** [CODE]:

1. tổng vé ÷ tổng ghế của **cả khung** > **90%**;
2. chuyến chính chưa khởi hành;
3. còn ít nhất **72 giờ** tới giờ đi (kịp bán vé cho chuyến mới);
4. đã mở bán ít nhất **48 giờ** (tránh đợt vé ảo lúc mới mở), trừ khi đã ≥ **95%**;
5. khung chưa có chuyến tăng cường nào đang chờ duyệt.

Chuyến tạo ra đi **sau chuyến chính 30 phút**, ở `PENDING_APPROVAL`. Máy chọn một xe và một tài xế cho
**cả vòng đi và về** (LD-12, 2026-12-25) và đề xuất luôn lượt đi kèm; chọn không được thì để Admin chọn
tay. Chúng vào cùng Hàng chờ duyệt ở bước 7, mang nhãn "Vòng theo vé bán"; duyệt một lượt là duyệt cả vòng.

Ví dụ [SUY LUẬN — số minh hoạ]: khung 06:00 thứ Sáu Miền Đông → Vũng Tàu, xe Limousine 22 chỗ, đã bán
21 vé, còn 4 ngày, mới mở bán 30 giờ. 21 ÷ 22 = 95,5% ≥ 95%, nên bỏ qua điều kiện 48 giờ. Máy tạo
chuyến 06:30 đi Vũng Tàu và lượt 12:00 về Miền Đông, cùng một xe, chờ duyệt.

### Bước 9 — Ngày chạy: Bảng điều hành

`/admin/dispatch` chia chuyến 48 giờ tới thành ba nhóm: **đang chạy**, **trễ giờ** (tới giờ mà chưa
bấm xuất phát), **sắp khởi hành**. Mỗi chuyến có ba nút [CODE `DispatchController`]:

```mermaid
stateDiagram-v2
    [*] --> PENDING_APPROVAL: Job đêm, job 10 giây, lịch thiếu xe
    [*] --> ACTIVE: Lịch thường lệ, Admin tạo tay
    PENDING_APPROVAL --> ACTIVE: Admin Xác nhận hoặc Duyệt tay
    PENDING_APPROVAL --> CANCELLED: Admin Từ chối, hoặc quá giờ chưa duyệt
    ACTIVE --> DEPARTED: Nút Xuất phát
    ACTIVE --> CANCELLED: Nút Hủy
    DEPARTED --> COMPLETED: Nút Hoàn thành
    COMPLETED --> [*]
    CANCELLED --> [*]
```

- **Xuất phát** (`DEPARTED`): xe chuyển sang đang chạy.
- **Hoàn thành** (`COMPLETED`): xe về sẵn sàng, odometer cộng quãng đường tuyến.
- **Hủy** (`CANCELLED`): chuyến dừng bán; số vé đã bán được giữ nguyên.

Bảng điều hành **không có nút kích hoạt**: mọi đường tới `ACTIVE` từ chờ duyệt phải qua màn Duyệt, nơi
cổng kiểm tra luật chạy (lỗi #10). Các chuyển trạng thái do FSM trong `TS.updateTripStatus` kiểm, chỉ
cho đúng các mũi tên ở sơ đồ. Đọc sâu: **Bài 05**.

Nếu không ai bấm, bước "vận hành mô phỏng" của job đêm làm thay đêm hôm sau (bước 2).

Có sự cố dọc đường (hỏng xe, tai nạn…), Admin ghi ở `/admin/incidents` thay cho tài xế, vì app không có
cổng cho tài xế (roadmap §4).

### Bước 10 — Sau khi chạy: vòng khép lại

Một chuyến `COMPLETED` kéo theo ba việc:

- **Dự báo có thêm một quan sát.** Lần tới mở màn Dự báo, hay job đêm chạy, mô hình thấy lịch sử đổi và
  khớp lại. Đây là mũi tên từ E về F trên sơ đồ mục 2.
- **Km của xe tăng.** Gần mốc bảo trì thì lịch thường lệ tự đặt ngày bảo trì (bước 1). Màn **Đề xuất
  thay xe** xếp hạng xe nên thay trước theo điểm = 70% độ hao mòn (tổng km trọn đời, không phải km từ
  lần bảo trì cuối) + 30% độ tin cậy (số sự cố hỏng xe và tai nạn) [CODE `VehicleReplacementService`].
- **Giờ lái của tài xế** được tính vào ngày khởi hành. Màn **Đề xuất tài xế** gợi ý ai còn rảnh giờ.

Đêm sau, job đêm lại chạy. Vòng lặp tiếp tục.

---

## 5. Ai làm gì: máy hay Admin

| Việc | Máy tự làm | Admin phải làm |
|---|---|---|
| Khai báo bến, tuyến, xe, tài xế, tham số | | ✔ |
| Tạo lịch thường lệ lần đầu | | ✔ bấm "Tạo lịch" |
| Giữ lịch đủ 45 ngày | ✔ job đêm | |
| Dự báo nhu cầu | ✔ khi mở trang hoặc khi job đêm chạy | Chỉ xem |
| Lập chuyến tăng cường theo dự báo | ✔ job đêm, D+3…D+45, chỉ thẻ có lãi | Xác nhận / Từ chối |
| Rút vòng khi dự báo giảm hoặc quá hạn duyệt | ✔ | |
| Bắt khung bán vé bất ngờ quá nhanh | ✔ job 10 giây | Xác nhận / Duyệt tay / Từ chối |
| Chọn xe, tài xế | ✔ đề xuất sẵn | Có thể chọn khác ở màn Duyệt |
| Kiểm tra luật | ✔ mọi cửa, và lại lúc duyệt | |
| Xuất phát / Hoàn thành / Hủy | ✔ vận hành mô phỏng, đêm hôm sau | ✔ Bảng điều hành |
| Ghi sự cố | | ✔ |

**Máy không bao giờ tự mở bán một chuyến tăng cường.** Chuyến tăng cường nào cũng qua tay Admin. Chỉ
chuyến thường lệ mới được máy mở bán thẳng, vì đó là lịch cố định của nhà xe.

---

## 6. Bảng con số mốc (để nhớ khi bảo vệ)

| Con số | Ý nghĩa | Chỗ trong code |
|---|---|---|
| 06:00, 12:00, 18:00 | Giờ chạy thường lệ, cả hai chiều | `RegularTimetable.DEPARTURE_HOURS` |
| 45 ngày | Tầm lên lịch: lịch thường lệ, thẻ đề xuất, What-if, vòng dự báo | `ForecastService.FORECAST_HORIZON_DAYS` |
| 90 ngày | Biểu đồ xem trước trên màn Dự báo | `ForecastService.PREVIEW_DAYS` |
| 28 ngày | Số ngày quan sát tối thiểu để một khung được dự báo | `ForecastService.MIN_OBSERVED_DAYS` |
| > 90% | Ngưỡng "đông", một định nghĩa cho cả vé thật lẫn dự báo | `Trip.exceedsReinforcementThreshold`, `ForecastService.isHot` |
| max(2, ⌈d ÷ ghế⌉) | Số chuyến một khung đông cần | `ForecastService.tripsNeeded` |
| 72 giờ | Hạn tạo chuyến thêm; hạn duyệt vòng dự báo (D+3) | `TripService.MIN_HOURS_BEFORE_DEPARTURE` |
| 48 giờ / 95% | Job 10 giây: phải mở bán đủ lâu, trừ khi đã rất đông | `MIN_SALE_OPEN_HOURS`, `INSTANT_HOT_THRESHOLD` |
| +30 phút | Giờ đi của chuyến tăng cường do job 10 giây tạo | `TripService.createExtraTrip` |
| 8 giờ/ngày | Giờ lái tối đa của một tài xế; chuyến trên 8 giờ cần phụ xe | `TripService`, `LoopEconomics.MAX_DAILY_DRIVING_HOURS` |
| 30 phút / 1 giờ | Nghỉ tối thiểu của người / thời gian chuẩn bị xe giữa hai chuyến | `MIN_REST_BETWEEN_TRIPS_MINUTES`, `BUS_PREP_BUFFER_HOURS` |
| 01:00 | Giờ hẹn của job đêm | `dispatch.nightly.cron` |
| 7 ngày | Lịch sử cũ hơn chừng này thì job đêm không tự tạo vòng | `ForecastLoopService.MAX_STALE_DAYS` |
| 7 ngày | Thời gian giữ xe ở bến xa tối đa (3 cặp ngắn) | `LoopEconomics.MAX_HOLD_DAYS` |
| 46 ngày | Trần một lần bấm "Tạo lịch": hôm nay cộng 45 ngày | `RegularTimetableService.MAX_DAYS` |
| 5 vòng | Số vòng EM của mô hình dự báo | `SlotDemandModel.EM_ROUNDS` |

---

## 7. Cạm bẫy và giới hạn phải nói rõ

- **Mở app là ghi vào DB.** Từ CT8, mỗi lần app khởi động job đêm chạy bù: đóng chuyến, thêm lịch, tạo
  hoặc rút vòng. Muốn mở app chỉ để xem trên DB thật thì chạy với `-Ddispatch.nightly.enabled=false`.
- **App tắt hơn 7 ngày** thì lịch sử cũ quá 7 ngày, job đêm thôi tự tạo vòng (chỉ rút theo hạn duyệt)
  cho tới khi dữ liệu được bổ sung (CM-10).
- **Số khách là mô phỏng**, cả lịch sử lẫn vé mà job đêm điền. Sai số tự chấm 16,5% là sai số trên dữ
  liệu mô phỏng.
- **Lãi trên thẻ là kỳ vọng**, tính theo phân phối nhu cầu của mô hình, không phải số vé chắc chắn
  bán được.
- **What-if và Đề xuất lệch nhau 212.985đ** trên DB thật ở mức 100%. Đã truy ra: màn Đề xuất tính khách
  tràn theo số ghế của xe được chọn, What-if theo xe chuẩn (giới hạn đã ghi ở QĐ-22). Đề xuất đóng như
  một giới hạn đã biết (CM-36) đang chờ chủ dự án chốt.
- **Không có đăng nhập, không có cổng khách hàng, không có cổng tài xế.** Đều là phạm vi đã loại hoặc
  chưa làm (roadmap §4, Phase 9).

---

## 8. Đọc tiếp

| Muốn hiểu sâu | Bài |
|---|---|
| Spring MVC, controller, service, repository là gì | 00a, 00b |
| Xe, bến, tuyến, tài xế | 01, 02, 03, 04 |
| Vòng đời chuyến (FSM) và trạng thái xe | 05 |
| Cổng kiểm tra luật (8 giờ lái, bằng lái, bảo trì, vị trí) | 06 |
| Mô hình dự báo, tính tay | 14 |
| Job 10 giây, màn Duyệt, Bảng điều hành, Đề xuất, What-if | 08, 09, 10, 17, 18 (chưa viết) |
| Lý do của từng quyết định | `docs/development/forecast_decisions.md`, `route_pairs_decisions.md` |
