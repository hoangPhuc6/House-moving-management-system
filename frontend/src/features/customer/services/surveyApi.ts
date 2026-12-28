import { http } from '@/services/httpClient';
import { currentSurveyOf, type SurveyFindingsData } from '@/features/order/components/SurveyFindings';
import type { CustomerSurvey, PhotoCategory, SurveyAttachment } from './types';

const base = (bookingId: number) => `/api/v1/bookings/${bookingId}/surveys`;

/** Khảo sát của đơn phía khách: xem, gửi / xóa ảnh. */
export const surveyApi = {
  list: (bookingId: number, signal?: AbortSignal) => http.get<CustomerSurvey[]>(base(bookingId), { signal }),

  listAttachments: (bookingId: number, surveyId: number, signal?: AbortSignal) =>
    http.get<SurveyAttachment[]>(`${base(bookingId)}/${surveyId}/attachments`, { signal }),

  /** Danh sách đồ và ảnh của lần khảo sát đang dùng cho báo giá. */
  findings: async (bookingId: number, signal?: AbortSignal): Promise<SurveyFindingsData | null> => {
    const s = currentSurveyOf(await surveyApi.list(bookingId, signal));
    return s ? { items: s.items ?? [], files: await surveyApi.listAttachments(bookingId, s.id, signal) } : null;
  },

  uploadAttachment: (bookingId: number, surveyId: number, file: File, info: { category?: PhotoCategory; subject?: string }) => {
    const form = new FormData();
    form.append('file', file);
    if (info.category) form.append('category', info.category);
    if (info.subject?.trim()) form.append('subject', info.subject.trim());
    return http.post<SurveyAttachment>(`${base(bookingId)}/${surveyId}/attachments`, form);
  },

  deleteAttachment: (bookingId: number, surveyId: number, attachmentId: number) =>
    http.delete<void>(`${base(bookingId)}/${surveyId}/attachments/${attachmentId}`),
};
