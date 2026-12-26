-- A4, phần 1: dọn dữ liệu thử (tên người, giờ lái giả, số bằng trùng, chuyến và tuyến thử).
-- Giải thích, bảng đổi tên và lệnh chạy: a4_data_cleanup.md. Hoàn tác: a4_1_undo.sql.
-- Tắt ứng dụng và sao lưu trước khi chạy. Mỗi câu chỉ đổi dòng còn đúng giá trị cũ, nên chạy lại bao nhiêu lần cũng không đổi gì thêm,
-- và không đè lên giá trị bạn đã tự sửa sau ngày 2026-12-26.
SET NAMES utf8mb4;
START TRANSACTION;

-- 1. Tên tài xế, phụ xe (id, username và lịch chạy giữ nguyên)
UPDATE users SET full_name = 'Adam Baker' WHERE id = 2 AND full_name = 'TX R?nh 0h (A1) - edit name';
UPDATE users SET full_name = 'Brian Cole' WHERE id = 3 AND full_name = 'TX Rảnh 0h (A2)';
UPDATE users SET full_name = 'Charles Dean' WHERE id = 4 AND full_name = 'TX Rảnh 0h (A3)';
UPDATE users SET full_name = 'Daniel Evans' WHERE id = 5 AND full_name = 'TX Rảnh 0h (A4)';
UPDATE users SET full_name = 'Edward Foster' WHERE id = 6 AND full_name = 'TX Rảnh 0h (A5)';
UPDATE users SET full_name = 'Frank Gibson' WHERE id = 7 AND full_name = 'TX Rảnh 0h (A6)';
UPDATE users SET full_name = 'Grace Harris' WHERE id = 8 AND full_name = 'TX Rảnh 0h (A7)';
UPDATE users SET full_name = 'Henry Irving' WHERE id = 9 AND full_name = 'TX Rảnh 0h (A8)';
UPDATE users SET full_name = 'Ian Jackson' WHERE id = 10 AND full_name = 'TX Rảnh 0h (A9)';
UPDATE users SET full_name = 'Jack Kelly' WHERE id = 11 AND full_name = 'TX Rảnh 0h (A10)';
UPDATE users SET full_name = 'Kevin Lambert' WHERE id = 12 AND full_name = 'TX Rảnh 0h (A11)';
UPDATE users SET full_name = 'Liam Mason' WHERE id = 13 AND full_name = 'TX Rảnh 0h (A12)';
UPDATE users SET full_name = 'Martha Nolan' WHERE id = 14 AND full_name = 'TX Rảnh 0h (A13)';
UPDATE users SET full_name = 'Nathan Owens' WHERE id = 15 AND full_name = 'TX Rảnh 0h (A14)';
UPDATE users SET full_name = 'Oliver Parker' WHERE id = 16 AND full_name = 'TX Rảnh 0h (A15)';
UPDATE users SET full_name = 'Peter Quinn' WHERE id = 17 AND full_name = 'TX Rảnh 0h (A16)';
UPDATE users SET full_name = 'Robert Russell' WHERE id = 18 AND full_name = 'TX Rảnh 0h (A17)';
UPDATE users SET full_name = 'Samuel Turner' WHERE id = 19 AND full_name = 'TX Rảnh 0h (A18)';
UPDATE users SET full_name = 'Thomas Underwood' WHERE id = 20 AND full_name = 'TX Rảnh 0h (A19)';
UPDATE users SET full_name = 'Victoria Vance' WHERE id = 21 AND full_name = 'TX Rảnh 0h (A20)';
UPDATE users SET full_name = 'William Webb' WHERE id = 22 AND full_name = 'TX Đã lái 4h';
UPDATE users SET full_name = 'Aaron York' WHERE id = 23 AND full_name = 'TX Đã lái 6h';
UPDATE users SET full_name = 'Benjamin Shaw' WHERE id = 24 AND full_name = 'TX Đã lái 7h';
UPDATE users SET full_name = 'Calvin Price' WHERE id = 25 AND full_name = 'TX Đã lái 1h';
UPDATE users SET full_name = 'David Miller' WHERE id = 26 AND full_name = 'TX Đã lái 2h';
UPDATE users SET full_name = 'Erica Palmer' WHERE id = 27 AND full_name = 'TX Đã lái 3h';
UPDATE users SET full_name = 'Felix Morgan' WHERE id = 28 AND full_name = 'TX Đã lái 5h';
UPDATE users SET full_name = 'Gordon Hayes' WHERE id = 29 AND full_name = 'TX Đã lái 8h';
UPDATE users SET full_name = 'Harold Fisher' WHERE id = 30 AND full_name = 'TX Sát 8h (7.9h)';
UPDATE users SET full_name = 'Isaac Porter' WHERE id = 31 AND full_name = 'TX Quá 8h (9h)';
UPDATE users SET full_name = 'Jason Reed' WHERE id = 32 AND full_name = 'TX Quá 8h (10h)';
UPDATE users SET full_name = 'Alex John' WHERE id = 33 AND full_name = 'TX Quá 8h (11h)';
UPDATE users SET full_name = 'Kenneth Wood' WHERE id = 34 AND full_name = 'TX Bị Khóa';
UPDATE users SET full_name = 'Leonard Stone' WHERE id = 35 AND full_name = 'TX Bằng Lái Sắp Hết';
UPDATE users SET full_name = 'Michael Grant' WHERE id = 36 AND full_name = 'TX Bằng Lái Đã Hết';
UPDATE users SET full_name = 'Nora Bennett' WHERE id = 37 AND full_name = 'TX Mới 0 Năm KN';

-- 2. Giờ lái giả (chỉ cộng cho ngày hôm nay, không màn hình nào giải thích được) về 0
UPDATE drivers SET total_driving_hours24h = 0 WHERE user_id = 22 AND total_driving_hours24h = 4;
UPDATE drivers SET total_driving_hours24h = 0 WHERE user_id = 23 AND total_driving_hours24h = 6;
UPDATE drivers SET total_driving_hours24h = 0 WHERE user_id = 24 AND total_driving_hours24h = 7;
UPDATE drivers SET total_driving_hours24h = 0 WHERE user_id = 25 AND total_driving_hours24h = 1;
UPDATE drivers SET total_driving_hours24h = 0 WHERE user_id = 26 AND total_driving_hours24h = 2;
UPDATE drivers SET total_driving_hours24h = 0 WHERE user_id = 27 AND total_driving_hours24h = 3;
UPDATE drivers SET total_driving_hours24h = 0 WHERE user_id = 28 AND total_driving_hours24h = 5;
UPDATE drivers SET total_driving_hours24h = 0 WHERE user_id = 29 AND total_driving_hours24h = 8;
UPDATE drivers SET total_driving_hours24h = 0 WHERE user_id = 30 AND total_driving_hours24h = 7.9;
UPDATE drivers SET total_driving_hours24h = 0 WHERE user_id = 31 AND total_driving_hours24h = 9;
UPDATE drivers SET total_driving_hours24h = 0 WHERE user_id = 32 AND total_driving_hours24h = 10;
UPDATE drivers SET total_driving_hours24h = 0 WHERE user_id = 33 AND total_driving_hours24h = 11;
UPDATE drivers SET total_driving_hours24h = 0 WHERE user_id = 35 AND total_driving_hours24h = 2;

-- 3. Số bằng mới cho người thứ hai của mỗi cặp trùng
UPDATE drivers SET license_number = 'B2-031' WHERE user_id = 22 AND license_number = 'B2-010';
UPDATE drivers SET license_number = 'B2-032' WHERE user_id = 23 AND license_number = 'B2-011';
UPDATE drivers SET license_number = 'B2-033' WHERE user_id = 24 AND license_number = 'B2-012';
UPDATE drivers SET license_number = 'B2-034' WHERE user_id = 26 AND license_number = 'B2-002';
UPDATE drivers SET license_number = 'B2-035' WHERE user_id = 27 AND license_number = 'B2-003';
UPDATE drivers SET license_number = 'B2-036' WHERE user_id = 28 AND license_number = 'B2-004';
UPDATE drivers SET license_number = 'B2-037' WHERE user_id = 29 AND license_number = 'B2-006';
UPDATE drivers SET license_number = 'B2-038' WHERE user_id = 30 AND license_number = 'B2-020';

-- 4. Ẩn (xóa mềm) chuyến của các tuyến ngoài ba cặp. Giữ lại #1 và #12: sự cố #9, #14 trỏ tới hai chuyến đó.
UPDATE trips SET is_deleted = 1 WHERE id IN (6, 9, 13, 2535, 3340, 3492, 3493, 11, 14) AND is_deleted = 0;

-- 4b. Chuyến #51908 (Vũng Tàu - Miền Đông, 01:25 ngày 19/12) là lượt về của #51907 đã hoàn thành: ghi hoàn thành như nút trên
--     Bảng điều hành (cộng km của tuyến vào xe), không ẩn, vì ẩn thì hệ thống tưởng xe và tài xế còn ở Vũng Tàu.
UPDATE trips t JOIN buses b ON b.id = t.bus_id JOIN routes r ON r.id = t.route_id
  SET t.status = 'COMPLETED', b.odometer = b.odometer + r.distance_km
  WHERE t.id = 51908 AND t.route_id = 11 AND t.status = 'ACTIVE' AND t.is_deleted = 0;

-- 5. Xóa tuyến thử #9 (A > b > c > d) và bốn bến thử #8-#11: không chuyến nào (kể cả đã xóa mềm), vé, xe hay tài xế nào trỏ tới.
--    Có gì trỏ tới thì các câu dưới không xóa gì.
DELETE FROM route_stations WHERE route_id = 9 AND station_id IN (8, 9, 10, 11)
  AND NOT EXISTS (SELECT 1 FROM trips t WHERE t.route_id = 9) AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.route_id = 9);
DELETE FROM routes WHERE id = 9 AND distance_km = 4500 AND NOT EXISTS (SELECT 1 FROM route_stations rs WHERE rs.route_id = routes.id)
  AND NOT EXISTS (SELECT 1 FROM trips t WHERE t.route_id = routes.id) AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.route_id = routes.id);
DELETE FROM stations WHERE id IN (8, 9, 10, 11) AND station_name IN ('A', 'b', 'c', 'd')
  AND NOT EXISTS (SELECT 1 FROM route_stations rs WHERE rs.station_id = stations.id)
  AND NOT EXISTS (SELECT 1 FROM buses b WHERE b.home_station_id = stations.id)
  AND NOT EXISTS (SELECT 1 FROM drivers d WHERE d.home_station_id = stations.id);

COMMIT;
