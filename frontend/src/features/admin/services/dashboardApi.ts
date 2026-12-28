import { http, type PageResponse } from '@/services/httpClient';
import type { AdminFeedback, DashboardResponse, FeedbackFilter, FeedbackStatus } from './types';

/** Dashboard Admin (F-05, T-07): số liệu tổng hợp theo khoảng ngày và đánh giá gần đây. */
export const dashboardApi = {
  /** from / to dạng yyyy-MM-dd, tính cả hai đầu; tối đa 366 ngày. */
  get: (params: { from: string; to: string; top?: number }, signal?: AbortSignal) =>
    http.get<DashboardResponse>('/api/v1/admin/dashboard', { params, signal }),

  /** Mọi đánh giá (cả đang ẩn), mới nhất trước. */
  feedbacks: (f: FeedbackFilter, signal?: AbortSignal) =>
    http.get<PageResponse<AdminFeedback>>('/api/v1/admin/feedback', { params: { ...f, sort: 'createdAt,desc' }, signal }),

  /** Ẩn / hiện đánh giá trên trang chủ; đánh giá ẩn vẫn tính vào số liệu dashboard. */
  setFeedbackStatus: (id: number, status: FeedbackStatus) => http.patch<AdminFeedback>(`/api/v1/admin/feedback/${id}/status`, { status }),

  /** Đánh giá của một đơn (mỗi đơn tối đa một đánh giá); null khi khách chưa đánh giá. */
  feedbackOf: (bookingCode: string, signal?: AbortSignal) =>
    http
      .get<PageResponse<AdminFeedback>>('/api/v1/admin/feedback', { params: { page: 0, size: 5, keyword: bookingCode }, signal })
      .then((r) => r.items.find((f) => f.bookingCode === bookingCode) ?? null),
};
