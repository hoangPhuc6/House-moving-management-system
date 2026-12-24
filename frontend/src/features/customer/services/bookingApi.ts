import { http, type PageResponse } from '@/services/httpClient';
import type {
  BookingDetailResponse,
  BookingStatus,
  BookingSummaryResponse,
  CreateBookingRequest,
  CustomerMovingHistory,
  PricingResult,
  RouteCheckRequest,
  RouteCheckResponse,
  TruckOnlyEstimateRequest,
} from './types';

/** Đặt đơn, xem và hủy đơn của khách (F-02). */
export const bookingApi = {
  checkRoute: (body: RouteCheckRequest, signal?: AbortSignal) =>
    http.post<RouteCheckResponse>('/api/v1/bookings/route-check', body, { signal }),

  estimateTruckOnly: (body: TruckOnlyEstimateRequest, signal?: AbortSignal) =>
    http.post<PricingResult>('/api/v1/pricing/truck-only/estimate', body, { signal }),

  create: (body: CreateBookingRequest) => http.post<BookingDetailResponse>('/api/v1/bookings', body),

  list: (params: { page?: number; size?: number; status?: BookingStatus } = {}, signal?: AbortSignal) =>
    http.get<PageResponse<BookingSummaryResponse>>('/api/v1/bookings', {
      params: { page: params.page ?? 0, size: params.size ?? 50, status: params.status },
      signal,
    }),

  get: (id: number, signal?: AbortSignal) => http.get<BookingDetailResponse>(`/api/v1/bookings/${id}`, { signal }),

  /** Chuyến của đơn: bước hiện trường, phí chờ, biển số xe, Leader. */
  movingHistory: (id: number, signal?: AbortSignal) =>
    http.get<CustomerMovingHistory>(`/api/v1/bookings/${id}/moving-history`, { signal }),

  /** holdDeposit: hủy sát giờ thì bảo lưu cọc 3 tháng thay vì mất cọc. */
  cancel: (id: number, reason: string, holdDeposit = false) =>
    http.patch<BookingDetailResponse>(`/api/v1/bookings/${id}/cancel`, { reason, holdDeposit }),

  /** Khách dời giờ xe đi; startAt dạng yyyy-MM-ddTHH:mm:ss. */
  reschedule: (id: number, startAt: string) =>
    http.patch<{ startAt: string; teamReleased: boolean }>(`/api/v1/bookings/${id}/reschedule`, { startAt }),
};
