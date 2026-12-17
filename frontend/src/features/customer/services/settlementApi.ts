import { http } from '@/services/httpClient';
import type { Settlement } from './types';

const base = (bookingId: number) => `/api/v1/bookings/${bookingId}/settlement`;

/** Quyết toán phía khách (F-05): xem, xác nhận một lần. Từ chối bản quyết toán dùng quotationApi.reject. */
export const settlementApi = {
  get: (bookingId: number, signal?: AbortSignal) => http.get<Settlement>(base(bookingId), { signal }),

  confirm: (bookingId: number) => http.post<Settlement>(`${base(bookingId)}/confirm`),
};
