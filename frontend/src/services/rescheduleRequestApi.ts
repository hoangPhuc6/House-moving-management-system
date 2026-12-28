import type { SurveyMethod } from '@/features/customer/services/types';
import { formatDateVN } from '@/services/format';
import { http } from '@/services/httpClient';

export type RescheduleTarget = 'MOVING' | 'SURVEY';

/** Yêu cầu đổi lịch của khách — scheduling/dto/response/RescheduleRequestResponse. */
export interface RescheduleRequest {
  id: number;
  bookingId: number;
  bookingCode: string;
  contactName: string;
  contactPhone: string;
  target: RescheduleTarget;
  newStartAt: string | null;
  surveyId: number | null;
  newSurveyMethod: SurveyMethod | null;
  /** Trống khi đổi sang gửi ảnh / video (không có lịch hẹn). */
  newSurveyDate: string | null;
  newTimeSlotId: number | null;
  newTimeSlotLabel: string | null;
  reason: string | null;
  status: 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED';
  createdAt: string;
  resolvedAt: string | null;
  rejectReason: string | null;
}

const customerBase = (bookingId: number) => `/api/v1/bookings/${bookingId}/reschedule-requests`;
const MANAGEMENT = '/api/v1/management/reschedule-requests';

/** Khách gửi, xem, rút yêu cầu. Lịch cũ giữ nguyên tới khi Điều phối duyệt. */
export const rescheduleRequestApi = {
  /** Mới nhất trước. */
  list: (bookingId: number, signal?: AbortSignal) => http.get<RescheduleRequest[]>(customerBase(bookingId), { signal }),

  /** startAt dạng yyyy-MM-ddTHH:mm:ss. */
  requestMoving: (bookingId: number, startAt: string, reason?: string) =>
    http.post<RescheduleRequest>(`${customerBase(bookingId)}/moving`, { startAt, reason: reason?.trim() || undefined }),

  requestSurvey: (bookingId: number, surveyId: number, body: { surveyMethod?: SurveyMethod; surveyDate?: string; timeSlotId?: number; reason?: string }) =>
    http.post<RescheduleRequest>(`${customerBase(bookingId)}/surveys/${surveyId}`, body),

  withdraw: (bookingId: number, requestId: number) => http.delete<RescheduleRequest>(`${customerBase(bookingId)}/${requestId}`),
};

/** Điều phối xử lý yêu cầu. */
export const managementRescheduleRequestApi = {
  /** Mọi yêu cầu đang chờ, gửi trước xếp trước. */
  pending: (signal?: AbortSignal) => http.get<RescheduleRequest[]>(MANAGEMENT, { signal }),

  /** staffId: chỉ cho lịch khảo sát, đổi sang người này. */
  approve: (requestId: number, staffId?: number) => http.patch<RescheduleRequest>(`${MANAGEMENT}/${requestId}/approve`, { staffId }),

  reject: (requestId: number, reason: string) => http.patch<RescheduleRequest>(`${MANAGEMENT}/${requestId}/reject`, { reason: reason.trim() }),
};

const METHOD_LABEL: Record<SurveyMethod, string> = { PHOTO: 'gửi ảnh / video', VIDEO_CALL: 'video call', ON_SITE: 'khảo sát tận nơi' };

/** Lịch khách muốn, ví dụ "13:30 ngày 03/03/2028" hoặc "video call, Sáng (08:30 - 11:30) ngày 20/02/2028". */
export const wantedLabel = (r: RescheduleRequest): string => {
  if (r.target === 'MOVING') return r.newStartAt ? `${r.newStartAt.slice(11, 16)} ngày ${formatDateVN(r.newStartAt.slice(0, 10))}` : '';
  const method = r.newSurveyMethod ? METHOD_LABEL[r.newSurveyMethod] : '';
  return r.newSurveyDate ? `${method}, ${r.newTimeSlotLabel ?? ''} ngày ${formatDateVN(r.newSurveyDate)}` : method;
};
