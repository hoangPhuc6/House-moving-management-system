import { useCallback, useEffect, useMemo, useState } from 'react';
import { DEFAULT_START_TIME, isValidStartTime } from '@/constants/resources';
import type {
  CatalogService,
  CreateBookingRequest,
  ServiceMode,
  ServiceTypeCode,
  SurveyMethod,
  TruckOnlyEstimateRequest,
  VoucherCheckResponse,
} from '@/features/customer/services/types';
import { useApiQuery, useDebounced } from '@/hooks/useApiQuery';
import { errorMessage } from '@/services/httpClient';
import type { AddressDetail } from '@/types';
import {
  DRAFT_STORAGE_KEY,
  PHONE_REGEX,
  RENTAL_HOURS,
  emptyAddress,
  formatAddress,
  isAddressComplete,
  methodHasAppointment,
  normalizePhone,
} from './constants';
import { toLocationRequest, wardCenter } from './geo';
import { authApi } from '@/features/auth/services/authApi';
import { catalogApi } from '@/features/customer/services/catalogApi';
import { bookingApi } from '@/features/customer/services/bookingApi';
import { voucherApi } from '@/features/customer/services/voucherApi';
import { meetsMinOrder, voucherDiscount } from './voucher';

export interface WizardDraft {
  from: AddressDetail;
  to: AddressDetail;
  scheduledDate: string;
  timeSlot: string;
  flexibleTime: boolean;
  scheduleNote: string;
  serviceMode: ServiceMode;
  /** Số lượng theo id dịch vụ: trọn gói là tiện ích mong muốn (PACKING, ASSEMBLY), thuê xe là vật tư mua kèm (PACKING). */
  serviceQty: Record<number, number>;
  // ---------- Trọn gói ----------
  surveyMethod: SurveyMethod;
  surveyDate: string;
  surveyTimeSlotId: number | null;
  // ---------- Chỉ thuê xe ----------
  /** Số xe theo id loại xe. */
  vehicleQty: Record<number, number>;
  /** Số người bốc vác, đã gồm tài xế; 0 = chỉ thuê xe. */
  workers: number;
  rentalHours: number;
  // ---------- Liên hệ ----------
  customerName: string;
  phone: string;
  customerNote: string;
  /** Mã voucher khách đã bấm áp dụng; '' = không dùng. */
  voucherCode: string;
  agreed: boolean;
}

export type StepErrors = Partial<Record<string, string>>;

/** Nhóm dịch vụ khách được chọn lúc đặt, giống quy tắc ở BookingServiceImpl. */
export const SELECTABLE_GROUPS: Record<ServiceMode, ServiceTypeCode[]> = {
  FULL_PACKAGE: ['PACKING', 'ASSEMBLY'],
  TRUCK_ONLY: ['PACKING'],
};

const toISODate = (d: Date): string => {
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
};

export const todayISO = (): string => toISODate(new Date());

export const minMoveDate = (): string => {
  const d = new Date();
  d.setDate(d.getDate() + 1);
  return toISODate(d);
};

const defaultDraft = (): WizardDraft => {
  const d = new Date();
  d.setDate(d.getDate() + 3);
  return {
    from: emptyAddress(),
    to: emptyAddress(),
    scheduledDate: toISODate(d),
    timeSlot: DEFAULT_START_TIME,
    flexibleTime: false,
    scheduleNote: '',
    serviceMode: 'FULL_PACKAGE',
    serviceQty: {},
    surveyMethod: 'VIDEO_CALL',
    surveyDate: minMoveDate(),
    surveyTimeSlotId: null,
    vehicleQty: {},
    workers: 0,
    rentalHours: RENTAL_HOURS.default,
    customerName: '',
    phone: '',
    customerNote: '',
    voucherCode: '',
    agreed: false,
  };
};

const readDraft = (): WizardDraft | null => {
  try {
    const raw = window.localStorage.getItem(DRAFT_STORAGE_KEY);
    if (!raw) return null;
    const saved = { ...defaultDraft(), ...(JSON.parse(raw) as Partial<WizardDraft>), agreed: false };
    // Nháp cũ lưu khung giờ "07:00 - 09:00" → lấy giờ bắt đầu
    return { ...saved, timeSlot: saved.timeSlot.split(' - ')[0] ?? DEFAULT_START_TIME };
  } catch {
    return null;
  }
};

/** "07:30" → "07:30:00": giờ xe bắt đầu, ghép với ngày thành desiredStartAt. */
const slotStart = (time: string): string => `${time.split(' - ')[0] ?? DEFAULT_START_TIME}:00`;

const positiveEntries = (m: Record<number, number>) =>
  Object.entries(m)
    .map(([id, q]) => ({ id: Number(id), quantity: q }))
    .filter((x) => x.quantity > 0);

/** Kết quả kiểm lộ trình mà bước 2 cần để khóa ô khảo sát tận nơi. */
export interface RouteInfo {
  onSiteSurveyAllowed: boolean;
}

/** Trạng thái mã voucher khách đã áp dụng. */
export type VoucherState =
  | { status: 'none' }
  | { status: 'checking'; code: string }
  | { status: 'error'; code: string; message: string }
  | { status: 'invalid'; code: string; check: VoucherCheckResponse }
  | {
      status: 'valid';
      code: string;
      check: VoucherCheckResponse;
      /** Chỉ thuê xe: số giảm tạm tính trên giá đang hiện; null khi chưa có giá. */
      discount: number | null;
      /** Chỉ thuê xe: giá trước giảm chưa đạt giá trị đơn tối thiểu (backend sẽ không tạo đơn). */
      belowMinOrder: boolean;
    };

const voucherError = (v: VoucherState): string | undefined => {
  switch (v.status) {
    case 'checking':
      return 'Đang kiểm tra mã voucher, vui lòng chờ giây lát';
    case 'error':
      return `Chưa kiểm tra được mã voucher: ${v.message}`;
    case 'invalid':
      return `${v.check.message}. Bỏ mã hoặc nhập mã khác để tiếp tục`;
    case 'valid':
      return v.belowMinOrder ? 'Giá thuê chưa đạt giá trị đơn tối thiểu của mã voucher. Bỏ mã hoặc thêm dịch vụ để tiếp tục' : undefined;
    default:
      return undefined;
  }
};

export const validateStep = (
  draft: WizardDraft,
  step: number,
  route: RouteInfo | null = null,
  voucher: VoucherState = { status: 'none' },
): StepErrors => {
  const e: StepErrors = {};
  if (step === 0) {
    (['from', 'to'] as const).forEach((side) => {
      const a = draft[side];
      if (!a.ward) e[`${side}.ward`] = 'Chọn phường / xã';
      else if (!wardCenter(a.province, a.ward)) e[`${side}.ward`] = 'Phường / xã này chưa hỗ trợ định vị, vui lòng chọn phường khác';
      if (!a.street.trim()) e[`${side}.street`] = 'Nhập số nhà & tên đường';
    });
    if (isAddressComplete(draft.from) && isAddressComplete(draft.to) && formatAddress(draft.from) === formatAddress(draft.to)) {
      e['to.street'] = 'Điểm đến phải khác điểm xuất phát';
    }
    if (!draft.scheduledDate) e.scheduledDate = 'Chọn ngày chuyển nhà';
    else if (draft.scheduledDate < minMoveDate()) e.scheduledDate = 'Ngày chuyển phải từ ngày mai trở đi';
    if (!isValidStartTime(draft.timeSlot)) e.timeSlot = 'Chọn giờ bắt đầu trong giờ hoạt động';
  }
  if (step === 1 && draft.serviceMode === 'TRUCK_ONLY') {
    if (positiveEntries(draft.vehicleQty).length === 0) e.vehicles = 'Chọn ít nhất 1 xe';
    const h = draft.rentalHours;
    if (!(h >= RENTAL_HOURS.min && h <= RENTAL_HOURS.max) || (h * 2) % 1 !== 0) {
      e.rentalHours = `Số giờ thuê từ ${RENTAL_HOURS.min} đến ${RENTAL_HOURS.max} giờ, bước 0,5 giờ`;
    }
  }
  if (step === 1) {
    const ve = voucherError(voucher);
    if (ve) e.voucher = ve;
  }
  if (step === 1 && draft.serviceMode === 'FULL_PACKAGE') {
    if (draft.surveyMethod === 'ON_SITE' && route && !route.onSiteSurveyAllowed) {
      e.surveyMethod = 'Điểm đi ngoài bán kính khảo sát tận nơi, vui lòng chọn Video Call hoặc Gửi ảnh';
    }
    if (methodHasAppointment(draft.surveyMethod)) {
      if (!draft.surveyDate) e.surveyDate = 'Chọn ngày khảo sát';
      else if (draft.surveyDate < todayISO()) e.surveyDate = 'Ngày khảo sát không được ở quá khứ';
      else if (draft.scheduledDate && draft.surveyDate >= draft.scheduledDate) e.surveyDate = 'Ngày khảo sát phải trước ngày chuyển nhà';
      if (draft.surveyTimeSlotId === null) e.surveyTimeSlotId = 'Chọn khung giờ khảo sát';
    }
  }
  if (step === 2) {
    if (!draft.customerName.trim()) e.customerName = 'Vui lòng nhập họ tên';
    if (!PHONE_REGEX.test(normalizePhone(draft.phone))) e.phone = 'Số điện thoại không hợp lệ (VD: 0912 345 678)';
    if (!draft.agreed) e.agreed = 'Bạn cần xác nhận thông tin & đồng ý điều khoản';
  }
  return e;
};

export const useBookingWizard = () => {
  const [draft, setDraft] = useState<WizardDraft>(() => readDraft() ?? defaultDraft());
  const [restored] = useState(() => readDraft() !== null);

  const update = useCallback(<K extends keyof WizardDraft>(key: K, value: WizardDraft[K]) => setDraft((d) => ({ ...d, [key]: value })), []);
  const updateAddress = useCallback(
    (side: 'from' | 'to', patch: Partial<AddressDetail>) => setDraft((d) => ({ ...d, [side]: { ...d[side], ...patch } })),
    [],
  );
  const setServiceQty = useCallback(
    (serviceId: number, qty: number) => setDraft((d) => ({ ...d, serviceQty: { ...d.serviceQty, [serviceId]: Math.max(0, qty) } })),
    [],
  );
  const setVehicleQty = useCallback(
    (vehicleTypeId: number, qty: number) => setDraft((d) => ({ ...d, vehicleQty: { ...d.vehicleQty, [vehicleTypeId]: Math.max(0, qty) } })),
    [],
  );

  // ---------- Danh mục từ backend ----------
  const profile = useApiQuery((s) => authApi.me(s), []);
  const catalog = useApiQuery((s) => catalogApi.services(s), []);
  const vehicleTypes = useApiQuery((s) => catalogApi.vehicleTypes(s), []);
  const surveySlots = useApiQuery((s) => catalogApi.surveyTimeSlots(s), []);

  // Điền sẵn người liên hệ từ hồ sơ khi khách chưa nhập
  useEffect(() => {
    const p = profile.data;
    if (!p) return;
    setDraft((d) => ({
      ...d,
      customerName: d.customerName || p.fullName || '',
      phone: d.phone || p.phoneNumber || '',
    }));
  }, [profile.data]);

  // Khung giờ khảo sát mặc định: khung đầu tiên đang bật
  useEffect(() => {
    const slots = surveySlots.data;
    if (!slots?.length) return;
    setDraft((d) => (d.surveyTimeSlotId !== null && slots.some((s) => s.id === d.surveyTimeSlotId) ? d : { ...d, surveyTimeSlotId: slots[0]!.id }));
  }, [surveySlots.data]);

  /** Dịch vụ khách được chọn theo gói đang chọn, nhóm theo loại. */
  const selectableGroups = useMemo(
    () => (catalog.data ?? []).filter((g) => g.isActive && SELECTABLE_GROUPS[draft.serviceMode].includes(g.code)),
    [catalog.data, draft.serviceMode],
  );
  const serviceById = useMemo(() => {
    const m = new Map<number, CatalogService>();
    (catalog.data ?? []).forEach((g) => g.services.forEach((s) => m.set(s.id, s)));
    return m;
  }, [catalog.data]);

  const selectedServices = useMemo(() => {
    const allowed = new Set(selectableGroups.flatMap((g) => g.services.map((s) => s.id)));
    return positiveEntries(draft.serviceQty)
      .filter((x) => allowed.has(x.id))
      .map((x) => ({ service: serviceById.get(x.id)!, quantity: x.quantity }));
  }, [draft.serviceQty, selectableGroups, serviceById]);

  const selectedVehicles = useMemo(() => {
    const types = vehicleTypes.data ?? [];
    return positiveEntries(draft.vehicleQty)
      .map((x) => ({ type: types.find((t) => t.id === x.id), quantity: x.quantity }))
      .filter((x): x is { type: NonNullable<typeof x.type>; quantity: number } => Boolean(x.type));
  }, [draft.vehicleQty, vehicleTypes.data]);

  /** Mỗi xe tối đa maxWorkers người (gồm tài xế). */
  const maxWorkers = selectedVehicles.reduce((sum, v) => sum + v.type.maxWorkers * v.quantity, 0);

  // Giảm số người khi khách bớt xe
  useEffect(() => {
    if (draft.serviceMode === 'TRUCK_ONLY' && draft.workers > maxWorkers) update('workers', maxWorkers);
  }, [draft.serviceMode, draft.workers, maxWorkers, update]);

  // ---------- Kiểm lộ trình ----------
  const pickup = toLocationRequest(draft.from);
  const dropoff = toLocationRequest(draft.to);
  const coordsKey = pickup && dropoff ? `${pickup.lat},${pickup.lng}|${dropoff.lat},${dropoff.lng}` : '';
  const route = useApiQuery(
    (s) => bookingApi.checkRoute({ pickup: { lat: pickup!.lat, lng: pickup!.lng }, dropoff: { lat: dropoff!.lat, lng: dropoff!.lng } }, s),
    [coordsKey],
    Boolean(coordsKey),
  );
  const routeInfo = coordsKey && route.data && !route.loading ? route.data : null;

  // Điểm đi ra ngoài bán kính khảo sát tận nơi thì đổi sang Video Call
  useEffect(() => {
    if (routeInfo && !routeInfo.onSiteSurveyAllowed && draft.surveyMethod === 'ON_SITE') update('surveyMethod', 'VIDEO_CALL');
  }, [routeInfo, draft.surveyMethod, update]);

  // ---------- Giá thuê xe (xem ngay, không lưu) ----------
  const estimateRequest = useMemo<TruckOnlyEstimateRequest | null>(() => {
    if (draft.serviceMode !== 'TRUCK_ONLY' || !pickup || !dropoff || selectedVehicles.length === 0) return null;
    return {
      pickup: { lat: pickup.lat, lng: pickup.lng },
      dropoff: { lat: dropoff.lat, lng: dropoff.lng },
      vehicles: selectedVehicles.map((v) => ({ vehicleTypeId: v.type.id, quantity: v.quantity })),
      workers: draft.workers,
      rentalHours: draft.rentalHours,
      floorsFrom: pickup.floor,
      floorsTo: dropoff.floor,
      materials: selectedServices.map((s) => ({ serviceId: s.service.id, quantity: s.quantity })),
    };
    // pickup / dropoff đổi theo coordsKey và tầng
  }, [draft.serviceMode, coordsKey, pickup?.floor, dropoff?.floor, selectedVehicles, draft.workers, draft.rentalHours, selectedServices]); // eslint-disable-line react-hooks/exhaustive-deps
  const estimateKey = useDebounced(estimateRequest ? JSON.stringify(estimateRequest) : '', 400);
  const estimate = useApiQuery((s) => bookingApi.estimateTruckOnly(JSON.parse(estimateKey) as TruckOnlyEstimateRequest, s), [estimateKey], Boolean(estimateKey));
  const estimateFresh = estimateKey !== '' && estimateKey === (estimateRequest ? JSON.stringify(estimateRequest) : '');

  // ---------- Voucher ----------
  const voucherCheck = useApiQuery(
    (s) => voucherApi.check(draft.voucherCode, draft.serviceMode, s),
    [draft.voucherCode, draft.serviceMode],
    Boolean(draft.voucherCode),
  );
  const voucher = useMemo<VoucherState>(() => {
    const code = draft.voucherCode;
    if (!code) return { status: 'none' };
    if (voucherCheck.loading) return { status: 'checking', code };
    if (voucherCheck.error) return { status: 'error', code, message: errorMessage(voucherCheck.error) };
    const check = voucherCheck.data;
    if (!check) return { status: 'checking', code };
    if (!check.valid) return { status: 'invalid', code, check };
    const amount = draft.serviceMode === 'TRUCK_ONLY' && estimateFresh && estimate.data ? estimate.data.amount : null;
    return {
      status: 'valid',
      code,
      check,
      discount: amount === null ? null : voucherDiscount(check, amount),
      belowMinOrder: amount !== null && !meetsMinOrder(check, amount),
    };
  }, [draft.voucherCode, draft.serviceMode, voucherCheck.loading, voucherCheck.error, voucherCheck.data, estimateFresh, estimate.data]);

  const fromAddress = formatAddress(draft.from);
  const toAddress = formatAddress(draft.to);

  // ---------- Nháp ----------
  const saveDraft = (): boolean => {
    try {
      window.localStorage.setItem(DRAFT_STORAGE_KEY, JSON.stringify({ ...draft, agreed: false }));
      return true;
    } catch {
      return false;
    }
  };

  const clearDraft = () => {
    try {
      window.localStorage.removeItem(DRAFT_STORAGE_KEY);
    } catch {
      /* bộ nhớ trình duyệt không khả dụng — bỏ qua */
    }
  };

  const resetDraft = () => {
    clearDraft();
    setDraft(defaultDraft());
  };

  /** Dựng body POST /api/v1/bookings; null khi địa chỉ chưa định vị được (đã chặn ở bước 1). */
  const buildRequest = (): CreateBookingRequest | null => {
    if (!pickup || !dropoff) return null;
    const fullPackage = draft.serviceMode === 'FULL_PACKAGE';
    const appointment = fullPackage && methodHasAppointment(draft.surveyMethod);
    // Backend chỉ lưu giờ bắt đầu; giờ linh hoạt và ghi chú lịch ghi vào ghi chú đơn
    const note = [
      draft.flexibleTime ? 'Chưa cố định giờ, cần tư vấn thêm' : '',
      draft.scheduleNote.trim(),
      draft.customerNote.trim(),
    ]
      .filter(Boolean)
      .join('\n')
      .slice(0, 1000);
    return {
      serviceMode: draft.serviceMode,
      desiredStartAt: `${draft.scheduledDate}T${slotStart(draft.timeSlot)}`,
      contactName: draft.customerName.trim(),
      contactPhone: normalizePhone(draft.phone),
      note,
      pickup,
      dropoff,
      services: selectedServices.map((s) => ({ serviceId: s.service.id, quantity: s.quantity })),
      survey: fullPackage
        ? {
            method: draft.surveyMethod,
            date: appointment ? draft.surveyDate : undefined,
            timeSlotId: appointment ? (draft.surveyTimeSlotId ?? undefined) : undefined,
          }
        : undefined,
      vehicles: fullPackage ? [] : selectedVehicles.map((v) => ({ vehicleTypeId: v.type.id, quantity: v.quantity })),
      workers: fullPackage ? undefined : draft.workers,
      rentalHours: fullPackage ? undefined : draft.rentalHours,
      voucherCode: draft.voucherCode || undefined,
    };
  };

  return {
    draft,
    update,
    updateAddress,
    setServiceQty,
    setVehicleQty,
    restored,
    profile,
    catalog,
    vehicleTypes,
    surveySlots,
    selectableGroups,
    selectedServices,
    selectedVehicles,
    maxWorkers,
    route,
    routeInfo,
    estimate,
    estimateFresh,
    voucher,
    reloadVoucher: voucherCheck.reload,
    fromAddress,
    toAddress,
    saveDraft,
    clearDraft,
    resetDraft,
    buildRequest,
  };
};

export type BookingWizard = ReturnType<typeof useBookingWizard>;
