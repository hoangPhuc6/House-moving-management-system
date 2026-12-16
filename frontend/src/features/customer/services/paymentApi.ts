import { http } from '@/services/httpClient';
import type { CustomerPayment, DepositInfo, FinalPaymentInfo } from './types';

/** Backend gửi BigDecimal của module thanh toán dạng chuỗi; đổi các trường tiền sang number. */
const toNumbers = <T extends object>(obj: T, keys: (keyof T)[]): T => {
  const out = { ...obj };
  for (const k of keys) {
    const v = out[k];
    if (typeof v === 'string') (out as Record<keyof T, unknown>)[k] = Number(v);
  }
  return out;
};

/** Thanh toán của khách: thông tin cọc qua QR, thanh toán cuối, lịch sử thanh toán của đơn. */
export const paymentApi = {
  depositInfo: async (bookingId: number, signal?: AbortSignal) =>
    toNumbers(await http.get<DepositInfo>(`/api/v1/payments/bookings/${bookingId}/deposit-info`, { signal }), ['finalAmount', 'depositAmount']),

  finalInfo: async (bookingId: number, signal?: AbortSignal) =>
    toNumbers(await http.get<FinalPaymentInfo>(`/api/v1/payments/bookings/${bookingId}/final-info`, { signal }), [
      'finalAmount',
      'waitFee',
      'depositPaid',
      'amountDue',
      'finalPaid',
      'remaining',
    ]),

  listByBooking: async (bookingId: number, signal?: AbortSignal) =>
    (await http.get<CustomerPayment[]>(`/api/v1/payments/bookings/${bookingId}`, { signal })).map((p) => toNumbers(p, ['amount'])),
};
