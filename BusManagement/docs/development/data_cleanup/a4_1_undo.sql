-- A4, phần 1: HOÀN TÁC a4_1_apply.sql. Mỗi câu chỉ trả lại dòng còn đúng giá trị mới.
SET NAMES utf8mb4;
START TRANSACTION;

-- 1. Tên tài xế, phụ xe
UPDATE users SET full_name = 'TX R?nh 0h (A1) - edit name' WHERE id = 2 AND full_name = 'Adam Baker';
UPDATE users SET full_name = 'TX Rảnh 0h (A2)' WHERE id = 3 AND full_name = 'Brian Cole';
UPDATE users SET full_name = 'TX Rảnh 0h (A3)' WHERE id = 4 AND full_name = 'Charles Dean';
UPDATE users SET full_name = 'TX Rảnh 0h (A4)' WHERE id = 5 AND full_name = 'Daniel Evans';
UPDATE users SET full_name = 'TX Rảnh 0h (A5)' WHERE id = 6 AND full_name = 'Edward Foster';
UPDATE users SET full_name = 'TX Rảnh 0h (A6)' WHERE id = 7 AND full_name = 'Frank Gibson';
UPDATE users SET full_name = 'TX Rảnh 0h (A7)' WHERE id = 8 AND full_name = 'Grace Harris';
UPDATE users SET full_name = 'TX Rảnh 0h (A8)' WHERE id = 9 AND full_name = 'Henry Irving';
UPDATE users SET full_name = 'TX Rảnh 0h (A9)' WHERE id = 10 AND full_name = 'Ian Jackson';
UPDATE users SET full_name = 'TX Rảnh 0h (A10)' WHERE id = 11 AND full_name = 'Jack Kelly';
UPDATE users SET full_name = 'TX Rảnh 0h (A11)' WHERE id = 12 AND full_name = 'Kevin Lambert';
UPDATE users SET full_name = 'TX Rảnh 0h (A12)' WHERE id = 13 AND full_name = 'Liam Mason';
UPDATE users SET full_name = 'TX Rảnh 0h (A13)' WHERE id = 14 AND full_name = 'Martha Nolan';
UPDATE users SET full_name = 'TX Rảnh 0h (A14)' WHERE id = 15 AND full_name = 'Nathan Owens';
UPDATE users SET full_name = 'TX Rảnh 0h (A15)' WHERE id = 16 AND full_name = 'Oliver Parker';
UPDATE users SET full_name = 'TX Rảnh 0h (A16)' WHERE id = 17 AND full_name = 'Peter Quinn';
UPDATE users SET full_name = 'TX Rảnh 0h (A17)' WHERE id = 18 AND full_name = 'Robert Russell';
UPDATE users SET full_name = 'TX Rảnh 0h (A18)' WHERE id = 19 AND full_name = 'Samuel Turner';
UPDATE users SET full_name = 'TX Rảnh 0h (A19)' WHERE id = 20 AND full_name = 'Thomas Underwood';
UPDATE users SET full_name = 'TX Rảnh 0h (A20)' WHERE id = 21 AND full_name = 'Victoria Vance';
UPDATE users SET full_name = 'TX Đã lái 4h' WHERE id = 22 AND full_name = 'William Webb';
UPDATE users SET full_name = 'TX Đã lái 6h' WHERE id = 23 AND full_name = 'Aaron York';
UPDATE users SET full_name = 'TX Đã lái 7h' WHERE id = 24 AND full_name = 'Benjamin Shaw';
UPDATE users SET full_name = 'TX Đã lái 1h' WHERE id = 25 AND full_name = 'Calvin Price';
UPDATE users SET full_name = 'TX Đã lái 2h' WHERE id = 26 AND full_name = 'David Miller';
UPDATE users SET full_name = 'TX Đã lái 3h' WHERE id = 27 AND full_name = 'Erica Palmer';
UPDATE users SET full_name = 'TX Đã lái 5h' WHERE id = 28 AND full_name = 'Felix Morgan';
UPDATE users SET full_name = 'TX Đã lái 8h' WHERE id = 29 AND full_name = 'Gordon Hayes';
UPDATE users SET full_name = 'TX Sát 8h (7.9h)' WHERE id = 30 AND full_name = 'Harold Fisher';
UPDATE users SET full_name = 'TX Quá 8h (9h)' WHERE id = 31 AND full_name = 'Isaac Porter';
UPDATE users SET full_name = 'TX Quá 8h (10h)' WHERE id = 32 AND full_name = 'Jason Reed';
UPDATE users SET full_name = 'TX Quá 8h (11h)' WHERE id = 33 AND full_name = 'Alex John';
UPDATE users SET full_name = 'TX Bị Khóa' WHERE id = 34 AND full_name = 'Kenneth Wood';
UPDATE users SET full_name = 'TX Bằng Lái Sắp Hết' WHERE id = 35 AND full_name = 'Leonard Stone';
UPDATE users SET full_name = 'TX Bằng Lái Đã Hết' WHERE id = 36 AND full_name = 'Michael Grant';
UPDATE users SET full_name = 'TX Mới 0 Năm KN' WHERE id = 37 AND full_name = 'Nora Bennett';

-- 2. Giờ lái giả
UPDATE drivers SET total_driving_hours24h = 4 WHERE user_id = 22 AND total_driving_hours24h = 0;
UPDATE drivers SET total_driving_hours24h = 6 WHERE user_id = 23 AND total_driving_hours24h = 0;
UPDATE drivers SET total_driving_hours24h = 7 WHERE user_id = 24 AND total_driving_hours24h = 0;
UPDATE drivers SET total_driving_hours24h = 1 WHERE user_id = 25 AND total_driving_hours24h = 0;
UPDATE drivers SET total_driving_hours24h = 2 WHERE user_id = 26 AND total_driving_hours24h = 0;
UPDATE drivers SET total_driving_hours24h = 3 WHERE user_id = 27 AND total_driving_hours24h = 0;
UPDATE drivers SET total_driving_hours24h = 5 WHERE user_id = 28 AND total_driving_hours24h = 0;
UPDATE drivers SET total_driving_hours24h = 8 WHERE user_id = 29 AND total_driving_hours24h = 0;
UPDATE drivers SET total_driving_hours24h = 7.9 WHERE user_id = 30 AND total_driving_hours24h = 0;
UPDATE drivers SET total_driving_hours24h = 9 WHERE user_id = 31 AND total_driving_hours24h = 0;
UPDATE drivers SET total_driving_hours24h = 10 WHERE user_id = 32 AND total_driving_hours24h = 0;
UPDATE drivers SET total_driving_hours24h = 11 WHERE user_id = 33 AND total_driving_hours24h = 0;
UPDATE drivers SET total_driving_hours24h = 2 WHERE user_id = 35 AND total_driving_hours24h = 0;

-- 3. Số bằng lái
UPDATE drivers SET license_number = 'B2-010' WHERE user_id = 22 AND license_number = 'B2-031';
UPDATE drivers SET license_number = 'B2-011' WHERE user_id = 23 AND license_number = 'B2-032';
UPDATE drivers SET license_number = 'B2-012' WHERE user_id = 24 AND license_number = 'B2-033';
UPDATE drivers SET license_number = 'B2-002' WHERE user_id = 26 AND license_number = 'B2-034';
UPDATE drivers SET license_number = 'B2-003' WHERE user_id = 27 AND license_number = 'B2-035';
UPDATE drivers SET license_number = 'B2-004' WHERE user_id = 28 AND license_number = 'B2-036';
UPDATE drivers SET license_number = 'B2-006' WHERE user_id = 29 AND license_number = 'B2-037';
UPDATE drivers SET license_number = 'B2-020' WHERE user_id = 30 AND license_number = 'B2-038';

-- 4. Hiện lại các chuyến đã ẩn
UPDATE trips SET is_deleted = 0 WHERE id IN (6, 9, 13, 2535, 3340, 3492, 3493, 11, 14) AND is_deleted = 1;

-- 4b. Trả #51908 về đang bán, trừ lại km đã cộng cho xe
UPDATE trips t JOIN buses b ON b.id = t.bus_id JOIN routes r ON r.id = t.route_id
  SET t.status = 'ACTIVE', b.odometer = b.odometer - r.distance_km
  WHERE t.id = 51908 AND t.route_id = 11 AND t.status = 'COMPLETED' AND t.is_deleted = 0;

-- 5. Tuyến thử và bến thử
INSERT IGNORE INTO stations (id, station_name, address) VALUES (8, 'A', 'aaa');
INSERT IGNORE INTO stations (id, station_name, address) VALUES (9, 'b', 'bbbb');
INSERT IGNORE INTO stations (id, station_name, address) VALUES (10, 'c', 'ccc');
INSERT IGNORE INTO stations (id, station_name, address) VALUES (11, 'd', 'ddd');
INSERT IGNORE INTO routes (id, distance_km, estimated_duration, suitable_bus_type_id, holiday_flow) VALUES (9, 4500, 4500, 2, NULL);
INSERT IGNORE INTO route_stations (route_id, station_id, stop_order) VALUES (9, 8, 1), (9, 9, 2), (9, 10, 3), (9, 11, 4);

COMMIT;
