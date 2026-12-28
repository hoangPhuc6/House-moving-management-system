# Kiến trúc backend

Tài liệu mô tả cách tổ chức mã nguồn của `house-moving-service`: code đặt ở đâu, module nào được phụ thuộc vào module nào, và phân quyền hoạt động thế nào.

**Cập nhật file này khi:** thêm module mới, thêm vùng phân quyền hoặc annotation mới, hay thay đổi quy tắc phụ thuộc.

---

## 1. Cấu trúc tổng thể

Code được chia **theo nghiệp vụ (module)**, không chia theo tầng.

```
com.example.house_moving_service/
├── HouseMovingServiceApplication.java
├── common/                 # Dùng chung, không chứa nghiệp vụ
│   ├── config/             OpenAPIConfig
│   ├── dto/                ApiResponse, PageResponse
│   ├── enums/              PropertyType
│   ├── exception/          AppException, ErrorCode, GlobalExceptionHandler
│   └── storage/            FileStorageService, MinioFileStorageService, StorageProperties, StoredFile
├── security/               # Hạ tầng xác thực & phân quyền
│   ├── SecurityConfig
│   ├── access/             AccessZones, @AdminOnly, @StaffOnly, @CustomerOnly, @MoverOnly, @AuthenticatedUser
│   ├── handler/            CustomAccessDeniedHandler
│   ├── jwt/                JwtTokenProvider, JwtAuthenticationFilter, JwtAuthenticationEntryPoint
│   └── userdetails/        CustomUserDetails, CustomUserDetailsService
└── modules/
    ├── identity/           # Tài khoản, đăng nhập, role, refresh token        (29 file)
    ├── catalog/            # Danh mục dịch vụ và nhóm dịch vụ, giá niêm yết   (23 file)
    ├── voucher/            # Mã giảm giá: bảng vouchers (V4), cách tính số giảm (8 file)
    ├── pricing/            # Bộ tính giá: dịch vụ, phụ phí tự động, giảm giá  (18 file)
    ├── booking/            # Đơn hàng: khách đặt/hủy, nhân viên quản lý       (40 file)
    ├── quotation/          # Báo giá (M5): gửi báo giá trọn gói, báo giá hệ thống thuê xe, chấp nhận/từ chối, bản phát sinh/quyết toán, hết hạn
    ├── survey/             # Khảo sát: lịch, phân công, hiện trường, tệp      (60 file)
    ├── claim/              # Khiếu nại sau bàn giao (M10, T-05): claims, claim_attachments
    ├── feedback/           # Đánh giá đơn (M10, T-06): booking_feedback
    ├── report/             # Dashboard Admin (M11, T-07): chỉ tổng hợp, không có entity
    └── payroll/            # Lương nhân viên: mức lương, bảng lương tháng, phiếu lương
```

Test nằm trong `src/test/java` và **dùng cùng package với class được test**, ví dụ `modules/booking/service/BookingServiceTest`.

---

## 2. Cấu trúc bên trong một module

Mỗi module chỉ tạo những sub-package mà nó thật sự cần:

| Sub-package | Chứa | Ví dụ |
|---|---|---|
| `controller/` | REST controller. Chia nhỏ theo vùng phân quyền khi module phục vụ nhiều nhóm người dùng: `admin/`, `client/`, `management/` | `catalog/controller/admin/AdminServiceController` |
| `service/` | Interface service: **API công khai của module**, module khác chỉ được gọi vào đây | `booking/service/BookingService` |
| `service/impl/` | Cài đặt service | `booking/service/impl/BookingServiceImpl` |
| `entity/` | JPA entity | `catalog/entity/Service` |
| `enums/` | Enum của module | `booking/enums/BookingStatus` |
| `repository/` | Spring Data repository (+ `specification/` nếu có) | `booking/repository/specification/BookingSpecification` |
| `dto/request/`, `dto/response/` | DTO vào/ra của API | `pricing/dto/request/PricingCalculationRequest` |
| `mapper/` | Chuyển entity ↔ DTO | `booking/mapper/BookingMapper` |
| Khác | `config/`, `engine/`, `event/`, `helper/`, `util/`, `seeder/` khi cần | `pricing/engine/PricingEngine` |

Hiện trạng từng module:

| Module | Sub-package |
|---|---|
| identity | controller, dto, entity, enums, mapper, repository, seeder, service |
| catalog | controller/{admin,client}, dto, entity, enums, repository, service(+impl) |
| voucher | dto (`VoucherDiscountRule`), entity, enums, repository, service(+impl: `VoucherServiceImpl`, `VoucherLookupServiceImpl`) |
| pricing | config, controller, dto, engine, helper, service(+impl) |
| booking | controller/{client,management}, dto, entity, enums, event, mapper, repository(+specification), service(+impl), util |
| quotation | controller, dto, entity, enums, mapper, repository, scheduler, service(+impl) |
| survey | config, controller/{admin,client,field,management}, dto, entity, enums, mapper, repository(+specification), service(+impl) |
| claim (M10) | controller/{admin,client,management}, dto, entity (`Claim`, `ClaimAttachment`), enums, repository(+specification), service(+impl: `ClaimServiceImpl` phía khách, `ClaimManagementServiceImpl` phía công ty, `ClaimLookupServiceImpl`; `ClaimAttachmentPolicy` / `ClaimAttachmentStorage` kiểm và lưu tệp), util |
| feedback (M10) | controller/{admin,client}, dto, entity (`BookingFeedback`), enums, repository(+specification), service(+impl) |
| payroll | controller (`PayslipController`) + controller/admin, dto, entity (`StaffSalaryConfig`, `Payroll`, `PayrollTrip`, `PayrollAdjustment`), enums, helper (`PayrollCalculator` công thức lương, hàm thuần; `WorkingDays`), mapper, repository, service(+impl: `PayrollBuilder` nạp chuyến và tính lại bảng nháp) |
| report (M11) | controller/admin, dto, service(+impl): chỉ gọi service tra cứu của booking, payment, claim, feedback |
| inventory (M8) | controller/{admin,field,management}, dto, entity (`InventoryItem`, `InventoryTransaction`, `MaterialSlip`, `MaterialSlipLine`), enums, event (`MaterialSlipReturnedEvent`), mapper, repository(+specification), service(+impl: `InventoryLedger` là nơi duy nhất đổi `inventory_items.stock`; `BookingCancelledInventoryListener`; `MaterialSlipServiceImpl`, `FieldMaterialSlipServiceImpl`, `MaterialSlipLookupServiceImpl`) |

---

## 3. Phân quyền

Có **hai lớp kiểm tra**. Cả hai phải cho qua thì request mới vào được controller.

### Lớp 1: theo vùng URL (`SecurityConfig` + `AccessZones`)

| Vùng | Đường dẫn | Ai được vào | Dùng cho |
|---|---|---|---|
| `AUTH` | `/api/auth/**` | Tất cả | Đăng ký, đăng nhập, refresh token, quên / đặt lại mật khẩu |
| `DOCS` | `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html` | Tất cả | Tài liệu API |
| `ADMIN` | `/api/v1/admin/**` | ADMIN | **Cấu hình hệ thống**: dịch vụ, nhóm dịch vụ, (sau này) voucher, tài khoản |
| `MANAGEMENT` | `/api/v1/management/**` | ADMIN, COORDINATOR | **Vận hành**: đơn hàng, lịch khảo sát, (sau này) báo giá |
| `FIELD` | `/api/v1/field/**` | STAFF | **Hiện trường**: khảo sát, chuyến vận chuyển, phiếu vật tư |
| Còn lại | mọi đường dẫn khác | Đã đăng nhập | API phía người dùng; role cụ thể đặt ở lớp 2 |

Lớp này là lưới an toàn: controller mới đặt dưới `/api/v1/admin/**` mà quên gắn annotation thì vẫn chỉ ADMIN gọi được.

### Lớp 2: annotation trên controller hoặc method (`security/access/`)

| Annotation | Tương đương | Dùng cho |
|---|---|---|
| `@AdminOnly` | `hasRole('ADMIN')` | Controller trong vùng `ADMIN` |
| `@StaffOnly` | `hasAnyRole('ADMIN', 'COORDINATOR')` | Controller trong vùng `MANAGEMENT` |
| `@CustomerOnly` | `hasRole('CUSTOMER')` | API khách thao tác trên dữ liệu của chính mình |
| `@MoverOnly` | `hasRole('STAFF')` | Controller trong vùng `FIELD` |
| `@AuthenticatedUser` | `isAuthenticated()` | API mọi tài khoản đã đăng nhập đều dùng được |

**Quy tắc:** không viết chuỗi `@PreAuthorize("...")` trực tiếp trong controller. Cần nhóm quyền mới thì tạo annotation mới trong `security/access/`.

Các controller hiện có:

| Controller | Đường dẫn | Phân quyền |
|---|---|---|
| `identity/AuthController` | `/api/auth` | Public (vùng `AUTH`) |
| `identity/UserController` | `/api/users` | Đã đăng nhập |
| `identity/admin/AdminUserController` | `/api/v1/admin/users` (danh sách, `/{id}`, POST, PUT `/{id}`, PATCH `/{id}/role`, `/{id}/active`, PUT `/{id}/staff-profile`, POST `/{id}/password-link`) | `@AdminOnly` |
| `catalog/admin/AdminServiceController` | `/api/v1/admin/services` | `@AdminOnly` |
| `catalog/admin/AdminServiceTypeController` | `/api/v1/admin/service-types` | `@AdminOnly` |
| `catalog/client/ServiceCatalogController` | `/api/v1/services` | `@AuthenticatedUser` |
| `pricing/PricingController` | `/api/v1/pricing` | `@AuthenticatedUser` (trên method) |
| `pricing/PlaceController` | `/api/v1/places` (GET `/suggestions` gợi ý địa chỉ, GET `/location` tọa độ) | `@AuthenticatedUser` |
| `booking/client/BookingController` | `/api/v1/bookings` | `@CustomerOnly` |
| `booking/management/ManagementBookingController` | `/api/v1/management/bookings` | `@StaffOnly` |
| `quotation/client/QuotationController` | `/api/v1/bookings/{bookingId}/quotations` | `@CustomerOnly` |
| `quotation/management/ManagementQuotationController` | `/api/v1/management/bookings/{bookingId}/quotations` (POST gửi, GET danh sách, GET `/{quotationId}`) | `@PreAuthorize(STAFF, COORDINATOR, ADMIN)` |
| `survey/admin/AdminSurveyTimeSlotController` | `/api/v1/admin/survey-time-slots` | `@AdminOnly` |
| `survey/management/ManagementSurveyTimeSlotController` | `/api/v1/management/survey-time-slots` | `@StaffOnly` |
| `survey/management/ManagementSurveyController` | `/api/v1/management/surveys`, `/api/v1/management/bookings/{id}/surveys` | `@StaffOnly` |
| `survey/field/FieldSurveyController` | `/api/v1/field/surveys` (gồm GET `/{id}/slot-check`, PATCH `/{id}/moving-time`) | `@MoverOnly` |
| `survey/client/CustomerSurveyController` | `/api/v1/bookings/{bookingId}/surveys` | `@CustomerOnly` |
| `scheduling/admin/AdminVehicleTypeController` | `/api/v1/admin/vehicle-types` | `@AdminOnly` |
| `scheduling/admin/AdminVehicleController` | `/api/v1/admin/vehicles` | `@AdminOnly` |
| `scheduling/field/FieldRevisionController` | `/api/v1/field/moving-schedules/{scheduleId}` (GET `/items`, PATCH `/items/{itemId}/condition`, POST `/revisions`, POST `/photos` ảnh PICKUP / DROPOFF) | `@MoverOnly` + chỉ Leader của chuyến (kiểm ở service bằng native SQL `is_leader`) |
| `scheduling/field/FieldWaitController` | `/api/v1/field/moving-schedules/{scheduleId}/wait` (GET, POST `/start`, POST `/stop`) | `@MoverOnly` + chỉ Leader của chuyến (`FieldLeaderGuard`, dùng chung với `FieldRevisionServiceImpl`) |
| `scheduling/field/FieldStageController` | `/api/v1/field/moving-schedules/{scheduleId}` (PATCH `/stage` chuyển field_stage WORKING / MOVING / ARRIVED, POST `/settlement` gửi quyết toán) | `@MoverOnly` + chỉ Leader của chuyến (`FieldLeaderGuard`) |
| `scheduling/field/FieldMovingScheduleController` | `/api/v1/field/moving-schedules` (GET chuyến của tôi, GET `/{id}` chi tiết) | `@MoverOnly` + có phân công ASSIGNED trên chuyến (kiểm ở service) |
| `scheduling/field/FieldVehicleIncidentController` | `/api/v1/field/moving-schedules/{scheduleId}/vehicle-incidents` (POST báo sự cố xe, GET danh sách) | `@MoverOnly` + có phân công ASSIGNED trên chuyến |
| `scheduling/client/CustomerMovingScheduleController` | `/api/v1/bookings/{bookingId}/moving-history` | `@CustomerOnly` + chủ đơn (kiểm ở service) |
| `scheduling/client/CustomerRescheduleRequestController` | `/api/v1/bookings/{bookingId}/reschedule-requests` (GET, POST `/moving` xin dời giờ chuyển, POST `/surveys/{surveyId}` xin đổi khảo sát, DELETE `/{requestId}` rút) | `@CustomerOnly` + chủ đơn (kiểm ở service) |
| `scheduling/management/ManagementRescheduleRequestController` | `/api/v1/management/reschedule-requests` (GET đang chờ, PATCH `/{requestId}/approve`, PATCH `/{requestId}/reject`) | `@StaffOnly` |
| `payment/client/PaymentController` | `/api/v1/payments/deposit-credits` (GET), `/api/v1/payments/bookings/{bookingId}/deposit-credits/apply` (POST dùng, DELETE bỏ dùng cọc bảo lưu), `/api/v1/payments/refund-payee` (GET tài khoản nhận tiền lần gần nhất), `/api/v1/payments/{id}/payee` (PUT tài khoản nhận tiền hoàn) | `@CustomerOnly` + chủ đơn (kiểm ở service) |
| `scheduling/client/CustomerSettlementController` | `/api/v1/bookings/{bookingId}/settlement` (GET, POST `/confirm`) | `@CustomerOnly` + chủ đơn (kiểm ở service) |
| `scheduling/admin/AdminSettlementController` | `/api/v1/admin/bookings/{bookingId}/settlement/confirm` (POST xác nhận quyết toán thay khách, bắt buộc lý do) | `@AdminOnly` |
| `scheduling/management/ManagementMovingScheduleController` | POST `/api/v1/management/bookings/{id}/moving-schedules`, PATCH `/api/v1/management/bookings/{id}/reschedule` (Điều phối đổi giờ đi, bắt buộc lý do), GET `/api/v1/management/bookings/{id}/shortages` (xem trước giờ mới), GET `/api/v1/management/moving-schedules/capacity`, GET `/api/v1/management/bookings/{id}/moving-schedule`, `/api/v1/management/moving-schedules` (danh sách, `available-vehicles`, `available-staff`, GET `/{id}`, PUT `/{id}/vehicles`, PUT `/{id}/staff`, PATCH `/{id}/reschedule`) | `@StaffOnly` |
| `scheduling/management/ManagementMovingHistoryController` | `/api/v1/management/bookings/{bookingId}/moving-history` | `@StaffOnly` |
| `scheduling/management/ManagementResourceDowntimeController` | `/api/v1/management/resource-downtimes` (CRUD lịch nghỉ xe / nhân viên) | `@StaffOnly` |
| `scheduling/management/ManagementVehicleIncidentController` | `/api/v1/management/vehicle-incidents` (danh sách, `/{id}`, PATCH `/{id}/resolve`) | `@StaffOnly` |
| `claim/client/CustomerClaimController` | `/api/v1/bookings/{bookingId}/claims` (GET `/eligibility`, POST gửi multipart, GET danh sách, GET `/{claimId}`, POST `/{claimId}/attachments`) | `@CustomerOnly` + chủ đơn (kiểm ở service) |
| `claim/management/ManagementClaimController` | `/api/v1/management/claims` (danh sách, `/{id}`, PATCH `/{id}/investigate`, `/{id}/propose`, `/{id}/reject`) | `@StaffOnly` |
| `payment/management/ManagementPaymentController` | `/api/v1/management/payments/{id}/payee` (PUT nhập tài khoản giúp khách), `/api/v1/management/payments/bookings/{bookingId}/cancel-preview` (GET xem trước tiền cọc nếu hủy); `/refund` và `/manual` loại REFUND không vượt số đã thu (7011) | `@StaffOnly` cho API xem; `@AdminOnly` cho `/{id}/confirm`, `/{id}/reject`, `/manual`, `/refund` |
| `pricing/PublicPolicyController` | `/api/v1/public/policies` (GET mức cọc, mốc giờ, hạn), `/api/v1/public/policies/price-table` (GET bảng giá xe, nhân công) | công khai |
| `claim/admin/AdminClaimController` | `/api/v1/admin/claims/{id}` (PATCH `/approve`, `/return`, `/reject`) | `@AdminOnly` |
| `feedback/client/CustomerFeedbackController` | `/api/v1/bookings/{bookingId}/feedback` (POST, GET) | `@CustomerOnly` + chủ đơn |
| `feedback/client/FeedbackController` | `/api/v1/feedback` (danh sách công khai, `/summary`) | công khai |
| `feedback/admin/AdminFeedbackController` | `/api/v1/admin/feedback` (danh sách, PATCH `/{id}/status`) | `@AdminOnly` |
| `payroll/admin/AdminPayrollController` | `/api/v1/admin/payrolls` (GET `?month=yyyy-MM`, POST `/generate`, GET `/{id}`, PATCH `/{id}/unpaid-days`, PUT `/{id}/trips/{tripId}`, POST / DELETE `/{id}/adjustments`, PATCH `/{id}/approve`, `/{id}/reopen`, `/{id}/pay`) | `@AdminOnly` |
| `payroll/admin/AdminSalaryConfigController` | `/api/v1/admin/salary-configs` (GET, PUT `/staff/{staffId}`) | `@AdminOnly` |
| `payroll/PayslipController` | `/api/v1/payslips` (GET, GET `/{id}`, GET `/estimate`: tạm tính tháng này) | `@EmployeeOnly` (STAFF, COORDINATOR) + chỉ phiếu của mình, đã duyệt hoặc đã trả (kiểm ở service) |
| `report/admin/AdminDashboardController` | `/api/v1/admin/dashboard?from&to&top` | `@AdminOnly` |
| `inventory/admin/AdminMaterialController` | `/api/v1/admin/materials` | `@AdminOnly` |
| `inventory/management/ManagementInventoryController` | `/api/v1/management/materials` (+ `/{id}/transactions`), `/api/v1/management/inventory/{imports,damages,adjustments,low-stock,transactions}` | `@StaffOnly` |
| `inventory/management/ManagementMaterialSlipController` | `/api/v1/management/bookings/{bookingId}/material-slip` (POST lập, GET xem, GET `/suggestion`), `/api/v1/management/material-slips` (danh sách, `pending-bookings`, `/{id}`, PUT `/{id}/lines`, POST `/{id}/additional-issues`, PATCH `/{id}/confirm-return`) | `@StaffOnly` cho API xem; `@AdminOnly` cho lập phiếu, sửa dòng, xuất thêm, kiểm nhận |
| `inventory/field/FieldMaterialSlipController` | `/api/v1/field/moving-schedules/{scheduleId}/material-slip`, `/api/v1/field/material-slips/{id}/{receive,return}` | `@MoverOnly` + chỉ Leader của chuyến (kiểm ở service qua `MovingTripAccess`) |

### Quyền sở hữu dữ liệu (chống IDOR)

Annotation chỉ trả lời câu hỏi *"role này có được gọi API không"*. Câu hỏi *"user này có được xem bản ghi này không"* phải kiểm tra **ở tầng service**. Ví dụ `BookingServiceImpl#getBookingById` so sánh chủ đơn với `currentUserId` và ném `ERR_BOOKING_FORBIDDEN` nếu không khớp; `FieldSurveyServiceImpl` chỉ cho nhân viên thao tác lịch được phân công cho chính mình (`ERR_SURVEY_FORBIDDEN`).

---

## 4. Quy tắc phụ thuộc

### Sơ đồ phụ thuộc hiện tại

```
survey ────► booking, quotation, identity, common.storage
scheduling ► booking, identity, survey (SurveyStaffScheduleService, SurveyCrewService; cài đặt StaffExternalScheduleChecker), quotation (QuoteRevisionService, QuotationLookupService, QuoteService), inventory (cài đặt MovingTripAccess; MaterialSlipLookupService), pricing (PricingSettingsProvider, PriceBookLoader)
inventory ─► catalog (ServiceLookupService), booking (BookingWorkflowService, BookingCancelledEvent), quotation (QuotationLookupService), pricing (enum QuoteItemCategory), identity
quotation ─► booking (BookingWorkflowService, BookingAuditLogger, TruckOnlyBookingApprovedEvent), pricing (QuotePricingService, TruckOnlyEstimateService, PricingSettingsProvider), voucher (VoucherLookupService), identity
booking ──► pricing ──► catalog
   ├──────────────────► catalog
   ├──────────────────► identity
   └──────────────────► survey (chỉ đọc: SurveyRadiusPolicy lúc đặt đơn, SurveyLookupService khi Điều phối hủy CUSTOMER_FAULT)
voucher ──► booking (enum ServiceMode), identity     (pricing không phụ thuộc voucher)
claim ────► booking (BookingWorkflowService, BookingAuditLogger), scheduling (MovingScheduleLookupService.findClaimDeadline), payment (RefundService: phiếu chi bồi thường), identity, common.storage
payroll ──► scheduling (StaffWorkLookupService), identity (StaffRosterService, StaffLookupService), pricing (NoteFormat)
feedback ─► booking (BookingWorkflowService, BookingAuditLogger), identity
report ───► booking (BookingStatisticsService), payment (PaymentStatisticsService), claim (ClaimLookupService), feedback (FeedbackLookupService)

mọi module ──► common, security
security ◄──► identity        (ngoại lệ được chấp nhận)
```

- **Đảo phụ thuộc quotation / survey:** quotation cần biết "khảo sát mới nhất đã hoàn tất chưa" nhưng không được phụ thuộc survey (survey đã phụ thuộc quotation). Interface `SurveyCompletionChecker` đặt ở `quotation/service`, survey cài đặt (`SurveyCompletionCheckerImpl`).
- **Duyệt đơn thuê xe → báo giá hệ thống:** booking không gọi quotation. Điều phối duyệt đơn thuê xe thì booking phát `TruckOnlyBookingApprovedEvent` (kèm xe, số người, giờ thuê, lầu, vật tư, km đã lưu); `TruckOnlyApprovedQuotationListener` (quotation) lập báo giá hệ thống **trong cùng transaction**, lỗi tính giá làm thao tác duyệt rollback.
- **booking đọc survey, không ghi:** booking chỉ gọi hàm đọc của survey (`SurveyRadiusPolicy`, `SurveyLookupService`), các bean đó không phụ thuộc bean nào của booking nên không tạo vòng bean. Hủy CUSTOMER_FAULT (khách khai sai) chỉ được khi lần khảo sát đã chốt là PHOTO / VIDEO_CALL; ON_SITE (công ty đo sai) hoặc đơn không có khảo sát đã chốt (thuê xe) → 4009.
- **Sự kiện thay cho phụ thuộc ngược:** booking không gọi survey để dọn dữ liệu. Khi đơn bị hủy, booking phát `BookingCancelledEvent`; `BookingCancelledSurveyListener` (survey) hủy lịch khảo sát và bản nháp báo giá, `BookingCancelledInventoryListener` (inventory) xử lý phiếu vật tư của đơn: phiếu PREPARED thì hoàn kho toàn bộ `issued` (RETURN) và chuyển CANCELLED; RECEIVED / RETURN_PENDING thì giữ phiếu (hàng đang ở chỗ Leader, `log.warn`), `BookingCancelledMovingListener` (scheduling) trả xe và người: mọi phân công chưa CANCELLED → CANCELLED, ghi dòng `[CANCEL]` vào note chuyến, bằng native SQL, **trong cùng transaction**. Nơi hủy đơn khóa dòng chuyến trước khi khóa đơn (`TripScheduleGateway.lockScheduledStart`), cùng thứ tự chuyến → đơn → phiếu với thao tác của Leader; giờ hẹn của chuyến cũng là mốc tính hoàn / giữ cọc.
- **Hạn báo giá:** `valid_until` = min(lúc gửi + `quote_valid_hours`, giờ xe đi − `app.pricing.min-lead-hours`); còn ít hơn thì không gửi được (6009). Cọc về sau giờ đi không chốt đơn, lưu phiếu PENDING chờ Admin. Báo giá không cần cọc (voucher giảm hết): khách chấp nhận là đơn sang QUOTED_PENDING_SCHEDULE.
- **Cọc chuyển nhiều lần:** SePay báo thiếu thì phiếu DEPOSIT giữ PENDING (`PaymentRepository.findHeldDeposits`), QR của khách là số còn thiếu; lần chuyển làm đủ `deposit_required` chốt mọi phiếu cùng lúc. Báo giá mới có cọc thấp hơn số đã nhận thì khách bấm đồng ý (`deposit/confirm-received`). Đơn EXPIRED phát `BookingExpiredEvent`, payment hủy các phiếu chờ và lập phiếu REFUND trả lại.
- **Thanh toán cuối:** SePay báo tiền về khi đơn còn nợ thì `FinalPaymentServiceImpl.recordTransfer` ghi phiếu FINAL SUCCESS (`confirmed_by` null, nhật ký SYSTEM) và xét chuyển đơn COMPLETED. Chuyển thiếu thì khách chuyển tiếp số còn lại, dư thì `settleOverpaid` lập phiếu hoàn. Đơn đã thu đủ (chuyển trùng) hoặc khách chưa xác nhận quyết toán thì lưu PENDING kèm lý do chờ Admin. Tiền mặt do Admin ghi thu.
- **Báo giá lại đơn thuê xe:** bản đầu do hệ thống lập lúc duyệt; khách từ chối thì Điều phối / Admin lập bản mới qua cùng API báo giá, không cần khảo sát.
- **Dời lịch:** khách không tự đổi được giờ chuyển hay lịch khảo sát, chỉ gửi yêu cầu (`reschedule_requests`, mỗi đơn một yêu cầu chờ cho từng loại lịch). Lịch cũ, xe và người giữ nguyên tới khi Điều phối duyệt; duyệt thì `RescheduleRequestServiceImpl` gọi `CustomerRescheduleService.rescheduleByManagement` hoặc `SurveyManagementService.reschedule`. Giờ đi mới thiếu xe hoặc người thì không duyệt được (4010). Đơn bị hủy thì yêu cầu đang chờ tự đóng. Điều phối và người khảo sát vẫn đổi trực tiếp được. Đội đã xếp bận ở giờ mới thì trả xe và người, đơn về chờ xếp.
- **Khiếu nại (claim, T-05):** chỉ đơn FULL_PACKAGE, khách gửi sau khi xác nhận quyết toán và trước hạn `claim_window_hours`; mỗi đơn chỉ một khiếu nại chưa có kết quả. Điều phối nhận xử lý → đề xuất tiền đền (`agreed_amount` + căn cứ) → Admin duyệt (`approved_by`), trả lại hoặc từ chối. Tiền đền không trừ vào `final_amount` và không chặn đơn COMPLETED; duyệt đền thì lập luôn phiếu REFUND lý do CLAIM chờ Admin chuyển. Mọi bước ghi `booking_audit_logs` (`CLAIM_*`).
- **Lương (payroll):** lương tháng = lương cơ bản theo ngày công + max(0, công − mức đã gồm) + phụ cấp lái xe + thưởng − khấu trừ, với công = giờ làm × đơn giá giờ. Chỉ tính chuyến khách xác nhận bàn giao trong tháng; giờ làm lấy từ báo giá đang có hiệu lực. Lập và tính lại chỉ đổi bảng DRAFT; APPROVED khóa số, duyệt được khi tháng đã hết. Người bị thay sau khi chuyến bắt đầu vẫn có dòng công, Admin phải nhập giờ mới duyệt được. Mức lương lưu theo tháng áp dụng, không sửa được tháng đã có bảng lương duyệt. Điều phối cũng có hồ sơ `staff` (mã NV, không có kỹ năng) và hưởng lương tháng cố định: công giờ và phụ cấp lái xe luôn bằng 0; mọi chỗ xếp đội, phân khảo sát lọc theo role STAFF nên không gồm Điều phối.
- **Lịch vận chuyển (scheduling, schema v4):** mỗi đơn tối đa một chuyến; chuyến không có trạng thái riêng (trạng thái = `bookings.status` + `field_stage`). Mọi truy vấn trùng lịch dùng chung quy ước trong `helper/TripActivity`: chuyến còn giữ xe và người khi phân công ASSIGNED, đơn ở QUOTED_PENDING_SCHEDULE / ASSIGNED / IN_TRANSIT và `field_stage` chưa HANDED_OVER; lịch nghỉ (`resource_downtimes`) tính theo ngày. Thứ tự khóa: chuyến → đơn → xe → người (`ResourceLocks`, advisory lock theo id đã sắp). Đội đủ theo báo giá (`TeamRequirementEvaluator`: số xe từng loại, tổng số người, mỗi xe 1 tài xế, đúng 1 Leader) thì đơn QUOTED_PENDING_SCHEDULE → ASSIGNED; thiếu lại thì quay về. API nhận nhân viên theo `users.id` (`userId`, `staffUserId`), bảng phân công / lịch nghỉ lưu `staff.id`.

### Quy tắc

1. **Không phụ thuộc vòng** giữa các module.
2. **`common` không phụ thuộc vào module nào.**
3. **Module khác chỉ được gọi vào `service/` của một module**, không gọi thẳng `repository/` của module đó. Được phép dùng entity của module khác để tạo quan hệ JPA, ví dụ `Booking` → `Customer`.
4. **Ngoại lệ `security ↔ identity`:** `CustomUserDetailsService` cần `UserRepository` để nạp tài khoản, còn `AuthService` cần `JwtTokenProvider` để cấp token. Hai phần này gắn chặt với nhau theo bản chất nên được chấp nhận.

### Interface tra cứu dùng chung

Module khác thao tác dữ liệu của nhau qua các interface hẹp sau:

| Module cung cấp | Interface | Dùng bởi | Method |
|---|---|---|---|
| catalog | `ServiceLookupService` | pricing, booking, inventory (`findAllByIds` kiểm dịch vụ gắn hàng kho) | `findAllByIds`, `findByCode`, `getReference` |
| voucher | `VoucherService` | (sắp tới) Q-09 nhận mã lúc đặt đơn | `getValidVoucher`, `lockValidVoucher`, `getReference`. Không có hàm tăng / trả lượt: lượt đã dùng đếm từ `bookings.voucher_id` |
| voucher | `VoucherLookupService` | quotation (D-08: mọi version báo giá tính lại `discount_amount`) | `findRule(voucherId)` → `VoucherDiscountRule`; `discountFor(rule, amount)` hàm thuần: PERCENTAGE → min(amount × % , trần), FIXED_AMOUNT → min(số giảm, amount), làm tròn theo đồng, chưa đạt `min_order_value` → 0. Không kiểm lại hạn / is_active / lượt |
| pricing | `PricingService` | booking, quotation | `calculatePrice` (giá tham khảo), `calculate(PricingInput)` (báo giá chính thức) |
| identity | `StaffLookupService` | survey | `findActiveByRole`, `findSummary`, `getReference`, `isActiveStaffWithRole` |
| identity | `UserLookupService` | booking, quotation, survey, inventory | `getUserReference` |
| identity (booking, survey, scheduling cài đặt) | `AccountWorkloadGateway` | identity | `findOpenWork(userId)`: việc còn dang dở, chặn đổi vai trò / cho nghỉ việc |
| booking | `BookingWorkflowService` | survey, quotation, inventory (`getReference` gắn đơn vào giao dịch kho) | `getSnapshot` (có `voucherId`), `getItems`, `getRoute`, `changeStatus`, `updateRouteAccess`, `getReference`, `getItemReference`; quotation dùng `lockForUpdate`, `transitionStatus`, `recordAcceptedQuote`, `expire` |
| quotation | `QuotationDraftService` | survey | `expireOpenQuotations`, `expireDraft` (@Deprecated), `hasAcceptedQuotation`; các hàm bản nháp cũ còn giữ chữ ký, xóa khi M4 bản mới merge |
| quotation | `QuoteService` | booking (qua `TruckOnlyBookingApprovedEvent`) | `createSystemQuoteForTruckOnly` |
| quotation | `QuoteRevisionService` | scheduling (`FieldRevisionServiceImpl`: Leader lập bản phát sinh; `FieldSettlementServiceImpl`: quyết toán, settlement = true), (sắp tới) M8 vật tư thực dùng | `revise(bookingId, QuoteChanges, actor, note[, settlement])` |
| quotation | `QuotationLookupService` | inventory, scheduling (chặn bắt đầu chuyến), (sắp tới) M6, M9, M11 | `findEffective(bookingId)`: bản ACCEPTED mới nhất kèm dòng; `hasPendingRevision(bookingId)`: còn bản phát sinh SENT (không hạn) chờ khách; `findPendingRevisionId(bookingId)`: id bản đó (khách xác nhận quyết toán thì chấp nhận luôn); `isLatestRejected(bookingId)`: version mới nhất đang REJECTED (chặn khách xác nhận quyết toán, 8020) |
| quotation (survey cài đặt) | `SurveyCompletionChecker` | quotation | `isLatestSurveyCompleted` |
| quotation (survey cài đặt) | `SurveyQuoteGateway` | quotation | `isLatestSurveyor` (STAFF chỉ gửi báo giá đơn mình khảo sát); `submitLatestSurvey` (gửi báo giá: chốt khảo sát SUBMITTED, trả id ghi `quotations.survey_id`) |
| survey | `SurveyCrewService` | scheduling (API Leader) | `getItemsForMoving`, `recordCondition`, `addExtraItem` (đồ phát sinh kèm `pickup_condition`), `uploadPhoto` |
| survey | `SurveyStaffScheduleService` | (sau này) điều phối vận chuyển | `hasSurveyBetween`: nhân viên có lịch khảo sát trong khoảng giờ không |
| survey (module khác cài đặt) | `StaffExternalScheduleChecker` | survey | `isBusy`: điểm mở rộng để lịch vận chuyển chặn trùng lịch khảo sát; cài đặt bởi `scheduling/MovingStaffScheduleChecker` (bận khi có chuyến còn giữ người trùng giờ hoặc có lịch nghỉ trong `resource_downtimes`) |
| scheduling | `MovingScheduleLookupService` | (sắp tới) P-07 thanh toán cuối, T-05 khiếu nại | `getReference`, `getSnapshot`, `lockForUpdate`, `isAssigned` (nhân viên có phân công ASSIGNED); snapshot trả `fieldStage` (schema v4 không có trạng thái chuyến); `findWaitFee(bookingId)` cho P-07 (phí chờ `moving_schedules.wait_fee`, chưa có chuyến → 0; quyết toán và xác nhận đều chặn khi đồng hồ còn chạy nên sau xác nhận số này đã đủ); `isHandoverConfirmed(bookingId)`: khách đã xác nhận quyết toán (P-07 chỉ mở thanh toán FINAL khi true); `isWithinClaimWindow(bookingId)`: còn trong `handover_confirmed_at` + `claim_window_hours` (T-05) |
| booking (scheduling cài đặt) | `TripScheduleGateway` | booking | `lockScheduledStart(bookingId)`: khóa dòng chuyến, trả giờ hẹn; đơn chưa có chuyến → rỗng |
| booking (scheduling cài đặt bằng `TripCapacityService`) | `TripCapacityGateway` | booking, quotation | `findShortages(start, end, vehicles, workers, bookingId)`: thiếu xe từng loại, tài xế, người trong khung giờ, tính cả đơn đã cọc chưa xếp đội (`QuotationLookupService.findHeldOrders`). Duyệt đơn thuê xe hoặc gửi báo giá mà thiếu → 4010; khách chấp nhận hoặc lấy QR cọc mà hết chỗ → 4011. Không giữ chỗ, lúc gán xe vẫn kiểm lại |
| booking | `BookingWorkflowService.confirmDistance` | quotation (`QuoteServiceImpl`) | Người lập báo giá chốt lại km (`CreateQuoteRequest.distanceKm`), ghi vào lộ trình trước khi tính giá, có nhật ký `ROUTE_DISTANCE_CONFIRMED` |
| booking | `BookingWorkflowService.changeDesiredStart` | scheduling (`CustomerRescheduleServiceImpl`) | Ghi giờ đi mới khi Điều phối hoặc người khảo sát dời lịch |
| payment | `DepositCreditLedger` (nội bộ module) | payment | Cọc bảo lưu 3 tháng (`deposit_credits`): `grant` khi hủy đơn với `cancel_mode = HOLD`, `consume` khi đơn sau đủ cọc (phiếu DEPOSIT mã `CREDIT-...`, báo cáo doanh thu bỏ qua) |
| payment | `RefundService` | payment (hủy đơn, thanh toán cuối), claim | Tiền trả lại khách. Mọi phiếu REFUND có `refund_reason` (DEPOSIT_CANCEL, CLAIM, OVERPAID, TRANSFER_RETURNED, OTHER) và tài khoản nhận (`payee_*`); `createPending`, `createCompensation` (một phiếu mỗi khiếu nại), `settleOverpaid` (gọi lại không lập trùng), `refundable` (hạn mức hoàn tay, không tính bồi thường), `previewCancel` |
| scheduling (payment cài đặt) | `DepositPaidGateway` | scheduling (quyết toán của khách) | `findDepositPaid(bookingId)`: tổng cọc SUCCESS |
| booking | sự kiện `BookingCancelledEvent` | survey, inventory, scheduling, (sắp tới) P-08 hoàn tiền theo `cancelMode` | Phát khi đơn bị hủy (khách hoặc nhân viên) |
| inventory | `MaterialSlipLookupService` | (sắp tới) P-07 xét đơn COMPLETED | `isSlipReturned(bookingId)`, `hasSlip(bookingId)` |
| inventory | sự kiện `MaterialSlipReturnedEvent` | (sắp tới) P-07 | Phát khi Admin kiểm nhận phiếu (RETURN_PENDING → RETURNED), trong cùng transaction |
| inventory (scheduling cài đặt) | `MovingTripAccess` | inventory | `findBookingIdOfSchedule`, `isLeader`, `lockTrip` (khóa chuyến trước khi khóa phiếu), `markMaterialsPicked` (field_stage → MATERIALS_PICKED). Cài đặt: `scheduling/MovingTripAccessImpl` (native SQL trên `field_stage`, `is_leader`; entity `MovingSchedule` map các cột này chỉ-đọc). Bean cài đặt không được phụ thuộc ngược service phiếu vật tư |
| booking | sự kiện `TruckOnlyBookingApprovedEvent` | quotation | Phát khi Điều phối duyệt đơn thuê xe |
| scheduling | `MovingScheduleLookupService.findClaimDeadline` | claim (T-05) | Hạn khiếu nại = `handover_confirmed_at` + `claim_window_hours`; chưa xác nhận quyết toán → rỗng |
| scheduling | `StaffWorkLookupService` | payroll | `findTripWork(from, to)`: công của từng người trên các chuyến bàn giao trong khoảng, gồm người bị thay giữa chuyến; `findLeaves(staffId, from, to)` |
| identity | `StaffRosterService` | payroll | `findAll`, `findById`, `getReference` theo `staff.id`, kể cả người đã nghỉ việc |
| booking | `BookingStatisticsService` | report (T-07) | `countByStatus()`, `countCreatedByStatus(from, to)`, `topServices(from, to, limit)` (JPQL tổng hợp, bỏ đơn CANCELLED / EXPIRED) |
| payment | `PaymentStatisticsService` | report (T-07) | `summarizeRevenue(from, to)`: phiếu SUCCESS theo ngày xác nhận, cọc + cuối − hoàn − bồi thường (`compensated`, tách riêng `refunded`), kèm từng ngày; `summarizeReceivables()`: dùng lại truy vấn công nợ P-09 |
| claim | `ClaimLookupService` | report (T-07) | `summarize(from, to)`: số khiếu nại theo trạng thái, số đang chờ xử lý, tổng tiền đền đã duyệt |
| feedback | `FeedbackLookupService` | report (T-07) | `summarize(from, to)`: số đánh giá, điểm trung bình, phân bố 1–5, số đang ẩn |
| payment | `PaymentLookupService` | (sắp tới) M11 khiếu nại | `getCollection(bookingId)`, `getCollections(ids)` (một truy vấn) → `BookingCollection`: `depositPaid`, `finalPaid`, `refunded`, `compensated`, `totalPaid()`, `netCollected()`; chỉ phiếu SUCCESS, đơn không có phiếu trả 0. Công nợ (P-09, `PaymentRepository.findReceivables`) đọc `wait_fee` / `handover_confirmed_at` qua entity `MovingSchedule` (chỉ đọc, JPQL) để lọc và phân trang trong DB |

`ServiceLookupService` tách riêng khỏi `ServiceCatalogService` (API cho controller), nên module khác chỉ phụ thuộc đúng phần cần dùng. Interface này do một bean riêng (`ServiceLookupServiceImpl`) cài đặt, không dùng chung bean với `ServiceCatalogServiceImpl`: mock hay thay đổi một bên không ảnh hưởng bên kia.

### Ngoại lệ tạm thời của quy tắc 3

| Module | Class | Đang gọi thẳng | Ghi chú |
|---|---|---|---|
| booking | `BookingServiceImpl` | `identity.UserRepository`, `identity.CustomerRepository` | Thuộc phạm vi module identity (người phụ trách khác); chờ identity cung cấp interface tra cứu |
| booking | `BookingManagementServiceImpl` | `identity.UserRepository` | Như trên |

Code mới **không được** thêm vào danh sách này.

---

## 5. Quy ước đặt tên và lưu ý

- **Controller:** `Admin*Controller` cho vùng `ADMIN`, `Management*Controller` cho vùng `MANAGEMENT`, tên thường cho phía người dùng.
- **Service:** interface `XxxService` đặt trong `service/`, cài đặt `XxxServiceImpl` đặt trong `service/impl/`.
- **Trùng tên `BookingService`:** module booking có cả **entity** `entity.BookingService` (dịch vụ trong một đơn, bảng `booking_services`) và **interface** `service.BookingService`. File nào dùng cả hai thì import interface, còn entity viết tên đầy đủ: `com.example.house_moving_service.modules.booking.entity.BookingService`.
- **Lỗi nghiệp vụ:** ném `AppException(ErrorCode.XXX, args...)`, không ném exception thô. `GlobalExceptionHandler` chuyển lỗi thành `ApiResponse` theo format chung.
- **Response:** mọi API trả về `ApiResponse<T>`, có phân trang thì dùng `PageResponse<T>`.

---

## 6. Database và migration

- Schema do **Flyway** quản lý (`src/main/resources/db/migration`). Hibernate chạy với `ddl-auto: none`: entity lệch với schema thì app vẫn khởi động, nhưng truy vấn vào cột/bảng lệch sẽ lỗi lúc chạy.
- Migration hiện có (DB v3, làm lại từ đầu):
  - `V1__schema.sql`: toàn bộ schema, sinh từ file của leader `SE100_DB_Final.sql` bằng `scripts/convert-leader-schema.js`. Đừng sửa tay. Báo cáo so sánh và danh sách giá trị enum ở `scripts/convert-leader-schema.report.md`.
  - `V2__seed.sql`: dữ liệu mẫu.
  - `V5__m9_deposit_credits.sql`: cọc bảo lưu; `V6__m2_password_reset_tokens.sql`: liên kết đặt lại mật khẩu; `V7__m9_refund_payee_and_reason.sql`: lý do hoàn, khiếu nại được đền, tài khoản khách nhận tiền; `V8__payroll.sql`: mức lương, bảng lương, công từng chuyến, khoản thưởng / khấu trừ (kèm mức lương khởi tạo cho nhân viên đang có); `V9__payroll_hourly.sql`: đổi sang tính công theo giờ, bỏ phụ cấp Leader; `V10__coordinator_payroll.sql`: hồ sơ nhân viên và mức lương khởi tạo cho Điều phối.
- **Enum định nghĩa trong Java**, DB lưu `varchar(50)`, không có CHECK constraint. Đổi giá trị enum thì chỉ sửa enum Java, không cần migration.
- **Không sửa migration đã chạy**, vì Flyway sẽ báo lỗi checksum trên mọi máy đã chạy migration đó. Muốn thay đổi thì tạo migration mới.
- Migration mới đánh số tăng dần, tên kèm module: pull bản mới nhất, lấy số lớn nhất + 1, ví dụ `V3__m2_add_xxx.sql`. Merge mà trùng số thì đổi số file của mình lên số tiếp theo.

---

## 7. Cấu hình

- File cấu hình: `src/main/resources/application.yml`. Giá trị riêng của từng máy đặt trong `backend/.env` (đã gitignore; mẫu ở `.env.example`).
- Các nhóm cấu hình của ứng dụng:

| Prefix | Class đọc | Nội dung |
|---|---|---|
| `app.jwt.*` | `JwtTokenProvider`, `RefreshTokenService` | Secret, thời hạn access token (mặc định 15 phút), refresh token (mặc định 1 ngày) |
| `app.pricing.*` | `pricing/config/PricingProperties` | Lead time tối thiểu, số km đã gồm trong giá xe, hệ số đường vòng Haversine, mốc hẻm sâu (`deep-alley-meters`), lịch quét báo giá quá hạn (`quote-expiry-cron`). Hạn báo giá lấy từ `pricing_settings.quote_valid_hours` (Admin sửa được) |
| `app.map.*` | `pricing/config/MapApiProperties` | Bật/tắt, nhà cung cấp (Goong), API key, timeout |
| `app.survey.*` | `survey/config/SurveyProperties` | Số phút được bắt đầu sớm, số tệp đính kèm tối đa, số video tối đa |
| `app.storage.*` | `common/storage/StorageProperties` | Nhà cung cấp (`MINIO` hoặc để trống), thời hạn link tải, thông tin MinIO |
| `app.account.*` | `identity/config/AccountProperties` | Địa chỉ giao diện, người gửi thư, hạn liên kết đặt mật khẩu |
| `spring.mail.*` | Spring Boot | SMTP (`SMTP_HOST`, ...); trống `SMTP_HOST` thì liên kết đặt mật khẩu in ra console |

- **Biến bắt buộc:** `MAP_API_KEY` (không có giá trị mặc định). Các biến khác (`DB_*`, `SERVER_PORT`, `JWT_*`, …) đều có mặc định trong `application.yml`.
- **Lưu trữ tệp:** `STORAGE_PROVIDER=MINIO` cùng `MINIO_ENDPOINT`, `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY`, `MINIO_BUCKET`. Để trống `STORAGE_PROVIDER` thì app vẫn chạy, chỉ API upload báo `ERR_FILE_STORAGE`. Chạy MinIO local: `docker compose up -d minio` (`backend/docker-compose.yml`).
- **Giờ nghiệp vụ:** module survey dùng bean `Clock` múi giờ `Asia/Ho_Chi_Minh` (`SurveyClockConfig`); test thay bằng đồng hồ cố định / chỉnh được.

---

## 8. Checklist thêm module mới

1. Tạo `modules/<tên>/` với các sub-package cần thiết (mục 2).
2. Entity và migration `V<n>__...sql` (mục 6).
3. Interface service trong `service/`, cài đặt trong `service/impl/`. Module khác chỉ gọi qua interface.
4. Controller đặt đúng vùng URL và gắn annotation phân quyền (mục 3). Cần kiểm tra quyền sở hữu thì làm ở service.
5. Lỗi mới thì thêm vào `common/exception/ErrorCode`.
6. Test ở package tương ứng trong `src/test/java`.
7. Kiểm tra phụ thuộc theo mục 4 (không vòng, không gọi thẳng repository của module khác).
8. Cập nhật file này: cây ở mục 1, bảng ở mục 2 và 3, sơ đồ ở mục 4.

---

## 9. Lịch sử tái cấu trúc

| PR | Nội dung |
|---|---|
| #10 | Phân quyền theo vùng URL (`AccessZones`) và 4 annotation phân quyền |
| #11 | Tách `common/` và chia `security/` thành `jwt/`, `userdetails/`, `handler/` |
| #12 | Tách module `identity` |
| #13 | Tách module `catalog`; đổi tên `PublicServiceController` → `ServiceCatalogController` |
| #14 | Tách module `voucher` |
| #15 | Tách module `pricing` |
| #16 | Tách module `booking`, hoàn tất chia module |
| #17 | Thêm file tài liệu kiến trúc này |
| #18 | Tách `VoucherService` cho pricing / booking |
| #20 | Tách `ServiceLookupService` khỏi `ServiceCatalogService` |
| Nhánh `feat/survey-management` (chưa merge) | Module `survey` (lịch, phân công, hiện trường, tệp MinIO, khách xem), skeleton `quotation`, vùng `FIELD`; hoàn thiện tính giá: `fee_category`, `services.code`, `PricingEngine`, phụ phí tự động, `PricingService#calculate` |
