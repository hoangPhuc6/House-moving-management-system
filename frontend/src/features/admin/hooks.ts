import { useMemo } from 'react';
import { useOutletContext } from 'react-router-dom';
import { currentPeriod, type Period, type PeriodKind, periodOptions, periodRange, periodWindows, todayISO } from '@/features/admin/period';
import type { AdminOutletContext } from '@/features/admin/types';

/** Từ khóa tìm kiếm trên thanh header, chia sẻ cho các trang con của Admin. */
export const useAdminQuery = (): string => useOutletContext<AdminOutletContext>().query;

/**
 * Kỳ báo cáo chọn chung cho các trang Admin (giữ khi chuyển trang).
 * - `windows`: kỳ hiện tại (tới hôm nay nếu đang chạy) + kỳ so sánh — dùng cho chỉ số / Dashboard.
 * - `range`: trọn khoảng ngày của kỳ — dùng để lọc danh sách.
 */
export const useAdminPeriod = () => {
  const { period, setPeriod, earliest } = useOutletContext<AdminOutletContext>();
  const today = todayISO();
  const options = useMemo(() => periodOptions(period.kind, earliest ?? today, today), [period.kind, earliest, today]);
  const windows = useMemo(() => periodWindows(period, today), [period, today]);
  const range = useMemo(() => periodRange(period), [period]);
  return { period, setPeriod, changeKind: (k: PeriodKind) => setPeriod(currentPeriod(k)), options, windows, range };
};

/** Kỳ mặc định ở AdminLayout — tháng hiện tại. */
export const initialAdminPeriod = (): Period => currentPeriod('month');
