import { LABOR_PER_PERSON, VEHICLE_PRICING, vehicleTripPrice } from '@/constants/pricing';

/** Gói tham chiếu cho báo giá nhanh: xe 2 tấn, 4 nhân công, 20 thùng carton. */
const QUICK_VEHICLE = VEHICLE_PRICING[2]!;
const QUICK_LABOR = 4;
const QUICK_CARTONS = 20;
const CARTON_PRICE = 25_000;

/** Khoảng giá quanh số tạm tính, làm tròn 10.000đ. */
export const priceRange = (base: number) => ({
  min: Math.round((base * 0.92) / 10_000) * 10_000,
  max: Math.round((base * 1.12) / 10_000) * 10_000,
});

/**
 * Tạm tính chỉ dựa trên quãng đường — vật tư, tháo lắp, giờ làm thêm
 * được chốt sau khảo sát nên không đưa vào đây.
 */
export const estimate = (km: number) => {
  const base =
    vehicleTripPrice(QUICK_VEHICLE, km).total +
    QUICK_LABOR * LABOR_PER_PERSON +
    QUICK_CARTONS * CARTON_PRICE;
  return {
    km,
    tags: [QUICK_VEHICLE.label, `${QUICK_LABOR} nhân công`, `${QUICK_CARTONS} thùng carton`],
    ...priceRange(base),
  };
};
