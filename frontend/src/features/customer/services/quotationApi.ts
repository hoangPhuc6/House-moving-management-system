import { http } from '@/services/httpClient';
import type { Quotation } from './types';

const base = (bookingId: number) => `/api/v1/bookings/${bookingId}/quotations`;

/** Báo giá của đơn phía khách (F-03): xem các phiên bản, chấp nhận bản phát sinh, từ chối. */
export const quotationApi = {
  /** Mọi phiên bản, mới nhất trước. */
  list: (bookingId: number, signal?: AbortSignal) => http.get<Quotation[]>(base(bookingId), { signal }),

  accept: (bookingId: number, quotationId: number) => http.patch<Quotation>(`${base(bookingId)}/${quotationId}/accept`),

  reject: (bookingId: number, quotationId: number, reason?: string) =>
    http.patch<Quotation>(`${base(bookingId)}/${quotationId}/reject`, { reason: reason?.trim() || undefined }),
};
