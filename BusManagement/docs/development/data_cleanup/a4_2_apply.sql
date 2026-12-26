-- A4, phần 2 (NGOÀI danh sách bạn giao, tách riêng để bạn chọn): tên thử của xe và chữ gõ thử trong sự cố.
-- Hoàn tác: a4_2_undo.sql. Trạng thái, odometer, lịch chạy và số lần sự cố của xe giữ nguyên.
SET NAMES utf8mb4;
START TRANSACTION;

-- 1. Biển số và hãng xe
UPDATE buses SET license_plate = '29A-001.01', brand = 'Thaco' WHERE id = 1 AND license_plate = '29A-001.01' AND brand = 'Thaco-M?i';
UPDATE buses SET license_plate = '29A-001.02', brand = 'Thaco' WHERE id = 2 AND license_plate = '29A-001.02' AND brand = 'Thaco-Mới';
UPDATE buses SET license_plate = '29A-001.03', brand = 'Thaco' WHERE id = 3 AND license_plate = '29A-001.03' AND brand = 'Thaco-Mới';
UPDATE buses SET license_plate = '29A-001.04', brand = 'Thaco' WHERE id = 4 AND license_plate = '29A-001.04' AND brand = 'Thaco-Mới';
UPDATE buses SET license_plate = '29A-001.05', brand = 'Thaco' WHERE id = 5 AND license_plate = '29A-001.05' AND brand = 'Thaco-Mới';
UPDATE buses SET license_plate = '29A-001.06', brand = 'Thaco' WHERE id = 6 AND license_plate = '29A-001.06' AND brand = 'Thaco-Mới6';
UPDATE buses SET license_plate = '29A-001.07', brand = 'Thaco' WHERE id = 7 AND license_plate = '29A-001.07' AND brand = 'Thaco-Mới7';
UPDATE buses SET license_plate = '29A-001.08', brand = 'Thaco' WHERE id = 8 AND license_plate = '29A-001.08' AND brand = 'Thaco-Mới8';
UPDATE buses SET license_plate = '29A-001.09', brand = 'Thaco' WHERE id = 9 AND license_plate = '29A-001.09' AND brand = 'Thaco-Mới9';
UPDATE buses SET license_plate = '29A-001.10', brand = 'Thaco' WHERE id = 10 AND license_plate = '29A-001.10' AND brand = 'Thaco-Mới10';
UPDATE buses SET license_plate = '29A-001.11', brand = 'Thaco' WHERE id = 11 AND license_plate = '29A-001.11' AND brand = 'Thaco-Mới11';
UPDATE buses SET license_plate = '29A-001.12', brand = 'Thaco' WHERE id = 12 AND license_plate = '29A-001.12' AND brand = 'Thaco-Mới12';
UPDATE buses SET license_plate = '29A-001.14', brand = 'Thaco' WHERE id = 14 AND license_plate = '29A-001.14' AND brand = 'Thaco-Mới14';
UPDATE buses SET license_plate = '29A-001.15', brand = 'Thaco' WHERE id = 15 AND license_plate = '29A-001.15' AND brand = 'Thaco-Mới15';
UPDATE buses SET license_plate = '51B-001.16', brand = 'Thaco' WHERE id = 16 AND license_plate = '51B-SAT.BT' AND brand = 'Xe Sát Bảo Trì';
UPDATE buses SET license_plate = '51B-001.17', brand = 'Thaco' WHERE id = 17 AND license_plate = '51B-QUA.BT' AND brand = 'Xe Quá Bảo Trì';
UPDATE buses SET license_plate = '51B-001.18', brand = 'Thaco' WHERE id = 18 AND license_plate = '51B-SUA.XE' AND brand = 'Xe Đang Sửa';
UPDATE buses SET license_plate = '51B-001.19', brand = 'Thaco' WHERE id = 19 AND license_plate = '51B-DAG.CH' AND brand = 'Xe Đang Chạy';
UPDATE buses SET license_plate = '51B-001.20', brand = 'Thaco' WHERE id = 20 AND license_plate = '51B-MOI.00' AND brand = 'Xe Mới Tinh';
UPDATE buses SET license_plate = '11A-111.11', brand = 'Thaco' WHERE id = 23 AND license_plate = '11A-111.11' AND brand = 'Giang';
UPDATE buses SET license_plate = '51B-001.32', brand = 'Thaco' WHERE id = 32 AND license_plate = '12345.123' AND brand = 'test';

-- 2. Chữ gõ thử trong mô tả sự cố; loại sự cố (hỏng xe) giữ nguyên
UPDATE incidents SET description = 'Xe hỏng' WHERE id = 9 AND description = 'sâsaas';
UPDATE incidents SET description = 'Xe hỏng' WHERE id = 13 AND description = 'break';
UPDATE incidents SET description = 'Xe hỏng' WHERE id = 19 AND description = 'xxxxxxxx';

COMMIT;
