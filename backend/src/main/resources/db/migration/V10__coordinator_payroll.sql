-- Điều phối cũng là nhân viên hưởng lương: bổ sung hồ sơ staff (mã NV kế tiếp) cho tài khoản Điều phối chưa có.
-- Không có kỹ năng lái / bốc xếp và không mang vai trò STAFF nên không vào danh sách xếp đội, phân khảo sát.
INSERT INTO "staff" ("user_id", "staff_code", "full_name", "phone_number", "hire_date", "work_status", "created_at", "updated_at")
SELECT c."id", 'NV-' || LPAD(c.n::text, GREATEST(3, LENGTH(c.n::text)), '0'), c."full_name", c."phone_number",
    -- Chỉ tài khoản mẫu có ngày vào làm; người khác để trống, Admin nhập ở trang Tài khoản
    CASE WHEN c."email" = 'chau.lm@moveflow.vn' THEN DATE '2024-01-15' END, 'ACTIVE', now(), now()
FROM (
  SELECT u."id", u."email", u."full_name", u."phone_number",
      (SELECT COALESCE(MAX(CAST(SUBSTRING("staff_code" FROM 4) AS integer)), 0) FROM "staff" WHERE "staff_code" ~ '^NV-[0-9]{1,9}$')
      + ROW_NUMBER() OVER (ORDER BY u."id") AS n
  FROM "users" u
  JOIN "user_roles" ur ON ur."user_id" = u."id"
  JOIN "roles" r ON r."id" = ur."role_id" AND r."code" = 'COORDINATOR'
  WHERE NOT EXISTS (SELECT 1 FROM "staff" s WHERE s."user_id" = u."id")
) c;

-- Nhân viên vận chuyển đã chuyển sang Điều phối: trước đây hồ sơ bị đặt nghỉ việc
UPDATE "staff" s SET "work_status" = 'ACTIVE', "updated_at" = now()
FROM "user_roles" ur JOIN "roles" r ON r."id" = ur."role_id" AND r."code" = 'COORDINATOR'
WHERE ur."user_id" = s."user_id" AND s."work_status" = 'RESIGNED';

-- Mức lương khởi tạo, là số tạm: Admin sửa ở tab Mức lương. Điều phối hưởng lương tháng cố định, không tính công theo chuyến.
INSERT INTO "staff_salary_configs" ("staff_id", "effective_month", "base_salary", "included_trip_pay", "hourly_rate",
    "driver_trip_allowance", "created_at")
SELECT DISTINCT s."id", DATE '2026-01-01', 8000000, 0, 0, 0, now()
FROM "staff" s
JOIN "user_roles" ur ON ur."user_id" = s."user_id"
JOIN "roles" r ON r."id" = ur."role_id" AND r."code" = 'COORDINATOR'
WHERE NOT EXISTS (SELECT 1 FROM "staff_salary_configs" x WHERE x."staff_id" = s."id");
