-- Đổi cách tính công: công = giờ làm × đơn giá giờ (thay cho tiền cố định theo chuyến + ngoài giờ), tài xế có thêm
-- phụ cấp mỗi chuyến, bỏ phụ cấp Leader. Phần công vẫn chỉ cộng khi vượt mức đã gồm trong lương cơ bản.
ALTER TABLE "staff_salary_configs" ADD COLUMN "hourly_rate" decimal(12,2) CHECK ("hourly_rate" >= 0);
ALTER TABLE "staff_salary_configs" ADD COLUMN "driver_trip_allowance" decimal(12,2) CHECK ("driver_trip_allowance" >= 0);
UPDATE "staff_salary_configs" SET "hourly_rate" = "overtime_hourly_rate",
    "driver_trip_allowance" = GREATEST("driver_trip_rate" - "loader_trip_rate", 0);
ALTER TABLE "staff_salary_configs" ALTER COLUMN "hourly_rate" SET NOT NULL;
ALTER TABLE "staff_salary_configs" ALTER COLUMN "driver_trip_allowance" SET NOT NULL;
ALTER TABLE "staff_salary_configs" DROP COLUMN "driver_trip_rate", DROP COLUMN "loader_trip_rate",
    DROP COLUMN "leader_allowance", DROP COLUMN "included_trip_hours", DROP COLUMN "overtime_hourly_rate";

-- Bảng đã duyệt / đã trả giữ nguyên thực nhận: ngoài giờ và phụ cấp Leader cũ gộp vào cột tiền tài xế.
-- Bảng nháp có số mới sau khi Admin bấm Tính lại.
ALTER TABLE "payrolls" ADD COLUMN "hourly_rate" decimal(12,2) NOT NULL DEFAULT 0;
UPDATE "payrolls" p SET "hourly_rate" = COALESCE((SELECT c."hourly_rate" FROM "staff_salary_configs" c
    WHERE c."staff_id" = p."staff_id" AND c."effective_month" <= p."period_month"
    ORDER BY c."effective_month" DESC LIMIT 1), 0);
ALTER TABLE "payrolls" ADD COLUMN "driver_pay" decimal(12,2) NOT NULL DEFAULT 0;
UPDATE "payrolls" SET "driver_pay" = "overtime_pay" + "leader_pay";
ALTER TABLE "payrolls" DROP COLUMN "overtime_pay", DROP COLUMN "leader_pay";

ALTER TABLE "payroll_trips" ADD COLUMN "driver_allowance" decimal(12,2) NOT NULL DEFAULT 0;
UPDATE "payroll_trips" SET "driver_allowance" = "overtime_pay" + "leader_allowance";
ALTER TABLE "payroll_trips" DROP COLUMN "overtime_pay", DROP COLUMN "leader_allowance", DROP COLUMN "is_leader";
-- Sửa tay kiểu cũ là sửa tiền, kiểu mới là sửa giờ: quy tiền đã nhập ra giờ
UPDATE "payroll_trips" t SET "hours" = ROUND(t."trip_pay" / p."hourly_rate", 1)
FROM "payrolls" p WHERE p."id" = t."payroll_id" AND t."is_manual" AND p."hourly_rate" > 0;
UPDATE "payroll_trips" SET "hours" = NULL WHERE "replaced_mid_trip" AND NOT "is_manual";

COMMENT ON COLUMN "staff_salary_configs"."hourly_rate" IS 'Tiền công mỗi giờ làm, áp dụng cho cả tài xế và bốc xếp';
COMMENT ON COLUMN "staff_salary_configs"."driver_trip_allowance" IS 'Cộng thêm mỗi chuyến lái xe, không tính vào mức đã gồm';
COMMENT ON COLUMN "staff_salary_configs"."included_trip_pay" IS 'Phần công (giờ × đơn giá) đã gồm trong lương cơ bản; chỉ phần vượt mới cộng thêm';
COMMENT ON COLUMN "payroll_trips"."hours" IS 'Giờ tính công; null = chưa có giờ, Admin phải nhập mới duyệt được';
