-- =============================================================================
-- V2: Dữ liệu mẫu (DB v3)
-- Số liệu lấy theo đơn mẫu trong file đặc tả "Mô tả cơ sở dữ liệu v3".
-- Không gán id cứng: các bảng tham chiếu nhau qua mã (code), tên hoặc tải trọng xe.
--
-- Các phần:
--   1. Bảng giá: pricing_settings, service_types, services, vehicle_types,
--      vehicle_price_tiers, inventory_items
--   2. Dữ liệu nền dùng chung: vai trò, tài khoản, khách, nhân viên, kỹ năng,
--      khung giờ khảo sát, xe
-- Đơn mẫu BK-2026-0001 đi trọn vòng đời sẽ là migration riêng sau khi các module xong.
-- =============================================================================


-- =============================================================================
-- 1. BẢNG GIÁ
-- =============================================================================

-- 1.1 Cấu hình quy tắc giá: chỉ 1 dòng, id = 1
INSERT INTO "pricing_settings" (
  "id", "depot_address", "depot_lat", "depot_lng",
  "service_radius_km", "deposit_percent", "labor_included_hours", "overtime_block_minutes",
  "wait_free_minutes", "reschedule_lock_hours", "customer_fault_forfeit_percent",
  "quote_valid_hours", "claim_window_hours", "free_survey_radius_km", "updated_at"
) VALUES (
  1, '120 Cộng Hòa, Phường Tân Bình, TP. Hồ Chí Minh', 10.8016000, 106.6527000,
  20, 20, 2, 30,
  30, 12, 50,
  24, 48, 10, now()
);

-- 1.2 Nhóm dịch vụ
INSERT INTO "service_types" ("code", "name", "description", "is_active") VALUES
  ('LABOR',     'Nhân công',       'Bốc xếp, khuân vác và làm ngoài giờ',                true),
  ('PACKING',   'Vật tư đóng gói', 'Vật tư bán cho khách: thùng carton, băng keo, màng PE', true),
  ('ASSEMBLY',  'Tháo lắp',        'Tháo và lắp lại nội thất, thiết bị',                 true),
  ('SURCHARGE', 'Phụ phí',         'Phí chờ khách và các phụ phí khác',                   true);

-- 1.3 Bảng giá dịch vụ
-- Dịch vụ hệ thống tự cộng có code cố định (code tìm theo mã, không theo id hay tên).
-- Phụ phí lầu, hẻm để tắt: nhân công tính theo giờ nên công khiêng lầu, hẻm đã nằm trong số giờ.
INSERT INTO "services" ("service_type_id", "code", "name", "description", "unit", "base_price", "is_active", "created_at", "updated_at")
SELECT st."id", v.code, v.name, v.description, v.unit, v.base_price, v.is_active, now(), now()
FROM (VALUES
  ('LABOR',     'LABOR',                'Nhân viên bốc xếp',             'Giá 1 người, đã gồm số giờ đầu labor_included_hours (tối thiểu)', 'người',     160000.00, true),
  ('LABOR',     'LABOR_OVERTIME',       'Ngoài giờ bốc xếp',             'Tính phần giờ dự kiến vượt labor_included_hours',               'người·giờ', 80000.00,  true),
  ('SURCHARGE', 'WAIT_FEE',             'Phí chờ khách',                 'Tính phần thời gian chờ vượt wait_free_minutes',                'giờ',       150000.00, true),
  ('SURCHARGE', 'SURCHARGE_STAIRS',     'Phụ phí lầu (không thang máy)', 'Mỗi lầu phải khiêng bộ, tính riêng từng đầu',                   'lầu',       100000.00, false),
  ('SURCHARGE', 'SURCHARGE_DEEP_ALLEY', 'Phụ phí hẻm (trung chuyển)',    'Mỗi đoạn 50 m phải khiêng bộ, làm tròn lên, tính riêng từng đầu', 'đoạn 50m', 80000.00,  false)
) AS v(type_code, code, name, description, unit, base_price, is_active)
JOIN "service_types" st ON st."code" = v.type_code;

-- Dịch vụ thường (code = null)
INSERT INTO "services" ("service_type_id", "code", "name", "description", "unit", "base_price", "is_active", "created_at", "updated_at")
SELECT st."id", NULL, v.name, v.description, v.unit, v.base_price, true, now(), now()
FROM (VALUES
  ('PACKING',  'Thùng carton 40x30x30 (nhỏ)', 'Sách, đồ bếp, đồ nặng nhỏ',              'thùng', 18000.00),
  ('PACKING',  'Thùng carton 60x40x40 (vừa)', 'Quần áo, đồ gia dụng',                   'thùng', 25000.00),
  ('PACKING',  'Thùng carton 60x50x50 (lớn)', 'Chăn màn, gối, đồ nhẹ cồng kềnh',        'thùng', 32000.00),
  ('PACKING',  'Băng keo đóng gói',           'Băng keo dán thùng bản rộng',            'cuộn',  15000.00),
  -- Màng PE không có trong bảng giá mẫu của đặc tả; thêm vì form báo giá hiện có ô nhập màng PE
  ('PACKING',  'Màng PE bọc đồ',              'Bọc chống trầy xước sofa, bàn ghế, đồ điện tử', 'cuộn', 120000.00),
  ('ASSEMBLY', 'Tháo lắp tủ / giường',        'Tháo lắp nội thất gỗ ghép',              'món',   150000.00),
  ('ASSEMBLY', 'Tháo lắp máy lạnh',           'Tháo tại điểm đi, lắp và hút chân không tại điểm đến', 'bộ', 450000.00)
) AS v(type_code, name, description, unit, base_price)
JOIN "service_types" st ON st."code" = v.type_code;

-- 1.4 Loại xe
INSERT INTO "vehicle_types" ("name", "capacity_tons", "min_fare", "out_of_area_price_per_km", "max_workers", "description", "is_active", "created_at", "updated_at") VALUES
  ('Xe tải 1.25 tấn', 1.25, 100000.00,  5000.00, 2, 'Phòng trọ, căn hộ studio',      true, now(), now()),
  ('Xe tải 2 tấn',    2.00, 150000.00,  7000.00, 4, 'Nhà phố, căn hộ 2 phòng ngủ',   true, now(), now()),
  ('Xe tải 5 tấn',    5.00, 250000.00, 12000.00, 6, 'Nhà lớn, văn phòng, cửa hàng',  true, now(), now());

-- 1.5 Bậc giá theo km
-- Xe 2 tấn: đúng theo đặc tả.
-- Xe 1.25 tấn và 5 tấn: đặc tả không có, đây là SỐ MẪU (cùng khung 0–10 / 10–30 / từ 30 km), chờ leader chốt.
INSERT INTO "vehicle_price_tiers" ("vehicle_type_id", "from_km", "to_km", "price_per_km")
SELECT vt."id", v.from_km, v.to_km, v.price_per_km
FROM (VALUES
  (1.25,  0, 10,   22000.00),
  (1.25, 10, 30,   15000.00),
  (1.25, 30, NULL, 11000.00),
  (2.00,  0, 10,   30000.00),
  (2.00, 10, 30,   20000.00),
  (2.00, 30, NULL, 15000.00),
  (5.00,  0, 10,   45000.00),
  (5.00, 10, 30,   30000.00),
  (5.00, 30, NULL, 22000.00)
) AS v(capacity_tons, from_km, to_km, price_per_km)
JOIN "vehicle_types" vt ON vt."capacity_tons" = v.capacity_tons;

-- 1.6 Hàng trong kho
-- Vật tư bán cho khách (CONSUMABLE) trỏ tới dòng giá bán trong services; dụng cụ (TOOL) không có service_id.
-- Tồn kho của carton vừa, băng keo, xe đẩy, dây chằng theo đặc tả; carton nhỏ, carton lớn, màng PE là số mẫu.
INSERT INTO "inventory_items" ("service_id", "name", "unit", "kind", "stock", "min_stock", "is_active", "created_at")
SELECT s."id", v.name, v.unit, v.kind, v.stock, v.min_stock, true, now()
FROM (VALUES
  ('Thùng carton 40x30x30 (nhỏ)', 'Thùng carton 40x30x30', 'thùng', 'CONSUMABLE', 150,  60),
  ('Thùng carton 60x40x40 (vừa)', 'Thùng carton 60x40x40', 'thùng', 'CONSUMABLE', 240, 100),
  ('Thùng carton 60x50x50 (lớn)', 'Thùng carton 60x50x50', 'thùng', 'CONSUMABLE', 120,  50),
  ('Băng keo đóng gói',           'Băng keo đóng gói',     'cuộn',  'CONSUMABLE',  85,  40),
  ('Màng PE bọc đồ',              'Màng PE bọc đồ',        'cuộn',  'CONSUMABLE',  30,  10)
) AS v(service_name, name, unit, kind, stock, min_stock)
JOIN "services" s ON s."name" = v.service_name AND s."code" IS NULL;

INSERT INTO "inventory_items" ("service_id", "name", "unit", "kind", "stock", "min_stock", "is_active", "created_at") VALUES
  (NULL, 'Xe đẩy hàng',    'chiếc', 'TOOL',  8,  4, true, now()),
  (NULL, 'Dây chằng hàng', 'sợi',   'TOOL', 20, 10, true, now());


-- =============================================================================
-- 2. DỮ LIỆU NỀN DÙNG CHUNG
-- Tên, email, mã nhân viên, kỹ năng theo đơn mẫu trong đặc tả.
-- Mật khẩu chung của mọi tài khoản mẫu (chỉ dùng cho môi trường dev): Password@123
-- (giữ nguyên như seed cũ để mọi người đăng nhập như trước)
-- =============================================================================

-- 2.1 Vai trò (dữ liệu cố định)
INSERT INTO "roles" ("code", "name", "description", "is_active") VALUES
  ('ADMIN',       'Quản trị viên',  'Quản lý bảng giá, tài khoản, xác nhận thanh toán, duyệt hoàn cọc và khiếu nại', true),
  ('COORDINATOR', 'Điều phối viên', 'Phân khảo sát, lập báo giá gói chỉ thuê xe, gán xe và đội',                       true),
  ('STAFF',       'Nhân viên',      'Khảo sát, lập báo giá, vận chuyển; trưởng nhóm lập báo giá phát sinh',            true),
  ('CUSTOMER',    'Khách hàng',     'Đặt đơn, gửi ảnh khảo sát, chấp nhận báo giá, thanh toán',                        true);

-- 2.2 Tài khoản
INSERT INTO "users" ("email", "password", "full_name", "phone_number", "email_verified", "is_active", "created_at", "updated_at") VALUES
  ('lan.nguyen@gmail.com',  '$2a$10$jJf.2.0DsZfRwblfX8qkCOlFY26GF3ofKWP7xGAfUMtD9tZrU7WPS', 'Nguyễn Thị Lan',   '0912345678', true, true, now(), now()),
  ('hung.tv@moveflow.vn',   '$2a$10$jJf.2.0DsZfRwblfX8qkCOlFY26GF3ofKWP7xGAfUMtD9tZrU7WPS', 'Trần Văn Hùng',    '0903111222', true, true, now(), now()),
  ('chau.lm@moveflow.vn',   '$2a$10$jJf.2.0DsZfRwblfX8qkCOlFY26GF3ofKWP7xGAfUMtD9tZrU7WPS', 'Lê Minh Châu',     '0903222333', true, true, now(), now()),
  ('trang.pt@moveflow.vn',  '$2a$10$jJf.2.0DsZfRwblfX8qkCOlFY26GF3ofKWP7xGAfUMtD9tZrU7WPS', 'Phạm Thu Trang',   '0903333444', true, true, now(), now()),
  ('thinh.nd@moveflow.vn',  '$2a$10$jJf.2.0DsZfRwblfX8qkCOlFY26GF3ofKWP7xGAfUMtD9tZrU7WPS', 'Nguyễn Đức Thịnh', '0903444555', true, true, now(), now()),
  ('khoi.pm@moveflow.vn',   '$2a$10$jJf.2.0DsZfRwblfX8qkCOlFY26GF3ofKWP7xGAfUMtD9tZrU7WPS', 'Phan Minh Khôi',   '0903555666', true, true, now(), now());

-- 2.3 Gán vai trò
INSERT INTO "user_roles" ("user_id", "role_id", "assigned_at")
SELECT u."id", r."id", now()
FROM (VALUES
  ('lan.nguyen@gmail.com', 'CUSTOMER'),
  ('hung.tv@moveflow.vn',  'STAFF'),
  ('chau.lm@moveflow.vn',  'COORDINATOR'),
  ('trang.pt@moveflow.vn', 'ADMIN'),
  ('thinh.nd@moveflow.vn', 'STAFF'),
  ('khoi.pm@moveflow.vn',  'STAFF')
) AS v(email, role_code)
JOIN "users" u ON u."email" = v.email
JOIN "roles" r ON r."code" = v.role_code;

-- 2.4 Hồ sơ khách
INSERT INTO "customers" ("user_id", "customer_code", "birthday", "created_at")
SELECT u."id", 'KH-000123', DATE '1990-04-12', now()
FROM "users" u WHERE u."email" = 'lan.nguyen@gmail.com';

-- 2.5 Hồ sơ nhân viên vận chuyển (Điều phối và Admin không có hồ sơ staff)
INSERT INTO "staff" ("user_id", "staff_code", "full_name", "phone_number", "hire_date", "work_status", "license_class", "license_expires_at", "note", "created_at", "updated_at")
SELECT u."id", v.staff_code, u."full_name", u."phone_number", v.hire_date, 'ACTIVE', v.license_class, v.license_expires_at, v.note, now(), now()
FROM (VALUES
  ('hung.tv@moveflow.vn',  'NV-014', DATE '2024-03-01', 'C',  DATE '2029-05-10', 'Thạo đường khu Thủ Đức'),
  ('thinh.nd@moveflow.vn', 'NV-015', DATE '2024-08-15', NULL, NULL,              NULL),
  ('khoi.pm@moveflow.vn',  'NV-016', DATE '2025-01-10', NULL, NULL,              'Tháo lắp nội thất gỗ, máy lạnh')
) AS v(email, staff_code, hire_date, license_class, license_expires_at, note)
JOIN "users" u ON u."email" = v.email;

-- 2.6 Kỹ năng: Hùng lái xe + bốc xếp; Thịnh bốc xếp; Khôi bốc xếp + tháo lắp
INSERT INTO "staff_skills" ("staff_id", "skill")
SELECT s."id", v.skill
FROM (VALUES
  ('NV-014', 'DRIVE'),
  ('NV-014', 'LOAD'),
  ('NV-015', 'LOAD'),
  ('NV-016', 'LOAD'),
  ('NV-016', 'ASSEMBLY')
) AS v(staff_code, skill)
JOIN "staff" s ON s."staff_code" = v.staff_code;

-- 2.7 Khung giờ hẹn khảo sát
INSERT INTO "survey_time_slots" ("label", "start_time", "end_time", "is_active") VALUES
  ('Sáng',  TIME '08:30', TIME '11:30', true),
  ('Chiều', TIME '13:30', TIME '16:30', true),
  ('Tối',   TIME '17:30', TIME '19:30', true);

-- 2.8 Xe: 51C-123.45 theo đặc tả, các xe còn lại là số mẫu (đủ mỗi loại ít nhất 1 xe)
INSERT INTO "vehicles" ("license_plate", "vehicle_type_id", "status", "note", "created_at", "updated_at")
SELECT v.license_plate, vt."id", 'ACTIVE', v.note, now(), now()
FROM (VALUES
  ('51D-456.78', 1.25, 'Thùng kín'),
  ('51C-123.45', 2.00, 'Thùng kín, có bửng nâng'),
  ('51C-234.56', 2.00, 'Thùng kín'),
  ('51C-345.67', 5.00, 'Thùng kín, có bửng nâng')
) AS v(license_plate, capacity_tons, note)
JOIN "vehicle_types" vt ON vt."capacity_tons" = v.capacity_tons;
