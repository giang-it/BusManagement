-- A4: chỉ ĐỌC. Chạy trước và sau a4_1_apply.sql để so.
SET NAMES utf8mb4;
SELECT 'ten kieu du lieu thu (TX ...)' AS muc, COUNT(*) AS so FROM users WHERE full_name LIKE 'TX %'
UNION ALL SELECT 'ten trung nhau', COUNT(*) FROM (SELECT full_name FROM users GROUP BY full_name HAVING COUNT(*) > 1) x
UNION ALL SELECT 'so bang trung nhau', COUNT(*) FROM (SELECT license_number FROM drivers GROUP BY license_number HAVING COUNT(*) > 1) x
UNION ALL SELECT 'nguoi co gio lai gia', COUNT(*) FROM drivers WHERE total_driving_hours24h > 0
UNION ALL SELECT 'nguoi dang bi khoa', COUNT(*) FROM drivers WHERE is_active = 0
UNION ALL SELECT 'nguoi da het bang', COUNT(*) FROM drivers WHERE license_expiry_date < CURDATE()
UNION ALL SELECT 'chuyen dang ban da qua gio den', COUNT(*) FROM trips WHERE is_deleted = 0 AND status = 'ACTIVE' AND arrival_time_expected < NOW() - INTERVAL 1 DAY
UNION ALL SELECT 'tuyen thu, ben thu', (SELECT COUNT(*) FROM routes WHERE id = 9) + (SELECT COUNT(*) FROM stations WHERE station_name IN ('A', 'b', 'c', 'd'));
SELECT route_id, is_deleted AS da_an, COUNT(*) AS so_chuyen FROM trips WHERE route_id NOT IN (2, 5, 10, 11, 12, 13) GROUP BY route_id, is_deleted ORDER BY 1, 2;
SELECT route_id, COUNT(*) AS so_chuyen, SUM(tickets_sold) AS ve, SUM(CRC32(CONCAT_WS('|', id, status, bus_id, driver_id, assistant_id,
  departure_time, arrival_time_expected, total_seats, tickets_sold, price, forecast_loop_id, original_trip_id))) AS dau_van_tay
FROM trips WHERE is_deleted = 0 AND route_id IN (2, 5, 10, 11, 12, 13) GROUP BY route_id ORDER BY route_id;
