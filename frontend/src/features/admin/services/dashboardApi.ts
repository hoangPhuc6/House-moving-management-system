import { http, type PageResponse } from '@/services/httpClient';
import type { AdminFeedback, DashboardResponse } from './types';

/** Dashboard Admin (F-05, T-07): số liệu tổng hợp theo khoảng ngày và đánh giá gần đây. */
export const dashboardApi = {
  /** from / to dạng yyyy-MM-dd, tính cả hai đầu; tối đa 366 ngày. */
  get: (params: { from: string; to: string; top?: number }, signal?: AbortSignal) =>
    http.get<DashboardResponse>('/api/v1/admin/dashboard', { params, signal }),

  recentFeedback: (size: number, signal?: AbortSignal) =>
    http.get<PageResponse<AdminFeedback>>('/api/v1/admin/feedback', { params: { page: 0, size, sort: 'createdAt,desc' }, signal }),

  /** Đánh giá của một đơn (mỗi đơn tối đa một đánh giá); null khi khách chưa đánh giá. */
  feedbackOf: (bookingCode: string, signal?: AbortSignal) =>
    http
      .get<PageResponse<AdminFeedback>>('/api/v1/admin/feedback', { params: { page: 0, size: 5, keyword: bookingCode }, signal })
      .then((r) => r.items.find((f) => f.bookingCode === bookingCode) ?? null),
};
