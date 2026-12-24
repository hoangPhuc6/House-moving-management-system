import type { Tone } from '@/components/ui';
import type { PaymentStatus, RefundPayee, RefundReason } from '@/features/customer/services/types';

/** Vì sao công ty trả tiền lại cho khách. */
export const REFUND_REASON_LABEL: Record<RefundReason, string> = {
  DEPOSIT_CANCEL: 'Hoàn cọc',
  CLAIM: 'Bồi thường khiếu nại',
  OVERPAID: 'Trả lại tiền thừa',
  TRANSFER_RETURNED: 'Trả lại tiền chuyển nhầm',
  OTHER: 'Hoàn tiền',
};

export const refundReasonLabel = (reason: RefundReason | null | undefined) => REFUND_REASON_LABEL[reason ?? 'OTHER'];

/** Trạng thái phiếu trả tiền; dùng chung cho Admin và khách. */
export const REFUND_STATUS_META: Record<PaymentStatus, { label: string; tone: Tone }> = {
  PENDING: { label: 'Chờ chuyển', tone: 'warning' },
  SUCCESS: { label: 'Đã chuyển', tone: 'success' },
  FAILED: { label: 'Không trả', tone: 'neutral' },
  CANCELLED: { label: 'Đã hủy', tone: 'neutral' },
};

export const BANKS = [
  'Vietcombank', 'VietinBank', 'BIDV', 'Agribank', 'Techcombank', 'MB Bank', 'ACB', 'VPBank', 'TPBank', 'Sacombank',
  'HDBank', 'VIB', 'SHB', 'OCB', 'MSB', 'SeABank', 'Eximbank', 'LPBank', 'Nam A Bank', 'Bac A Bank', 'ABBANK',
  'PVcomBank', 'SCB', 'VietBank', 'BVBank', 'KienlongBank', 'NCB', 'Saigonbank', 'Shinhan Bank', 'Cake by VPBank', 'Timo',
];

export const EMPTY_PAYEE: RefundPayee = { bank: '', accountNumber: '', accountName: '' };

export const isPayeeEmpty = (p: RefundPayee) => !p.bank && !p.accountNumber.trim() && !p.accountName.trim();

/** Cùng điều kiện với backend (RefundPayeeRequest). */
export const payeeErrors = (p: RefundPayee) => ({
  bank: p.bank ? null : 'Chọn ngân hàng',
  accountNumber: /^[0-9A-Za-z]{4,30}$/.test(p.accountNumber.trim()) ? null : 'Số tài khoản gồm 4 đến 30 chữ số',
  accountName: p.accountName.trim() ? null : 'Nhập tên chủ tài khoản',
});

export const isPayeeValid = (p: RefundPayee) => Object.values(payeeErrors(p)).every((e) => e === null);
