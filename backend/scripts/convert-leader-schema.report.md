# Báo cáo chuyển schema của leader thành V1__schema.sql

Sinh tự động bởi `backend/scripts/convert-leader-schema.js`. Đừng sửa tay.

## Kết quả tự kiểm tra

Mọi dòng của file gốc (trừ các khối `CREATE TYPE`) đều có trong V1, đúng thứ tự, giống hệt từng ký tự. Chỉ khác ở các dòng cột enum, và ở các dòng đó chỉ khác kiểu dữ liệu.

| Loại câu lệnh | File gốc | V1 |
|---|---:|---:|
| CREATE TYPE (enum) | 32 | 0 |
| CREATE TABLE | 37 | 37 |
| Khóa chính nhiều cột | 2 | 2 |
| CREATE UNIQUE INDEX | 5 | 5 |
| CREATE INDEX | 0 | 0 |
| ADD FOREIGN KEY | 67 | 67 |
| COMMENT ON | 84 | 84 |
| Cột đổi kiểu enum → varchar(50) | | 37 |

Số cột của từng bảng giữ nguyên:

| Bảng | Số cột |
|---|---:|
| users | 9 |
| roles | 7 |
| user_roles | 3 |
| refresh_tokens | 5 |
| customers | 5 |
| staff | 12 |
| staff_skills | 2 |
| pricing_settings | 16 |
| service_types | 5 |
| services | 10 |
| vehicle_types | 10 |
| vehicle_price_tiers | 5 |
| vehicles | 7 |
| resource_downtimes | 10 |
| inventory_items | 9 |
| bookings | 15 |
| booking_routes | 24 |
| booking_services | 5 |
| booking_vehicles | 4 |
| booking_audit_logs | 9 |
| survey_time_slots | 5 |
| booking_surveys | 12 |
| survey_items | 9 |
| survey_attachments | 11 |
| quotations | 24 |
| quotation_items | 12 |
| moving_schedules | 15 |
| schedule_vehicle_assignments | 7 |
| schedule_staff_assignments | 10 |
| vehicle_incidents | 13 |
| material_slips | 10 |
| material_slip_lines | 5 |
| inventory_transactions | 10 |
| payments | 11 |
| claims | 10 |
| claim_attachments | 5 |
| booking_feedback | 7 |

## 37 cột đổi kiểu

| Bảng | Cột | Kiểu enum trong file gốc |
|---|---|---|
| staff | work_status | staff_work_status |
| staff | license_class | license_class |
| staff_skills | skill | staff_skill |
| vehicles | status | vehicle_status |
| resource_downtimes | target | downtime_target |
| resource_downtimes | reason | downtime_reason |
| inventory_items | kind | material_kind |
| bookings | service_mode | service_mode |
| bookings | status | booking_status |
| bookings | cancel_mode | cancel_mode |
| booking_routes | pickup_house_type | house_type |
| booking_routes | dropoff_house_type | house_type |
| booking_audit_logs | actor_role | actor_role |
| booking_audit_logs | old_status | booking_status |
| booking_audit_logs | new_status | booking_status |
| booking_surveys | survey_method | survey_method |
| booking_surveys | status | survey_status |
| survey_attachments | file_type | attachment_type |
| survey_attachments | category | photo_category |
| survey_attachments | stage | attachment_stage |
| survey_attachments | source | attachment_source |
| quotations | status | quotation_status |
| quotation_items | category | quote_item_category |
| moving_schedules | field_stage | field_stage |
| schedule_vehicle_assignments | status | assignment_status |
| schedule_staff_assignments | role | trip_role |
| schedule_staff_assignments | status | assignment_status |
| vehicle_incidents | kind | vehicle_incident_kind |
| vehicle_incidents | status | incident_status |
| material_slips | status | material_slip_status |
| inventory_transactions | txn_type | inventory_txn_type |
| payments | payment_type | payment_type |
| payments | payment_method | payment_method |
| payments | status | payment_status |
| claims | status | claim_status |
| claim_attachments | file_type | attachment_type |
| booking_feedback | status | feedback_status |

## Giá trị hợp lệ của từng enum

Enum Java phải có đúng các giá trị này (DB không có CHECK constraint, chỉ code kiểm soát).

| Enum | Giá trị | Dùng ở cột |
|---|---|---|
| booking_status | NEW_PENDING_SURVEY, PENDING_REVIEW, SURVEYED_PENDING_CONFIRM, QUOTED_PENDING_SCHEDULE, ASSIGNED, IN_TRANSIT, PENDING_PAYMENT_OR_CLAIM, COMPLETED, CANCELLED, EXPIRED | bookings.status, booking_audit_logs.old_status, booking_audit_logs.new_status |
| service_mode | FULL_PACKAGE, TRUCK_ONLY | bookings.service_mode |
| house_type | GROUND_FLOOR, APARTMENT, DEEP_ALLEY | booking_routes.pickup_house_type, booking_routes.dropoff_house_type |
| survey_method | PHOTO, VIDEO_CALL, ON_SITE | booking_surveys.survey_method |
| survey_status | PENDING, ASSIGNED, SUBMITTED, CANCELLED | booking_surveys.status |
| photo_category | ROOMS, BIG, ACCESS, PARKING, OTHER | survey_attachments.category |
| attachment_type | IMAGE, VIDEO | survey_attachments.file_type, claim_attachments.file_type |
| attachment_source | CUSTOMER, SURVEYOR, CREW | survey_attachments.source |
| attachment_stage | SURVEY, PICKUP, DROPOFF | survey_attachments.stage |
| quotation_status | SENT, ACCEPTED, REJECTED, SUPERSEDED, EXPIRED | quotations.status |
| quote_item_category | VEHICLE, OUT_OF_AREA, LABOR, MATERIAL, SERVICE, SURCHARGE | quotation_items.category |
| payment_method | BANK_TRANSFER, CASH | payments.payment_method |
| payment_type | DEPOSIT, FINAL, REFUND | payments.payment_type |
| payment_status | PENDING, SUCCESS, FAILED, CANCELLED | payments.status |
| vehicle_status | ACTIVE, INACTIVE | vehicles.status |
| staff_skill | DRIVE, LOAD, ASSEMBLY | staff_skills.skill |
| license_class | B2, C | staff.license_class |
| staff_work_status | ACTIVE, RESIGNED | staff.work_status |
| downtime_target | VEHICLE, STAFF | resource_downtimes.target |
| downtime_reason | MAINTENANCE, REPAIR, INSPECTION, LEAVE, SICK, OTHER | resource_downtimes.reason |
| field_stage | NOT_STARTED, MATERIALS_PICKED, WORKING, MOVING, ARRIVED, HANDED_OVER | moving_schedules.field_stage |
| trip_role | DRIVER, LOADER | schedule_staff_assignments.role |
| assignment_status | ASSIGNED, CANCELLED | schedule_vehicle_assignments.status, schedule_staff_assignments.status |
| vehicle_incident_kind | ENGINE, TIRE, ELECTRIC, BRAKE, ACCIDENT, OTHER | vehicle_incidents.kind |
| incident_status | REPORTED, RESOLVED | vehicle_incidents.status |
| material_kind | CONSUMABLE, TOOL | inventory_items.kind |
| material_slip_status | PREPARED, RECEIVED, RETURNED | material_slips.status |
| inventory_txn_type | IN, OUT, RETURN, ADJUST | inventory_transactions.txn_type |
| claim_status | OPEN, INVESTIGATING, PENDING_APPROVAL, APPROVED, REJECTED | claims.status |
| cancel_mode | REFUND_FULL, REFUND_PARTIAL, FORFEIT | bookings.cancel_mode |
| actor_role | CUSTOMER, STAFF, COORDINATOR, ADMIN, SYSTEM | booking_audit_logs.actor_role |
| feedback_status | VISIBLE, HIDDEN | booking_feedback.status |
