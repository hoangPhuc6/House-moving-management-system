import type { DiscountType, VoucherCheckResponse } from '@/features/customer/services/types';
import { formatVND } from '@/services/format';

/** Cách tính số giảm, các trường lấy từ kết quả kiểm mã. */
export interface VoucherRule {
  discountType: DiscountType | null;
  discountValue: number | null;
  maxDiscountAmount: number | null;
  minOrderValue: number | null;
}

/** Mã voucher: in hoa, 3–30 ký tự gồm chữ, số, '-', '_' (giống VoucherAdminServiceImpl). */
export const VOUCHER_CODE_REGEX = /^[A-Z0-9_-]{3,30}$/;

export const normalizeVoucherCode = (v: string): string => v.trim().toUpperCase();

export const meetsMinOrder = (rule: VoucherRule, amount: number): boolean => amount >= (rule.minOrderValue ?? 0);

/**
 * Số giảm tạm tính trên tổng trước giảm, giống VoucherDiscountRule.discountFor ở backend:
 * PERCENTAGE → min(amount × value / 100, trần); FIXED_AMOUNT → value; không vượt amount, làm tròn theo đồng.
 * Chưa đạt giá trị đơn tối thiểu thì 0. Số chính thức do backend tính khi tạo đơn / lập báo giá.
 */
export const voucherDiscount = (rule: VoucherRule, amount: number): number => {
  if (amount <= 0 || !rule.discountType || rule.discountValue == null || !meetsMinOrder(rule, amount)) return 0;
  let discount =
    rule.discountType === 'PERCENTAGE' ? Math.round(((amount * rule.discountValue) / 100) * 100) / 100 : rule.discountValue;
  if (rule.discountType === 'PERCENTAGE' && rule.maxDiscountAmount != null) discount = Math.min(discount, rule.maxDiscountAmount);
  return Math.round(Math.max(0, Math.min(discount, amount)));
};

/** "Giảm 10% (tối đa 200.000 ₫)" / "Giảm 50.000 ₫". */
export const discountText = (rule: VoucherRule): string => {
  if (!rule.discountType || rule.discountValue == null) return '';
  if (rule.discountType === 'PERCENTAGE') {
    const cap = rule.maxDiscountAmount != null ? ` (tối đa ${formatVND(rule.maxDiscountAmount)})` : '';
    return `Giảm ${rule.discountValue}%${cap}`;
  }
  return `Giảm ${formatVND(rule.discountValue)}`;
};

/** Điều kiện kèm theo: đơn tối thiểu, lượt còn lại của khách. */
export const voucherConditions = (v: VoucherCheckResponse): string[] => {
  const out: string[] = [];
  if (v.minOrderValue) out.push(`Đơn từ ${formatVND(v.minOrderValue)}`);
  if (v.remainingForCustomer != null) out.push(`Bạn còn ${v.remainingForCustomer} lượt`);
  return out;
};
