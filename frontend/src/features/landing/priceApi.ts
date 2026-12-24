import { http } from '@/services/httpClient';

/** GET /api/v1/public/policies/price-table — bảng giá Admin đang áp dụng. */
export interface PriceTable {
  vehicles: { id: number; name: string; minFare: number; maxWorkers: number; tiers: { fromKm: number; toKm: number | null; pricePerKm: number }[] }[];
  laborPrice: number | null;
  laborIncludedHours: number;
}

interface SampleEstimates {
  byDistance: { finalAmount: number; assumptions: string[] } | null;
}

/** Giá công khai cho trang chủ, không cần đăng nhập. */
export const landingPriceApi = {
  table: (signal?: AbortSignal) => http.get<PriceTable>('/api/v1/public/policies/price-table', { signal }),
  estimate: (km: number, signal?: AbortSignal) => http.get<SampleEstimates>('/api/v1/public/pricing/sample-estimates', { params: { km }, signal }),
};
