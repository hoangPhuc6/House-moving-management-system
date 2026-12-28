import { http } from '@/services/httpClient';
import type { CustomerPayment, DepositCredit, DepositInfo, FinalPaymentInfo, RefundPayee } from './types';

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
    toNumbers(await http.get<DepositInfo>(`/api/v1/payments/bookings/${bookingId}/deposit-info`, { signal }), ['finalAmount', 'depositAmount', 'receivedAmount', 'creditApplied']),

  /** Tiền đã chuyển trước đủ cọc của báo giá mới: khách đồng ý là chốt đơn. */
  confirmReceived: (bookingId: number) => http.post<void>(`/api/v1/payments/bookings/${bookingId}/deposit/confirm-received`),

  /** Cọc bảo lưu còn hạn của khách. */
  depositCredits: async (signal?: AbortSignal) =>
    (await http.get<DepositCredit[]>('/api/v1/payments/deposit-credits', { signal })).map((c) => toNumbers(c, ['amount'])),

  /** Dùng mọi khoản bảo lưu cho đơn; confirmed = đã đủ cọc, đơn chốt luôn. */
  applyCredit: async (bookingId: number) =>
    toNumbers(await http.post<{ confirmed: boolean; creditApplied: number; remaining: number }>(`/api/v1/payments/bookings/${bookingId}/deposit-credits/apply`), ['creditApplied', 'remaining']),

  releaseCredit: (bookingId: number) => http.delete<void>(`/api/v1/payments/bookings/${bookingId}/deposit-credits/apply`),

  finalInfo: async (bookingId: number, signal?: AbortSignal) =>
    toNumbers(await http.get<FinalPaymentInfo>(`/api/v1/payments/bookings/${bookingId}/final-info`, { signal }), [
      'finalAmount',
      'waitFee',
      'depositPaid',
      'amountDue',
      'finalPaid',
      'remaining',
    ]),

  /** Tài khoản nhận tiền dùng lần gần nhất, để điền sẵn; chưa từng nhập thì null. */
  lastPayee: async (signal?: AbortSignal) => (await http.get<RefundPayee | null>('/api/v1/payments/refund-payee', { signal })) ?? null,

  /** Nhập / sửa tài khoản nhận của phiếu hoàn chưa chuyển. */
  updatePayee: (paymentId: number, payee: RefundPayee) => http.put<CustomerPayment>(`/api/v1/payments/${paymentId}/payee`, payee),

  listByBooking: async (bookingId: number, signal?: AbortSignal) =>
    (await http.get<CustomerPayment[]>(`/api/v1/payments/bookings/${bookingId}`, { signal })).map((p) => toNumbers(p, ['amount'])),
};
