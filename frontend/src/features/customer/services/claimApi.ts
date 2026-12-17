import { http } from '@/services/httpClient';
import type { Claim, ClaimEligibility } from './types';

const base = (bookingId: number) => `/api/v1/bookings/${bookingId}/claims`;

const filesForm = (files: File[], extra: Record<string, string> = {}) => {
  const form = new FormData();
  Object.entries(extra).forEach(([k, v]) => form.append(k, v));
  files.forEach((f) => form.append('files', f));
  return form;
};

/** Khiếu nại của khách (F-05): chỉ đơn trọn gói, trong hạn sau khi xác nhận quyết toán. */
export const claimApi = {
  eligibility: (bookingId: number, signal?: AbortSignal) => http.get<ClaimEligibility>(`${base(bookingId)}/eligibility`, { signal }),

  list: (bookingId: number, signal?: AbortSignal) => http.get<Claim[]>(base(bookingId), { signal }),

  create: (bookingId: number, description: string, files: File[]) =>
    http.post<Claim>(base(bookingId), filesForm(files, { description: description.trim() })),

  addAttachments: (bookingId: number, claimId: number, files: File[]) =>
    http.post<Claim>(`${base(bookingId)}/${claimId}/attachments`, filesForm(files)),
};
