-- Số giờ khách thuê của đơn chỉ thuê xe (TRUCK_ONLY).
-- Schema gốc không có chỗ lưu: đơn thuê xe tính tiền nhân công theo số giờ khách chọn lúc đặt.
-- Đơn trọn gói để trống (giờ do người khảo sát ước, lưu ở quotations.estimated_hours).
ALTER TABLE "bookings" ADD COLUMN "rental_hours" decimal(4,1);

COMMENT ON COLUMN "bookings"."rental_hours" IS 'Đơn TRUCK_ONLY: số giờ khách thuê, tối thiểu labor_included_hours, bước 0,5 giờ, tối đa 24. Tính từ lúc bắt đầu bốc ở điểm đi tới lúc dỡ xong ở điểm đến. Đơn FULL_PACKAGE để NULL';
