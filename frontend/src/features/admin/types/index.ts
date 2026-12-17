import type { Period } from '@/features/admin/period';

export type Range = '7' | '30' | '90' | 'all';

export type Group = 'day' | 'week' | 'month';

export interface RevenueRow {
  date: string;
  revenue: number;
  services: string[];
}

export interface Draft {
  id: string | null;
  plateNumber: string;
  capacityTons: number;
}

/** Dữ liệu chia sẻ giữa layout Admin và các trang con (qua <Outlet context>). */
export interface AdminOutletContext {
  query: string;
  /** Kỳ báo cáo chọn chung (tháng / năm). */
  period: Period;
  setPeriod: (p: Period) => void;
  /** Ngày tạo đơn sớm nhất (yyyy-mm-dd) — mốc đầu danh sách kỳ; null khi chưa tải. */
  earliest: string | null;
}
