import { ApiError, http } from '@/services/httpClient';
import type { Feedback } from './types';

const base = (bookingId: number) => `/api/v1/bookings/${bookingId}/feedback`;

/** Đánh giá đơn của khách (F-05): mỗi đơn hoàn tất đánh giá một lần, không sửa được. */
export const feedbackApi = {
  /** null = chưa đánh giá (backend trả 404). */
  get: (bookingId: number, signal?: AbortSignal) =>
    http.get<Feedback>(base(bookingId), { signal }).catch((e: unknown) => {
      if (e instanceof ApiError && e.status === 404) return null;
      throw e;
    }),

  create: (bookingId: number, rating: number, comment: string) =>
    http.post<Feedback>(base(bookingId), { rating, comment: comment.trim() || undefined }),
};
