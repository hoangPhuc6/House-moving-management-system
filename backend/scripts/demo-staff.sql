-- Thêm 5 nhân viên hiện trường để demo xếp đội, trùng lịch và đổi xe (dữ liệu mẫu V2 chỉ có 1 tài xế, 3 nhân viên).
-- Chạy tay khi cần, không nằm trong Flyway. Chạy lại nhiều lần không bị trùng.
--   docker exec -i house-moving-postgres psql -U postgres -d house_moving_db < scripts/demo-staff.sql
-- Mật khẩu các tài khoản: Password@123 (giống tài khoản mẫu).

BEGIN;

CREATE TEMP TABLE demo_staff (email text, full_name text, phone text, license_class text, license_expires_at date, skills text[]) ON COMMIT DROP;
INSERT INTO demo_staff VALUES
  ('phuc.lh@moveflow.vn',  'Lê Hoàng Phúc',  '0909210021', 'C',  DATE '2030-08-20', ARRAY['DRIVE', 'LOAD']),
  ('vinh.dq@moveflow.vn',  'Đỗ Quang Vinh',  '0909420042', 'C',  DATE '2029-11-05', ARRAY['DRIVE', 'LOAD']),
  ('loc.ht@moveflow.vn',   'Huỳnh Tấn Lộc',  '0909450045', NULL, NULL,              ARRAY['LOAD', 'ASSEMBLY']),
  ('dat.vt@moveflow.vn',   'Vũ Thành Đạt',   '0909510051', NULL, NULL,              ARRAY['LOAD']),
  ('minh.cn@moveflow.vn',  'Cao Nhật Minh',  '0909580058', NULL, NULL,              ARRAY['LOAD']);

INSERT INTO "users" ("email", "password", "full_name", "phone_number", "email_verified", "is_active", "created_at", "updated_at")
SELECT d.email, (SELECT "password" FROM "users" WHERE "email" = 'hung.tv@moveflow.vn'), d.full_name, d.phone, true, true, now(), now()
FROM demo_staff d
WHERE NOT EXISTS (SELECT 1 FROM "users" u WHERE u."email" = d.email);

INSERT INTO "user_roles" ("user_id", "role_id", "assigned_at")
SELECT u."id", r."id", now()
FROM demo_staff d JOIN "users" u ON u."email" = d.email JOIN "roles" r ON r."code" = 'STAFF'
WHERE NOT EXISTS (SELECT 1 FROM "user_roles" x WHERE x."user_id" = u."id" AND x."role_id" = r."id");

-- Mã NV nối tiếp mã lớn nhất đang có (Điều phối cũng có mã NV)
INSERT INTO "staff" ("user_id", "staff_code", "full_name", "phone_number", "hire_date", "work_status", "license_class", "license_expires_at", "created_at", "updated_at")
SELECT n."id", 'NV-' || LPAD(n.code::text, GREATEST(3, LENGTH(n.code::text)), '0'), n.full_name, n.phone, DATE '2025-06-01', 'ACTIVE', n.license_class, n.license_expires_at, now(), now()
FROM (
  SELECT d.*, u."id",
      (SELECT COALESCE(MAX(CAST(SUBSTRING("staff_code" FROM 4) AS integer)), 0) FROM "staff" WHERE "staff_code" ~ '^NV-[0-9]{1,9}$')
      + ROW_NUMBER() OVER (ORDER BY u."id") AS code
  FROM demo_staff d JOIN "users" u ON u."email" = d.email
  WHERE NOT EXISTS (SELECT 1 FROM "staff" s WHERE s."user_id" = u."id")
) n;

INSERT INTO "staff_skills" ("staff_id", "skill")
SELECT s."id", k.skill
FROM demo_staff d JOIN "users" u ON u."email" = d.email JOIN "staff" s ON s."user_id" = u."id" CROSS JOIN LATERAL unnest(d.skills) AS k(skill)
WHERE NOT EXISTS (SELECT 1 FROM "staff_skills" x WHERE x."staff_id" = s."id" AND x."skill" = k.skill);

-- Mức lương giống nhân viên mẫu (V8, V9), để lập bảng lương không bị thiếu người
INSERT INTO "staff_salary_configs" ("staff_id", "effective_month", "base_salary", "included_trip_pay", "hourly_rate", "driver_trip_allowance", "created_at")
SELECT s."id", DATE '2026-01-01', 7000000, 1000000, 50000, 50000, now()
FROM demo_staff d JOIN "users" u ON u."email" = d.email JOIN "staff" s ON s."user_id" = u."id"
WHERE NOT EXISTS (SELECT 1 FROM "staff_salary_configs" x WHERE x."staff_id" = s."id");

COMMIT;
