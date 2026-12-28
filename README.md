# MoveFlow: hệ thống quản lý chuyển nhà

Đồ án môn SE100 (Phân tích thiết kế hướng đối tượng). Khách đặt lịch chuyển nhà, công ty khảo sát, báo giá, xếp xe và người, theo dõi chuyến, quyết toán và xử lý khiếu nại trên cùng một hệ thống.

| Phần | Công nghệ | Thư mục |
|---|---|---|
| Backend | Java 21, Spring Boot 4, PostgreSQL, Flyway, JWT | `backend/` |
| Frontend | React 18, TypeScript, Vite, Tailwind CSS 4 | `frontend/` |

Cách tổ chức code backend, phân quyền và quy tắc giữa các module: [`backend/ARCHITECTURE.md`](backend/ARCHITECTURE.md). Lược đồ dữ liệu: `backend/src/main/resources/db/migration/`.

## Chạy trên máy

Cần JDK 21, Node 20 trở lên và Docker (cho PostgreSQL, MinIO).

1. Tạo cấu hình: chép `backend/.env.example` thành `backend/.env` rồi sửa. PostgreSQL trong Docker mở ở cổng 5433 nên đặt `DB_PORT=5433`.
2. Chạy cơ sở dữ liệu và nơi lưu ảnh:

   ```
   cd backend
   docker compose up -d postgres minio
   ```
3. Chạy backend (cổng 8080). Flyway tự tạo bảng và dữ liệu mẫu ở lần chạy đầu:

   ```
   cd backend
   ./mvnw spring-boot:run
   ```
4. Chạy web (http://localhost:5173):

   ```
   cd frontend
   npm install
   npm run dev
   ```

API: http://localhost:8080/swagger-ui.html

## Tài khoản mẫu

Mật khẩu chung: `Password@123`

| Vai trò | Email | Làm gì |
|---|---|---|
| Khách hàng | lan.nguyen@gmail.com | Đặt lịch, đặt cọc, xác nhận quyết toán, khiếu nại, đánh giá |
| Nhân viên (tài xế, bằng C) | hung.tv@moveflow.vn | Khảo sát, làm Trưởng nhóm chuyến |
| Nhân viên bốc xếp | thinh.nd@moveflow.vn | Khảo sát, đi chuyến |
| Nhân viên bốc xếp, tháo lắp | khoi.pm@moveflow.vn | Khảo sát, đi chuyến |
| Điều phối viên | chau.lm@moveflow.vn | Phân khảo sát, duyệt thuê xe, xếp xe và người, sự cố, khiếu nại |
| Admin | trang.pt@moveflow.vn | Tiền, vật tư, lương, danh mục, duyệt bồi thường, dashboard |

Dữ liệu mẫu chỉ có 1 tài xế. Muốn demo trùng lịch, đơn 2 xe hoặc đổi tài xế thì thêm 5 nhân viên nữa (chạy trong `backend/`, sau khi backend đã chạy lần đầu):

```
docker exec -i house-moving-postgres psql -U postgres -d house_moving_db < scripts/demo-staff.sql
```

PowerShell không có dấu `<`, dùng: `Get-Content -Encoding UTF8 scripts/demo-staff.sql | docker exec -i house-moving-postgres psql -U postgres -d house_moving_db`

## Dịch vụ ngoài

Các biến nằm ở `backend/.env`. Thiếu biến nào thì chỉ phần đó không dùng được, app vẫn chạy.

| Dịch vụ | Biến | Khi để trống |
|---|---|---|
| MinIO (ảnh, video) | `STORAGE_PROVIDER=MINIO`, `MINIO_*` | Không tải ảnh lên được. Khảo sát tận nơi và video call bắt buộc có ảnh nên **phải bật khi demo gói trọn gói** |
| SePay (nhận chuyển khoản, QR) | `SEPAY_BANK_CODE`, `SEPAY_ACCOUNT_NUMBER`, `SEPAY_ACCOUNT_NAME`, `SEPAY_WEBHOOK_API_KEY` | Admin ghi nhận tiền bằng tay ở trang Thanh toán |
| Goong (km đường bộ, gợi ý địa chỉ) | `MAP_API_KEY` | Không có gợi ý địa chỉ; km tính từ tâm phường, theo đường chim bay nhân 1,3 |
| SMTP (thư đặt lại mật khẩu) | `SMTP_*`, `MAIL_FROM` | Liên kết in ra console của backend |

Webhook SePay gọi vào `POST /api/v1/webhooks/sepay`; chạy trên máy thì cần một đường hầm (ngrok, Cloudflare Tunnel) để SePay gọi tới.

## Luồng chính

1. **Đặt lịch.** Trọn gói thì hẹn khảo sát (tận nơi, video call, gửi ảnh); chỉ thuê xe thì chọn xe, số giờ, số người.
2. **Khảo sát và báo giá.** Điều phối phân người khảo sát. Người khảo sát ghi đồ đạc, chốt km, xem ngày còn xe, xem giá rồi gửi báo giá cho khách. Đơn thuê xe: Điều phối duyệt khi khung giờ còn đủ xe và người, hệ thống tự lập báo giá.
3. **Đặt cọc.** Chuyển cọc là đồng ý báo giá; chuyển thiếu thì QR đổi sang số còn thiếu, cộng dồn đủ là chốt, hết hạn mà chưa đủ thì hoàn lại. Báo giá hết hạn sau 24 giờ hoặc trước giờ đi 2 giờ, tùy mốc nào tới trước. Khách thương lượng thì Điều phối báo giá lại.
4. **Xếp xe và người.** Hệ thống chặn trùng lịch theo khung giờ. Khách hoặc Điều phối đổi được giờ đi.
5. **Vận chuyển.** Trưởng nhóm nhận vật tư, cập nhật từng mốc, báo phát sinh, bật đồng hồ chờ, báo sự cố xe.
6. **Quyết toán.** Trưởng nhóm gửi quyết toán, khách xác nhận (Admin xác nhận thay được, có ghi lý do), khách trả phần còn lại (chuyển khoản thì SePay tự xác nhận: thiếu thì QR đổi sang số còn lại, dư thì lập phiếu hoàn; tiền mặt do Admin ghi thu), Admin kiểm nhận vật tư, đơn hoàn tất.
7. **Sau chuyển.** Khiếu nại trong 48 giờ kể từ lúc xác nhận quyết toán, đánh giá, tính lương nhân viên.

## Kiểm tra

```
cd backend && ./mvnw test
cd frontend && npm run build
```

Test backend cần PostgreSQL đang chạy (dùng cấu hình trong `backend/.env`); nên trỏ `DB_NAME` sang một database riêng cho test.
