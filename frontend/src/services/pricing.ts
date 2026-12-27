import { CARTON_ORDER, CARTON_SIZES, INCLUDED_KM, LABOR_PER_PERSON, VEHICLE_PRICING, WAIT_FEE_PER_HOUR, WAIT_FREE_MINUTES, vehicleTripPrice } from '@/constants/pricing';
import { formatVND, uid } from '@/services/format';
import { isMaterialsSettled } from '@/services/materials';
import type { Order, OrderTotals, QuoteItem, ServiceItem, SettlementLockState, SurveyInput } from '@/types';

export const lineTotal = (item: QuoteItem): number => item.unitPrice * item.quantity;

export const quoteSubtotal = (items: QuoteItem[]): number => items.reduce((sum, i) => sum + lineTotal(i), 0);

/** Số phút chờ tính phí (trừ phần miễn phí đầu). */
export const billableWaitMinutes = (waitingMinutes: number): number => Math.max(0, waitingMinutes - WAIT_FREE_MINUTES);

/** Mã 1.1.4 — 30 phút đầu 0đ, sau đó tính theo phút (150.000đ/giờ), cùng cách với WaitFeeCalculator của backend. Chỉ dùng cho bản demo. */
export const waitFee = (waitingMinutes: number): number => Math.round((billableWaitMinutes(waitingMinutes) * WAIT_FEE_PER_HOUR) / 60);

/** Phí chờ của đơn: số backend đã tính, không có (demo) thì tự tính. */
export const orderWaitFee = (order: Order): number => order.flags.waitFee ?? waitFee(order.flags.waitingMinutes);

export const computeTotals = (order: Order): OrderTotals => {
  const baseItems = order.quoteItems.filter((i) => i.category !== 'FIELD_ADJUSTMENT');
  const adjustments = order.quoteItems.filter((i) => i.category === 'FIELD_ADJUSTMENT');
  const baseQuote = quoteSubtotal(baseItems);
  const fieldAdjustments = quoteSubtotal(adjustments);
  const fee = orderWaitFee(order);
  const discount = Math.round(((baseQuote + fieldAdjustments) * order.discountPercent) / 100);
  const grandTotal = baseQuote + fieldAdjustments - discount + fee;
  const paid = order.depositPaid + order.balancePaid;
  return {
    baseQuote,
    fieldAdjustments,
    discount,
    waitFee: fee,
    grandTotal,
    deposit: order.depositPaid,
    paid,
    remaining: Math.max(0, grandTotal - paid),
  };
};

export const selectSettlement = (order: Order): SettlementLockState => ({
  remainingBalance: computeTotals(order).remaining,
  materialsSettled: isMaterialsSettled(order.materials),
});

/**
 * Khách được khiếu nại sau khi đã bàn giao VÀ thanh toán đủ (công nợ = 0đ)
 * — không cần chờ Admin thu hồi dụng cụ & đóng hồ sơ.
 */
export const canFileClaim = (order: Order): boolean =>
  (order.status === 'PENDING_PAYMENT_OR_CLAIM' || order.status === 'COMPLETED') && computeTotals(order).remaining === 0;

export const canCloseOrder = (s: SettlementLockState): boolean => s.remainingBalance === 0 && s.materialsSettled;

/** Đơn giá vật tư & phụ phí trong báo giá chính thức. */
export const SURVEY_UNIT_PRICES = {
  tape: 15_000,
  peFilm: 120_000,
} as const;

/**
 * Báo giá chính thức từ số liệu khảo sát. Giá xe tính giống báo giá tham khảo:
 * giá chuyến đã gồm INCLUDED_KM đầu, phần vượt tính theo cước km của xe.
 */
export const buildSurveyQuote = (s: SurveyInput): QuoteItem[] => {
  const p = SURVEY_UNIT_PRICES;
  // Mỗi loại xe một dòng (lớn trước) — dòng tên "Xe tải 5 tấn" để Điều phối xếp đúng loại khi gán xe.
  const vehicleItems: QuoteItem[] = [...s.vehicles]
    .filter((l) => l.qty > 0 && VEHICLE_PRICING[l.capacity])
    .sort((a, b) => b.capacity - a.capacity)
    .map((l) => {
      const v = VEHICLE_PRICING[l.capacity]!;
      const { extraKm, total: tripPrice } = vehicleTripPrice(v, s.distanceKm);
      const note =
        extraKm > 0
          ? `Giá chuyến ${formatVND(v.perTrip)} (gồm ${INCLUDED_KM} km) + ${extraKm} km vượt × ${formatVND(v.perKm)} — quãng đường ${s.distanceKm} km`
          : `Giá chuyến ${formatVND(v.perTrip)}, đã gồm ${INCLUDED_KM} km đầu (quãng đường ${s.distanceKm} km)`;
      return { id: uid('qi'), name: v.label, category: 'VEHICLE', unit: 'chuyến', unitPrice: tripPrice, quantity: l.qty, note };
    });
  const cartonItems: QuoteItem[] = CARTON_ORDER.map((size) => {
    const c = CARTON_SIZES[size];
    return { id: uid('qi'), name: `${c.label} ${c.dims}`, category: 'MATERIAL', unit: 'thùng', unitPrice: c.price, quantity: s.cartons[size], note: `Vật tư — dùng cho ${c.use}` };
  });
  const items: QuoteItem[] = [
    ...vehicleItems,
    { id: uid('qi'), name: 'Nhân viên bốc xếp', category: 'LABOR', unit: 'người', unitPrice: LABOR_PER_PERSON, quantity: s.workers, note: 'Đơn giá bốc xếp cố định / người' },
    ...cartonItems,
    { id: uid('qi'), name: 'Băng keo đóng gói', category: 'MATERIAL', unit: 'cuộn', unitPrice: p.tape, quantity: s.tapeRolls, note: 'Vật tư — đơn giá cố định' },
    { id: uid('qi'), name: 'Màng PE bọc đồ', category: 'MATERIAL', unit: 'cuộn', unitPrice: p.peFilm, quantity: s.peFilmRolls, note: 'Vật tư — đơn giá cố định' },
  ];
  // Không thu phí theo tầng lầu, hẻm: hai số này chỉ là căn cứ để chốt số người và số giờ làm.
  return items.filter((i) => i.quantity > 0);
};

/** Tên các dòng báo giá tự tính từ số liệu khảo sát — dịch vụ bảng giá trùng tên không cho thêm tay (tránh tính 2 lần). */
const AUTO_LINE_NAMES = [...CARTON_ORDER.map((size) => `${CARTON_SIZES[size].label} ${CARTON_SIZES[size].dims}`), 'Băng keo đóng gói', 'Màng PE bọc đồ'];

/** Nhóm dịch vụ được thêm tay vào báo giá: tháo lắp & đóng gói. Xe / bốc xếp đã có ô số liệu riêng. */
export const QUOTE_EXTRA_GROUPS: ServiceItem['group'][] = ['ASSEMBLY', 'PACKING'];

/** Thùng carton đã có ô số liệu theo cỡ — dịch vụ "Thùng carton 60x40x40" trong bảng giá cũng tính là trùng. */
const isCartonLine = (name: string) => /^thùng .*\d+x\d+x\d+$/i.test(name.trim());

export const isQuoteExtraService = (s: ServiceItem): boolean =>
  s.active && QUOTE_EXTRA_GROUPS.includes(s.group) && !AUTO_LINE_NAMES.includes(s.name) && !isCartonLine(s.name);

/** Dòng báo giá từ dịch vụ trong bảng giá — đơn giá theo bảng giá, không sửa tay. */
export const quoteItemFromService = (s: ServiceItem, quantity: number, note?: string): QuoteItem => ({
  id: uid('qi'),
  name: s.name,
  category: s.group === 'PACKING' ? 'MATERIAL' : 'SERVICE',
  unit: s.unit,
  unitPrice: s.basePrice,
  quantity,
  note: note ?? 'Theo bảng giá dịch vụ',
});

/** Đội xe theo số liệu khảo sát: "2 × 2 tấn + 1 × 1,25 tấn". */
export const fleetText = (s: SurveyInput): string =>
  [...s.vehicles]
    .sort((a, b) => b.capacity - a.capacity)
    .filter((v) => v.qty > 0)
    .map((v) => `${v.qty} × ${String(v.capacity).replace('.', ',')} tấn`)
    .join(' + ');
