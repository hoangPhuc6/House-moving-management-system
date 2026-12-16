/**
 * Kiểu dữ liệu màn Điều phối (F-08) theo DTO backend develop-v3.
 * Đơn hàng, lộ trình, khảo sát của khách dùng chung kiểu ở @/features/customer/services/types.
 */
import type { BookingStatus, FieldStage, ServiceMode, SurveyMethod, SurveyStatus, SurveyTimeSlot } from '@/features/customer/services/types';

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

export interface AvailableStaff {
  userId: number;
  staffId: number;
  staffCode: string;
  fullName: string;
  /** Hạng bằng lái; không có = không lái xe được. */
  licenseClass?: string | null;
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
