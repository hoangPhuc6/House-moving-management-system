import { http, type PageResponse } from '@/services/httpClient';
import type { SaveVoucherRequest, VoucherFilter, VoucherResponse } from './types';

const BASE = '/api/v1/admin/vouchers';

/** Admin quản lý voucher (F-07). */
export const voucherApi = {
  search: ({ keyword, isActive, period, page = 0, size = 10 }: VoucherFilter = {}, signal?: AbortSignal) =>
    http.get<PageResponse<VoucherResponse>>(BASE, {
      params: { keyword: keyword?.trim() || undefined, isActive, period, page, size, sort: 'id,desc' },
      signal,
    }),

  get: (id: number, signal?: AbortSignal) => http.get<VoucherResponse>(`${BASE}/${id}`, { signal }),

  create: (body: SaveVoucherRequest) => http.post<VoucherResponse>(BASE, body),

  update: (id: number, body: SaveVoucherRequest) => http.put<VoucherResponse>(`${BASE}/${id}`, body),

  setActive: (id: number, isActive: boolean) => http.patch<VoucherResponse>(`${BASE}/${id}/active`, { isActive }),
};
