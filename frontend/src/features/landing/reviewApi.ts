import { http, type PageResponse } from '@/services/httpClient';

/** Đánh giá công khai (FeedbackResponse bản rút gọn): backend chỉ trả đánh giá đang hiện, tên khách đã rút gọn. */
export interface PublicReview {
  id: number;
  rating: number;
  comment?: string | null;
  customerDisplayName: string;
  createdAt: string;
}

export interface ReviewSummary {
  total: number;
  /** null khi chưa có đánh giá. */
  averageRating: number | null;
  /** Số đánh giá theo từng mức "1".."5". */
  byRating: Record<string, number>;
}

/** Đánh giá của khách ở trang chủ, không cần đăng nhập. */
export const landingReviewApi = {
  summary: (signal?: AbortSignal) => http.get<ReviewSummary>('/api/v1/feedback/summary', { signal }),
  latest: (size: number, signal?: AbortSignal) => http.get<PageResponse<PublicReview>>('/api/v1/feedback', { params: { page: 0, size }, signal }),
};
