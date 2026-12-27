import { http } from '@/services/httpClient';
import type { Quotation } from '@/features/customer/services/types';
import type {
  FieldQuoteRequest,
  FieldSurvey,
  PricingPreviewRequest,
  PricingResult,
  ResourceAvailability,
  SlotCheck,
  SurveyAttachment,
  SurveyItem,
  SurveyItemRequest,
  SurveySummary,
} from './types';

const F = '/api/v1/field/surveys';

/** Người khảo sát (F-08): lịch được phân, danh sách đồ, ảnh, xem ngày còn xe và người, gửi báo giá. */
export const surveyorApi = {
  /** Mọi lịch đang phân cho tôi (ASSIGNED), kể cả khảo sát qua ảnh không có ngày. */
  myWork: (signal?: AbortSignal) => http.get<SurveySummary[]>(`${F}/my-work`, { signal }),

  /** Lịch theo khoảng ngày (mặc định hôm nay → 7 ngày), gồm cả lịch đã nộp. */
  list: (params: { from?: string; to?: string } = {}, signal?: AbortSignal) => http.get<SurveySummary[]>(F, { params, signal }),

  get: (id: number, signal?: AbortSignal) => http.get<FieldSurvey>(`${F}/${id}`, { signal }),

  addItem: (id: number, body: SurveyItemRequest) => http.post<SurveyItem>(`${F}/${id}/items`, body),
  updateItem: (id: number, itemId: number, body: SurveyItemRequest) => http.put<SurveyItem>(`${F}/${id}/items/${itemId}`, body),
  deleteItem: (id: number, itemId: number) => http.delete<void>(`${F}/${id}/items/${itemId}`),

  listAttachments: (id: number, signal?: AbortSignal) => http.get<SurveyAttachment[]>(`${F}/${id}/attachments`, { signal }),
  uploadAttachment: (id: number, file: File, info: { category?: string; subject?: string; surveyItemId?: number }) => {
    const form = new FormData();
    form.append('file', file);
    if (info.category) form.append('category', info.category);
    if (info.subject?.trim()) form.append('subject', info.subject.trim());
    if (info.surveyItemId != null) form.append('surveyItemId', String(info.surveyItemId));
    return http.post<SurveyAttachment>(`${F}/${id}/attachments`, form);
  },
  deleteAttachment: (id: number, attachmentId: number) => http.delete<void>(`${F}/${id}/attachments/${attachmentId}`),

  resourceAvailability: (id: number, params: { from?: string; to?: string; startTime?: string; endTime?: string } = {}, signal?: AbortSignal) =>
    http.get<ResourceAvailability>(`${F}/${id}/resource-availability`, { params, signal }),

  /** vehicleTypeIds: mỗi xe một id, VD [1, 1, 2] = hai xe loại 1 và một xe loại 2. */
  slotCheck: (id: number, params: { vehicleTypeIds: number[]; workers: number; hours: number; date?: string }, signal?: AbortSignal) =>
    http.get<SlotCheck>(`${F}/${id}/slot-check`, { params: { ...params, vehicleTypeIds: params.vehicleTypeIds.join(',') || undefined }, signal }),

  /** Đổi giờ đi sau khi hỏi khách, chỉ khi chưa gửi báo giá. */
  changeMovingTime: (id: number, startAt: string, reason: string) => http.patch<void>(`${F}/${id}/moving-time`, { startAt, reason: reason.trim() }),

  /** Khách vắng, không vào được nhà…: lịch → CANCELLED, hệ thống tạo lần khảo sát mới chờ phân. */
  fail: (id: number, reason: string) => http.patch<SurveySummary>(`${F}/${id}/fail`, { reason: reason.trim() }),

  preview: (body: PricingPreviewRequest, signal?: AbortSignal) => http.post<PricingResult>('/api/v1/pricing/preview', body, { signal }),

  /** Gửi báo giá: chốt lần khảo sát (SUBMITTED), đơn chuyển chờ khách cọc. */
  sendQuote: (bookingId: number, body: FieldQuoteRequest) => http.post<Quotation>(`/api/v1/field/bookings/${bookingId}/quotations`, body),
};
