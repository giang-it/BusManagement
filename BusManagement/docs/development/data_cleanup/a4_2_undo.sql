-- A4, phần 2: HOÀN TÁC a4_2_apply.sql.
SET NAMES utf8mb4;
START TRANSACTION;

-- 1. Biển số và hãng xe
UPDATE buses SET license_plate = '29A-001.01', brand = 'Thaco-M?i' WHERE id = 1 AND license_plate = '29A-001.01' AND brand = 'Thaco';
UPDATE buses SET license_plate = '29A-001.02', brand = 'Thaco-Mới' WHERE id = 2 AND license_plate = '29A-001.02' AND brand = 'Thaco';
UPDATE buses SET license_plate = '29A-001.03', brand = 'Thaco-Mới' WHERE id = 3 AND license_plate = '29A-001.03' AND brand = 'Thaco';
UPDATE buses SET license_plate = '29A-001.04', brand = 'Thaco-Mới' WHERE id = 4 AND license_plate = '29A-001.04' AND brand = 'Thaco';
UPDATE buses SET license_plate = '29A-001.05', brand = 'Thaco-Mới' WHERE id = 5 AND license_plate = '29A-001.05' AND brand = 'Thaco';
UPDATE buses SET license_plate = '29A-001.06', brand = 'Thaco-Mới6' WHERE id = 6 AND license_plate = '29A-001.06' AND brand = 'Thaco';
UPDATE buses SET license_plate = '29A-001.07', brand = 'Thaco-Mới7' WHERE id = 7 AND license_plate = '29A-001.07' AND brand = 'Thaco';
UPDATE buses SET license_plate = '29A-001.08', brand = 'Thaco-Mới8' WHERE id = 8 AND license_plate = '29A-001.08' AND brand = 'Thaco';
UPDATE buses SET license_plate = '29A-001.09', brand = 'Thaco-Mới9' WHERE id = 9 AND license_plate = '29A-001.09' AND brand = 'Thaco';
UPDATE buses SET license_plate = '29A-001.10', brand = 'Thaco-Mới10' WHERE id = 10 AND license_plate = '29A-001.10' AND brand = 'Thaco';
UPDATE buses SET license_plate = '29A-001.11', brand = 'Thaco-Mới11' WHERE id = 11 AND license_plate = '29A-001.11' AND brand = 'Thaco';
UPDATE buses SET license_plate = '29A-001.12', brand = 'Thaco-Mới12' WHERE id = 12 AND license_plate = '29A-001.12' AND brand = 'Thaco';
UPDATE buses SET license_plate = '29A-001.14', brand = 'Thaco-Mới14' WHERE id = 14 AND license_plate = '29A-001.14' AND brand = 'Thaco';
UPDATE buses SET license_plate = '29A-001.15', brand = 'Thaco-Mới15' WHERE id = 15 AND license_plate = '29A-001.15' AND brand = 'Thaco';
UPDATE buses SET license_plate = '51B-SAT.BT', brand = 'Xe Sát Bảo Trì' WHERE id = 16 AND license_plate = '51B-001.16' AND brand = 'Thaco';
UPDATE buses SET license_plate = '51B-QUA.BT', brand = 'Xe Quá Bảo Trì' WHERE id = 17 AND license_plate = '51B-001.17' AND brand = 'Thaco';
UPDATE buses SET license_plate = '51B-SUA.XE', brand = 'Xe Đang Sửa' WHERE id = 18 AND license_plate = '51B-001.18' AND brand = 'Thaco';
UPDATE buses SET license_plate = '51B-DAG.CH', brand = 'Xe Đang Chạy' WHERE id = 19 AND license_plate = '51B-001.19' AND brand = 'Thaco';
UPDATE buses SET license_plate = '51B-MOI.00', brand = 'Xe Mới Tinh' WHERE id = 20 AND license_plate = '51B-001.20' AND brand = 'Thaco';
UPDATE buses SET license_plate = '11A-111.11', brand = 'Giang' WHERE id = 23 AND license_plate = '11A-111.11' AND brand = 'Thaco';
UPDATE buses SET license_plate = '12345.123', brand = 'test' WHERE id = 32 AND license_plate = '51B-001.32' AND brand = 'Thaco';

-- 2. Mô tả sự cố
UPDATE incidents SET description = 'sâsaas' WHERE id = 9 AND description = 'Xe hỏng';
UPDATE incidents SET description = 'break' WHERE id = 13 AND description = 'Xe hỏng';
UPDATE incidents SET description = 'xxxxxxxx' WHERE id = 19 AND description = 'Xe hỏng';

COMMIT;
