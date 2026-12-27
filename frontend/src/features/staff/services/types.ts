/** Kiểu dữ liệu màn người khảo sát (F-08) theo DTO backend develop-v3 (survey/dto/response). */
import type { BookingRouteResponse, PricingResult, SurveyAttachment, SurveyMethod, SurveyStatus, SurveyTimeSlot } from '@/features/customer/services/types';
import type { SurveySummary } from '@/features/coordinator/services/types';

export type { PricingResult, SurveyAttachment, SurveySummary };

export interface SurveyItem {
  id: number;
  itemName: string;
  quantity: number;
  isFragile: boolean;
  disassemblyRequired: boolean;
  note: string | null;
  pickupCondition: string | null;
  dropoffCondition: string | null;
}

export interface SurveyItemRequest {
  itemName: string;
  quantity: number;
  isFragile?: boolean;
  disassemblyRequired?: boolean;
  note?: string;
}

/** GET /api/v1/field/surveys/{id}. */
export interface FieldSurvey {
  id: number;
  status: SurveyStatus;
  surveyMethod: SurveyMethod;
  surveyDate: string | null;
  timeSlot: SurveyTimeSlot | null;
  assignedAt: string | null;
  assignNote: string | null;
  booking: {
    bookingId: number;
    bookingCode: string;
    contactName: string;
    contactPhone: string;
    desiredStartAt: string;
    note: string | null;
    /** Dịch vụ khách chọn lúc đặt. */
    requestedServices?: string[];
  };
  route: BookingRouteResponse | null;
  items: SurveyItem[];
}

/** GET /api/v1/field/surveys/{id}/resource-availability: xe và người còn rảnh theo ngày. */
export interface ResourceAvailability {
  surveyId: number;
  bookingId: number;
  desiredStartAt: string;
  days: {
    date: string;
    windowStart: string;
    windowEnd: string;
    availableStaff: number;
    totalStaff: number;
    vehicles: { vehicleTypeId: number; vehicleTypeName: string; available: number }[];
  }[];
}

/** GET /api/v1/field/surveys/{id}/slot-check: giờ khách chọn còn xe và người không, giờ nào trong ngày còn. */
export interface SlotCheck {
  bookingId: number;
  desiredStartAt: string;
  /** Những gì thiếu ở giờ hiện tại, rỗng = đủ. */
  shortages: string[];
  date: string;
  /** Các giờ đi chẵn trong ngày date còn đủ, dạng "HH:mm". */
  freeStartTimes: string[];
}

export interface QuoteServiceLine {
  serviceId: number;
  quantity: number;
  note?: string;
}

/** Thân POST /api/v1/field/bookings/{bookingId}/quotations. */
export interface FieldQuoteRequest {
  /** Km người khảo sát chốt lại; bỏ trống thì giữ km của đơn. */
  distanceKm?: number;
  vehicles: { vehicleTypeId: number; quantity: number }[];
  /** Tổng số người đi, gồm tài xế. */
  workers: number;
  estimatedHours: number;
  floorsFrom?: number;
  floorsTo?: number;
  alleyFromM?: number;
  alleyToM?: number;
  materials?: QuoteServiceLine[];
  extras?: QuoteServiceLine[];
  /** Khoản ngoài bảng giá: bắt buộc tên, đơn giá và lý do. */
  offCatalog?: { name: string; category: string; unit: string; quantity: number; unitPrice: number; note: string }[];
  note?: string;
}

/** Thân POST /api/v1/pricing/preview: như trên, thêm km. */
export interface PricingPreviewRequest extends Omit<FieldQuoteRequest, 'note'> {
  distanceKm: number;
  depotToPickupKm: number;
  depotToDropoffKm: number;
}
