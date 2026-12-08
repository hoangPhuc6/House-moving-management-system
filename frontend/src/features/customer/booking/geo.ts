import type { Coordinate, HouseType } from '@/features/customer/services/types';
import type { AddressDetail } from '@/types';
import { FLOOR_OPTIONS, formatAddress, houseTypeOf } from './constants';

/**
 * Tọa độ gần đúng (tâm phường) cho danh sách phường rút gọn ở ADMIN_AREAS.
 * Backend bắt buộc lat/lng để tính km từ bãi xe (phí ngoài vùng, bán kính khảo sát tận nơi); form chưa có bản đồ
 * nên lấy tâm phường. Sai số vài trăm mét, đủ cho bán kính 10 km / 20 km. Thay bằng chọn điểm trên bản đồ
 * (Goong, MAP_API_KEY ở backend) khi có.
 */
const WARD_CENTERS: Record<string, Record<string, [number, number]>> = {
  'TP. Hồ Chí Minh': {
    'Phường Sài Gòn': [10.7769, 106.7009],
    'Phường Bến Thành': [10.7725, 106.698],
    'Phường Tân Định': [10.7905, 106.6905],
    'Phường Cầu Ông Lãnh': [10.766, 106.696],
    'Phường Bàn Cờ': [10.773, 106.68],
    'Phường Xuân Hòa': [10.782, 106.688],
    'Phường Nhiêu Lộc': [10.787, 106.68],
    'Phường Tân Thuận': [10.752, 106.73],
    'Phường Tân Hưng': [10.745, 106.7],
    'Phường Tân Mỹ': [10.735, 106.72],
    'Phường Phú Thuận': [10.73, 106.74],
    'Phường Bình Thạnh': [10.803, 106.696],
    'Phường Gia Định': [10.809, 106.693],
    'Phường Thạnh Mỹ Tây': [10.804, 106.718],
    'Phường Bình Quới': [10.82, 106.73],
    'Phường Gò Vấp': [10.827, 106.688],
    'Phường Hạnh Thông': [10.824, 106.68],
    'Phường An Nhơn': [10.84, 106.678],
    'Phường An Khánh': [10.787, 106.73],
    'Phường Thủ Đức': [10.85, 106.755],
    'Phường Linh Xuân': [10.88, 106.77],
    'Phường Long Bình': [10.845, 106.835],
    'Phường Thủ Dầu Một': [10.98, 106.655],
    'Phường Vũng Tàu': [10.346, 107.084],
  },
  'Hà Nội': {
    'Phường Hoàn Kiếm': [21.0285, 105.8542],
    'Phường Cửa Nam': [21.0245, 105.843],
    'Phường Cầu Giấy': [21.033, 105.8],
    'Phường Nghĩa Đô': [21.045, 105.798],
    'Phường Yên Hòa': [21.02, 105.79],
    'Phường Đống Đa': [21.015, 105.827],
    'Phường Láng': [21.013, 105.807],
    'Phường Kim Liên': [21.007, 105.836],
    'Phường Ô Chợ Dừa': [21.019, 105.824],
    'Phường Hà Đông': [20.971, 105.778],
    'Phường Dương Nội': [20.98, 105.75],
  },
  'Đà Nẵng': {
    'Phường Hải Châu': [16.068, 108.221],
    'Phường Hòa Cường': [16.04, 108.222],
    'Phường Thanh Khê': [16.067, 108.19],
    'Phường Sơn Trà': [16.08, 108.24],
    'Phường An Hải': [16.062, 108.238],
    'Phường Ngũ Hành Sơn': [16.0, 108.255],
    'Phường Hội An': [15.88, 108.335],
  },
};

export const wardCenter = (province: string, ward: string): Coordinate | null => {
  const c = WARD_CENTERS[province]?.[ward];
  return c ? { lat: c[0], lng: c[1] } : null;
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
  // houseType / floor chỉ giữ phần dùng tính giá; ghi lại nguyên văn lựa chọn của khách để Điều phối đọc
  const note = [a.propertyType, a.floor, a.note.trim()].filter(Boolean).join(' • ');
  return {
    province: a.province,
    ward: a.ward,
    street: a.street.trim(),
    address: formatAddress(a),
    lat: center.lat,
    lng: center.lng,
    houseType: houseTypeOf(a.propertyType) as HouseType,
    floor: floorNumberOf(a.floor),
    note: note || undefined,
  };
};
