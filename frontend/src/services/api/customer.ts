import { apiRequest } from './http';
import type {
  BookingDetailResponse,
  BookingStatus,
  BookingSummaryResponse,
  CatalogServiceType,
  CreateBookingRequest,
  CustomerSurvey,
  PageResponse,
  PhotoCategory,
  PricingResult,
  RouteCheckRequest,
  RouteCheckResponse,
  SurveyAttachment,
  SurveyTimeSlot,
  TruckOnlyEstimateRequest,
  UserProfile,
  VehicleTypeCatalog,
} from './types';

/** Các API phía khách hàng dùng cho luồng đặt đơn, xem và hủy đơn (F-02). */
export const customerApi = {
  /** Hồ sơ người đang đăng nhập: điền sẵn tên, SĐT liên hệ. */
  me: (signal?: AbortSignal) => apiRequest<UserProfile>('/api/users/me', { signal }),

  // ---------- Danh mục ----------
  serviceCatalog: (signal?: AbortSignal) =>
    apiRequest<CatalogServiceType[]>('/api/v1/services', { query: { grouped: true }, signal }),

  vehicleTypes: (signal?: AbortSignal) => apiRequest<VehicleTypeCatalog[]>('/api/v1/vehicle-types', { signal }),

  surveyTimeSlots: (signal?: AbortSignal) => apiRequest<SurveyTimeSlot[]>('/api/v1/survey-time-slots', { signal }),

  // ---------- Đặt đơn ----------
  checkRoute: (body: RouteCheckRequest, signal?: AbortSignal) =>
    apiRequest<RouteCheckResponse>('/api/v1/bookings/route-check', { method: 'POST', body, signal }),

  estimateTruckOnly: (body: TruckOnlyEstimateRequest, signal?: AbortSignal) =>
    apiRequest<PricingResult>('/api/v1/pricing/truck-only/estimate', { method: 'POST', body, signal }),

  createBooking: (body: CreateBookingRequest) =>
    apiRequest<BookingDetailResponse>('/api/v1/bookings', { method: 'POST', body }),

  // ---------- Đơn của tôi ----------
  listBookings: (params: { page?: number; size?: number; status?: BookingStatus } = {}, signal?: AbortSignal) =>
    apiRequest<PageResponse<BookingSummaryResponse>>('/api/v1/bookings', {
      query: { page: params.page ?? 0, size: params.size ?? 50, status: params.status },
      signal,
    }),

  getBooking: (id: number, signal?: AbortSignal) => apiRequest<BookingDetailResponse>(`/api/v1/bookings/${id}`, { signal }),

  cancelBooking: (id: number, reason: string) =>
    apiRequest<BookingDetailResponse>(`/api/v1/bookings/${id}/cancel`, { method: 'PATCH', body: { reason } }),

  // ---------- Khảo sát của đơn ----------
  listSurveys: (bookingId: number, signal?: AbortSignal) =>
    apiRequest<CustomerSurvey[]>(`/api/v1/bookings/${bookingId}/surveys`, { signal }),

  rescheduleSurvey: (bookingId: number, surveyId: number, body: { surveyDate: string; timeSlotId: number; reason?: string }) =>
    apiRequest<CustomerSurvey>(`/api/v1/bookings/${bookingId}/surveys/${surveyId}/reschedule`, { method: 'PATCH', body }),

  listAttachments: (bookingId: number, surveyId: number, signal?: AbortSignal) =>
    apiRequest<SurveyAttachment[]>(`/api/v1/bookings/${bookingId}/surveys/${surveyId}/attachments`, { signal }),

  uploadAttachment: (bookingId: number, surveyId: number, file: File, info: { category?: PhotoCategory; subject?: string }) => {
    const form = new FormData();
    form.append('file', file);
    if (info.category) form.append('category', info.category);
    if (info.subject?.trim()) form.append('subject', info.subject.trim());
    return apiRequest<SurveyAttachment>(`/api/v1/bookings/${bookingId}/surveys/${surveyId}/attachments`, { method: 'POST', form });
  },

  deleteAttachment: (bookingId: number, surveyId: number, attachmentId: number) =>
    apiRequest<void>(`/api/v1/bookings/${bookingId}/surveys/${surveyId}/attachments/${attachmentId}`, { method: 'DELETE' }),
};
