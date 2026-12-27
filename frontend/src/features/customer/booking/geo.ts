import type { Coordinate, HouseType } from '@/features/customer/services/types';
import type { AddressDetail, Order } from '@/types';
import { FLOOR_OPTIONS, formatAddress, HCM, houseTypeOf, PROPERTY_TYPES } from './constants';
import { HCM_WARDS } from './wards';

export const wardCenter = (province: string, ward: string): Coordinate | null => {
  const c = province === HCM ? HCM_WARDS[ward] : undefined;
  return c ? { lat: c[0], lng: c[1] } : null;
};

const plain = (s: string): string =>
  s.normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/gi, 'd').toLowerCase().trim();

const WARD_BY_COMMUNE = new Map(Object.keys(HCM_WARDS).map((w) => [w.replace(/^(Phường|Xã) /, '').normalize('NFC').toLowerCase(), w]));

/**
 * Tên phường bản đồ trả về ("Đông Hòa") → phường trong danh sách nhận đơn ("Phường Đông Hòa"); null khi không nhận đơn ở đó.
 * Không khớp nguyên văn thì so không dấu ("Hoà" / "Hòa"), chỉ nhận khi đúng một phường khớp.
 */
export const wardOfCommune = (commune: string): string | null => {
  const exact = WARD_BY_COMMUNE.get(commune.normalize('NFC').toLowerCase().trim());
  if (exact) return exact;
  const similar = [...WARD_BY_COMMUNE].filter(([name]) => plain(name) === plain(commune));
  return similar.length === 1 ? similar[0]![1] : null;
};

const distanceKm = (a: Coordinate, b: Coordinate): number => {
  const rad = Math.PI / 180;
  const x = (b.lng - a.lng) * rad * Math.cos(((a.lat + b.lat) / 2) * rad);
  const y = (b.lat - a.lat) * rad;
  return Math.hypot(x, y) * 6371;
};

/** Km đường bộ ước tính giữa hai phường, cùng hệ số quanh co 1,3 với cách tính dự phòng của backend. */
export const roadKmBetween = (a: Pick<AddressDetail, 'province' | 'ward'>, b: Pick<AddressDetail, 'province' | 'ward'>): number | null => {
  const [from, to] = [wardCenter(a.province, a.ward), wardCenter(b.province, b.ward)];
  return from && to ? Math.max(1, Math.round(distanceKm(from, to) * 1.3)) : null;
};

/** Xa hơn mức này thì coi như khách không ở khu vực nhận đơn. */
const MAX_WARD_DISTANCE_KM = 12;

/** Phường gần tọa độ nhất (so với tâm phường); null khi ngoài khu vực nhận đơn. */
export const nearestWard = (at: Coordinate): string | null => {
  let best: { ward: string; km: number } | null = null;
  for (const [ward, [lat, lng]] of Object.entries(HCM_WARDS)) {
    const km = distanceKm(at, { lat, lng });
    if (!best || km < best.km) best = { ward, km };
  }
  return best && best.km <= MAX_WARD_DISTANCE_KM ? best.ward : null;
};

/** Hỏi vị trí của trình duyệt (cần khách cho phép); lỗi được viết sẵn để hiện cho khách. */
export const currentWard = (): Promise<string> =>
  new Promise((resolve, reject) => {
    if (!navigator.geolocation) {
      reject(new Error('Trình duyệt không hỗ trợ định vị, vui lòng chọn phường / xã.'));
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (p) => {
        const ward = nearestWard({ lat: p.coords.latitude, lng: p.coords.longitude });
        if (ward) resolve(ward);
        else reject(new Error('Vị trí của bạn ngoài khu vực nhận đơn, vui lòng chọn phường / xã.'));
      },
      (e) => reject(new Error(e.code === e.PERMISSION_DENIED ? 'Bạn chưa cho phép định vị, vui lòng chọn phường / xã.' : 'Chưa lấy được vị trí, vui lòng chọn phường / xã.')),
      { timeout: 10_000, maximumAge: 60_000 },
    );
  });

export type RecentAddress = Pick<AddressDetail, 'province' | 'ward' | 'street' | 'propertyType' | 'floor' | 'point'>;

/**
 * Địa chỉ khách đã dùng ở các đơn trước (mới nhất trước), để chọn lại khi đặt đơn mới.
 * Loại nhà và tầng nằm trong ghi chú địa chỉ (xem toLocationRequest) nên đọc ngược lại từ đó.
 */
export const recentAddresses = (orders: Pick<Order, 'bookingDetails'>[], max = 4): RecentAddress[] => {
  const out = new Map<string, RecentAddress>();
  for (const o of orders) {
    for (const a of [o.bookingDetails?.from, o.bookingDetails?.to]) {
      if (!a?.street || !wardCenter(a.province, a.ward)) continue;
      const center = wardCenter(a.province, a.ward);
      const atCenter = center && a.point && distanceKm(center, a.point) < 0.01;
      const key = `${a.street.toLowerCase()}|${a.ward}`;
      if (out.has(key)) continue;
      const parts = a.note.split(' • ');
      out.set(key, {
        province: a.province,
        ward: a.ward,
        street: a.street,
        propertyType: PROPERTY_TYPES.find((p) => parts.includes(p.label))?.label ?? PROPERTY_TYPES[0]!.label,
        floor: FLOOR_OPTIONS.find((f) => parts.includes(f)) ?? FLOOR_OPTIONS[0]!,
        // Đơn đặt không qua gợi ý lưu tọa độ tâm phường: không coi là đã định vị
        point: atCenter ? undefined : a.point,
      });
      if (out.size >= max) return [...out.values()];
    }
  }
  return [...out.values()];
};

/**
 * Ô "Tầng lầu" → số tầng phải khiêng bộ gửi backend (0 = tầng trệt).
 * Theo cách gọi ở Việt Nam, "Tầng 2" là lầu 1 nên khiêng 1 tầng. Có thang máy thì không khiêng bộ → 0.
 */
const FLOOR_VALUES: Record<string, number> = {
  [FLOOR_OPTIONS[0]!]: 0,
  [FLOOR_OPTIONS[1]!]: 1,
  [FLOOR_OPTIONS[2]!]: 2,
  [FLOOR_OPTIONS[3]!]: 3,
  [FLOOR_OPTIONS[4]!]: 0,
};

export const floorNumberOf = (floor: string): number => FLOOR_VALUES[floor] ?? 0;

/** Địa chỉ trong form → BookingLocationRequest; null khi chưa đủ dữ liệu hoặc phường chưa có tọa độ. */
export const toLocationRequest = (a: AddressDetail) => {
  const center = wardCenter(a.province, a.ward);
  if (!center || !a.street.trim()) return null;
  const at = a.point ?? center;
  // houseType / floor chỉ giữ phần dùng tính giá; ghi lại nguyên văn lựa chọn của khách để Điều phối đọc
  const note = [a.propertyType, a.floor, a.note.trim()].filter(Boolean).join(' • ');
  return {
    province: a.province,
    ward: a.ward,
    street: a.street.trim(),
    address: formatAddress(a),
    lat: at.lat,
    lng: at.lng,
    houseType: houseTypeOf(a.propertyType) as HouseType,
    floor: floorNumberOf(a.floor),
    note: note || undefined,
  };
};
