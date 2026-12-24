import { useEffect, useState } from 'react';
import { http } from '@/services/httpClient';

/** GET /api/v1/public/policies — quy định đang áp dụng, Admin sửa ở trang "Bảng giá & quy định". */
export interface Policies {
  depositPercent: number;
  rescheduleLockHours: number;
  customerFaultForfeitPercent: number;
  waitFreeMinutes: number;
  waitFeePerHour: number | null;
  quoteValidHours: number;
  claimWindowHours: number;
  /** Điểm đi cách bãi xe quá số km này thì không khảo sát tận nơi. */
  freeSurveyRadiusKm: number;
}

/** Dùng khi chưa tải xong hoặc không gọi được backend; trùng giá trị mặc định của hệ thống. */
const DEFAULTS: Policies = {
  depositPercent: 20,
  rescheduleLockHours: 12,
  customerFaultForfeitPercent: 50,
  waitFreeMinutes: 30,
  waitFeePerHour: 150_000,
  quoteValidHours: 24,
  claimWindowHours: 48,
  freeSurveyRadiusKm: 10,
};

let cached: Policies | null = null;
let pending: Promise<Policies> | null = null;

const load = () => {
  pending ??= http
    .get<Policies>('/api/v1/public/policies')
    .then((p) => (cached = p))
    .catch(() => {
      pending = null;
      return DEFAULTS;
    });
  return pending;
};

/** Admin vừa sửa quy định: lần đọc sau tải lại. */
export const resetPolicies = () => {
  cached = null;
  pending = null;
};

/** Mức cọc, mốc giờ, hạn... để chữ trên web luôn khớp quy định đang áp dụng. */
export const usePolicies = (): Policies => {
  const [value, setValue] = useState<Policies>(cached ?? DEFAULTS);
  useEffect(() => {
    let on = true;
    void load().then((p) => on && setValue(p));
    return () => {
      on = false;
    };
  }, []);
  return value;
};
