import { http } from '@/services/httpClient';
import type { ServiceMode, VoucherCheckResponse } from './types';

/** Voucher phía khách (F-06). */
export const voucherApi = {
  /**
   * Kiểm mã trước khi đặt: luôn trả 200, valid = false kèm lý do. Chỉ kiểm, không giữ lượt;
   * lượt bị trừ khi đặt đơn thành công.
   */
  check: (code: string, serviceMode: ServiceMode | undefined, signal?: AbortSignal) =>
    http.get<VoucherCheckResponse>('/api/v1/vouchers/check', { params: { code, serviceMode }, signal }),
};
