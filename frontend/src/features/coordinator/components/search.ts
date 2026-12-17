import type { BookingListFilter } from '@/features/coordinator/services/types';

/**
 * Một ô tìm kiếm cho ba bộ lọc backend: "BK-..." tìm theo mã đơn, toàn chữ số tìm theo số điện thoại,
 * còn lại tìm theo tên người liên hệ.
 */
export const searchFilter = (raw: string): Pick<BookingListFilter, 'bookingCode' | 'customerName' | 'customerPhone'> => {
  const q = raw.trim();
  if (!q) return {};
  if (/^bk[-\d]/i.test(q)) return { bookingCode: q.toUpperCase() };
  if (/^[+\d\s.]+$/.test(q)) return { customerPhone: q.replace(/[\s.]/g, '') };
  return { customerName: q };
};
