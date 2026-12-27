/**
 * Kiểu dữ liệu màn Điều phối (F-08) theo DTO backend develop-v3.
 * Đơn hàng, lộ trình, khảo sát của khách dùng chung kiểu ở @/features/customer/services/types.
 */
import type { BookingStatus, FieldStage, ServiceMode, SurveyMethod, SurveyStatus, SurveyTimeSlot } from '@/features/customer/services/types';
import type { StaffSkill } from '@/types';

export type { BookingStatus, FieldStage, ServiceMode, SurveyMethod, SurveyStatus, SurveyTimeSlot };

// ---------- Khảo sát (survey/dto/response) ----------

export interface SurveyStaff {
  /** users.id; dùng làm staffId khi phân người. */
  userId: number;
  staffCode: string;
  fullName: string;
}

export interface SurveySummary {
  id: number;
  bookingId: number;
  bookingCode: string;
  contactName: string;
  contactPhone: string;
  pickupAddress: string;
  surveyMethod: SurveyMethod;
  /** null với khảo sát qua ảnh. */
  surveyDate: string | null;
  timeSlot: SurveyTimeSlot | null;
  staff: SurveyStaff | null;
  status: SurveyStatus;
  createdAt: string;
  assignedAt: string | null;
  desiredStartAt: string;
  bookingCreatedAt: string;
  attachmentCount: number;
  /** Chưa nộp mà giờ đi đã gần hoặc đã qua. */
  departureSoon: boolean;
}

/** Bộ lọc nhanh: ảnh đã đủ chờ phân / đã phân chưa nộp / đang chờ khách gửi ảnh. */
export type SurveyQueue = 'PHOTO_READY' | 'ASSIGNED_NOT_SUBMITTED' | 'WAITING_PHOTOS';

export interface SurveyFilter {
  status?: SurveyStatus;
  queue?: SurveyQueue;
  bookingCode?: string;
  page?: number;
  size?: number;
}

export interface SurveyorOption {
  userId: number;
  staffCode: string;
  fullName: string;
  /** Số khảo sát qua ảnh đang giữ mà chưa nộp. */
  photoSurveysHeld: number;
}

export interface StaffAvailability {
  staffId: number;
  fullName: string;
  date: string;
  slots: { slot: SurveyTimeSlot; available: boolean; reason: 'SURVEY' | 'OTHER_SCHEDULE' | null; surveyId: number | null }[];
}

// ---------- Lịch vận chuyển (scheduling/dto/response) ----------

export type StaffAssignmentRole = 'DRIVER' | 'LOADER';

export interface ScheduleStaff {
  assignmentId: number;
  staffId: number;
  userId: number;
  staffCode: string;
  fullName: string;
  phoneNumber: string | null;
  role: StaffAssignmentRole;
  vehicleId: number | null;
  licensePlate: string | null;
  leader: boolean;
  status: string;
}

export interface ScheduleVehicle {
  assignmentId: number;
  vehicleId: number;
  licensePlate: string;
  vehicleTypeId: number;
  vehicleTypeName: string;
  capacityTons: number;
  status: string;
}

export interface ScheduleDetail {
  bookingId: number;
  bookingCode: string;
  bookingStatus: BookingStatus;
  /** Đối chiếu với báo giá đang hiệu lực: đủ xe, đủ người chưa. */
  team: {
    complete: boolean;
    quotationId: number | null;
    requiredWorkers: number;
    assignedWorkers: number;
    vehicles: { vehicleTypeId: number; vehicleTypeName: string; required: number; assigned: number }[];
    missing: string[];
  };
  schedule: {
    id: number;
    fieldStage: FieldStage;
    scheduledStartAt: string;
    scheduledEndAt: string;
    waitingMinutes: number | null;
    waitFee: number | null;
    /** Chỉ dòng đang hiệu lực được dùng; dòng đã hủy có status khác ASSIGNED. */
    staff: ScheduleStaff[];
    vehicles: ScheduleVehicle[];
    createdAt: string;
    updatedAt: string;
  };
}

export interface AvailableVehicle {
  id: number;
  licensePlate: string;
  vehicleTypeId: number;
  vehicleTypeName: string;
  capacityTons: number;
  status: string;
  note: string | null;
}

/** GET /api/v1/management/moving-schedules/capacity. */
export interface TripCapacity {
  /** Loại không còn xe nào thì không có trong danh sách. */
  vehicles: { vehicleTypeId: number; vehicleTypeName: string; capacityTons: number; available: number }[];
  drivers: number;
  staff: number;
  totalStaff: number;
}

export interface AvailableStaff {
  userId: number;
  staffId: number;
  staffCode: string;
  fullName: string;
  /** Hạng bằng lái; không có = không lái xe được. */
  licenseClass?: string | null;
  /** Kỹ năng khai trong hồ sơ nhân viên. */
  skills?: StaffSkill[] | null;
  available: boolean;
  busyReason?: string | null;
}

export interface AssignStaffItem {
  userId: number;
  role: StaffAssignmentRole;
  /** Bắt buộc khi role = DRIVER. */
  vehicleId?: number | null;
  /** Backend bắt buộc gửi kể cả false. */
  leader: boolean;
}

// ---------- Sự cố xe (scheduling/dto/response/VehicleIncidentResponse) ----------

export type IncidentStatus = 'REPORTED' | 'RESOLVED';
export type VehicleIncidentKind = 'ENGINE' | 'TIRE' | 'ELECTRIC' | 'BRAKE' | 'ACCIDENT' | 'OTHER';

export interface VehicleIncident {
  id: number;
  scheduleId: number;
  bookingId: number;
  vehicleId: number;
  licensePlate: string;
  kind: VehicleIncidentKind;
  description?: string | null;
  status: IncidentStatus;
  reportedBy?: number | null;
  reportedAt: string;
  replacementVehicleId?: number | null;
  replacementLicensePlate?: string | null;
  replacementDriverUserId?: number | null;
  replacementDriverName?: string | null;
  repairUntil?: string | null;
  resolvedBy?: number | null;
  resolvedAt?: string | null;
}

/** Mọi trường không bắt buộc; gửi rỗng = xe sửa tại chỗ, chuyến chạy tiếp. */
export interface ResolveIncidentRequest {
  replacementVehicleId?: number;
  replacementDriverUserId?: number;
  repairUntil?: string;
  note?: string;
}

// ---------- Đơn hàng phía quản lý ----------

/** Lý do Điều phối hủy đơn; quyết định cách xử lý tiền cọc. */
export type CancelCause = 'CUSTOMER_REQUEST' | 'CUSTOMER_FAULT' | 'COMPANY';

export interface BookingListFilter {
  status?: BookingStatus;
  serviceMode?: ServiceMode;
  bookingCode?: string;
  customerName?: string;
  customerPhone?: string;
  /** Giờ đi trong khoảng (LocalDateTime). */
  startFrom?: string;
  startTo?: string;
  page?: number;
  size?: number;
  /** Mặc định desiredStartAt,asc. */
  sort?: string;
}

// ---------- Lịch chuyến theo ngày, lịch nghỉ (scheduling) ----------

export interface ScheduleSummary {
  id: number;
  bookingId: number;
  bookingCode: string;
  bookingStatus: BookingStatus;
  fieldStage: FieldStage;
  scheduledStartAt: string;
  scheduledEndAt: string;
  actualStartAt: string | null;
  actualEndAt: string | null;
  leaderName: string | null;
  staffCount: number;
  licensePlates: string[];
}

export type DowntimeTarget = 'VEHICLE' | 'STAFF';
export type DowntimeReason = 'MAINTENANCE' | 'REPAIR' | 'INSPECTION' | 'LEAVE' | 'SICK' | 'OTHER';

export interface ResourceDowntime {
  id: number;
  target: DowntimeTarget;
  vehicleId?: number | null;
  licensePlate?: string | null;
  staffId?: number | null;
  staffUserId?: number | null;
  staffName?: string | null;
  reason: DowntimeReason;
  /** yyyy-MM-dd, tính cả hai đầu. */
  fromDate: string;
  toDate: string;
  note?: string | null;
  createdAt: string;
}

export interface DowntimeRequest {
  target: DowntimeTarget;
  vehicleId?: number;
  staffUserId?: number;
  reason: DowntimeReason;
  fromDate: string;
  toDate: string;
  note?: string;
}
