/**
 * Cầu nối API cho tab Khảo sát của nhân viên (F-08): nạp lịch khảo sát được phân cho người đang đăng nhập
 * thành Order của giao diện cũ, và gửi kết quả khảo sát (đồ đạc, ảnh, đề xuất) thành báo giá qua API người khảo sát.
 * Lệnh việc vận chuyển và hiện trường (F-04) nạp từ API chuyến của đội (fieldBridge) rồi gộp vào cùng danh sách.
 */
import { MIN_SURVEY_INPUT } from '@/constants/pricing';
import { authApi } from '@/features/auth/services/authApi';
import { FLOOR_OPTIONS } from '@/features/customer/booking/constants';
import { catalogApi } from '@/features/customer/services/catalogApi';
import type { CatalogService, VehicleTypeCatalog } from '@/features/customer/services/types';
import { assemblyLines, assemblyServicePattern } from '@/features/order/assembly';
import { surveyorApi } from '@/features/staff/services/surveyorApi';
import type { FieldQuoteRequest, FieldSurvey, PricingResult, SurveySummary } from '@/features/staff/services/types';
import { setLiveStaffId } from '@/features/staff/session';
import { clearDraft } from '@/features/staff/surveyDraft';
import { formatDateVN, formatVND } from '@/services/format';
import { emptyMaterialSlip } from '@/services/materials';
import type { AppAction, Order, OrderStatus, ReferenceQuote, StaffMember, SurveyInput, SurveyItem } from '@/types';
import type { Snapshot } from '@/services/store/apiBridge';
import { loadFieldJobs } from '@/services/store/fieldBridge';

interface SurveyRefs {
  surveyId: number;
  bookingId: number;
  itemIds: number[];
  /** Km hệ thống tính từ hai địa chỉ; null khi đơn chưa có. */
  distanceKm: number | null;
  depotToPickupKm: number;
  depotToDropoffKm: number;
}
const surveyRefs = new Map<string, SurveyRefs>();
let services: CatalogService[] = [];
let vehicleTypes: VehicleTypeCatalog[] = [];

export const surveyRefOf = (orderId: string): SurveyRefs | undefined => surveyRefs.get(orderId);
export const vehicleTypeIdOf = (capacity: number): number => vehicleTypes.find((t) => Number(t.capacityTons) === capacity)?.id ?? 0;

const ms = (iso: string | null | undefined) => (iso ? new Date(iso).getTime() : Date.now());
const staffKey = (userId: number) => `u${userId}`;
const isoDate = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;

const STATUS: Record<SurveySummary['status'], OrderStatus> = {
  PENDING: 'NEW_PENDING_SURVEY',
  ASSIGNED: 'NEW_PENDING_SURVEY',
  // Người khảo sát gửi báo giá thẳng cho khách → đơn chờ khách cọc.
  SUBMITTED: 'SURVEYED_PENDING_CONFIRM',
  CANCELLED: 'CANCELLED_EXPIRED',
};
const METHOD_LABEL = { PHOTO: 'Qua ảnh', VIDEO_CALL: 'Video call', ON_SITE: 'Tận nơi' } as const;
const PREF = { PHOTO: 'PHOTOS_ONLY', VIDEO_CALL: 'VIDEO_CALL', ON_SITE: 'ON_SITE' } as const;

/** Chỉ mang quãng đường của đơn vào form; các số tiền để 0 (API không trả báo giá tham khảo cho người khảo sát). */
const distanceOnly = (km: number): ReferenceQuote => ({
  currency: 'VND',
  distanceKm: km,
  includedKm: 0,
  chargeableExtraKm: 0,
  disclaimer: '',
  financialSummary: { subtotal: 0, discountAmount: 0, totalEstimated: 0, depositRequired: 0 },
  categoryFees: { transportFee: 0, serviceFee: 0, surchargeFee: 0 },
  breakdownItems: [],
  appliedVoucher: null,
});

/** Số tầng khiêng bộ khách khai → lựa chọn ở form đặt, để form khảo sát điền sẵn thang bộ. */
const floorOption = (floors: number | null | undefined): string => (floors ? (FLOOR_OPTIONS[Math.min(floors, 3)] ?? '') : '');

const toOrder = (s: SurveySummary, f: FieldSurvey): Order => {
  const route = f.route;
  const surveyorId = s.staff ? staffKey(s.staff.userId) : '';
  surveyRefs.set(s.bookingCode, {
    surveyId: s.id,
    bookingId: s.bookingId,
    itemIds: f.items.map((i) => i.id),
    distanceKm: route?.estimatedDistanceKm != null ? Number(route.estimatedDistanceKm) : null,
    depotToPickupKm: Number(route?.depotToPickupKm ?? 0),
    depotToDropoffKm: Number(route?.depotToDropoffKm ?? 0),
  });
  const slot = f.timeSlot ? `${f.timeSlot.label} ${f.timeSlot.startTime.slice(0, 5)} – ${f.timeSlot.endTime.slice(0, 5)}` : '';
  const items = f.items.map((i) => ({ name: i.itemName, qty: i.quantity, fragile: i.isFragile, disassemble: i.disassemblyRequired, note: i.note ?? undefined }));
  const km = Number(route?.estimatedDistanceKm ?? 0);
  return {
    id: s.bookingCode,
    customerName: s.contactName,
    phone: s.contactPhone,
    fromAddress: route?.pickupAddress ?? s.pickupAddress,
    toAddress: route?.dropoffAddress ?? '',
    houseType: route?.pickupHouseType ?? 'GROUND_FLOOR',
    scheduledDate: s.desiredStartAt.slice(0, 10),
    timeSlot: s.desiredStartAt.slice(11, 16),
    status: STATUS[s.status],
    customerPhotos: Array.from({ length: s.attachmentCount }, (_, i) => ({ category: 'OTHER' as const, name: `Tệp khách gửi ${i + 1}` })),
    items: [],
    requestedServices: f.booking.requestedServices ?? [],
    referenceQuote: km > 0 ? distanceOnly(km) : null,
    surveyAssignment: s.staff ? { assignedAt: ms(s.assignedAt), note: f.assignNote ?? '', surveyorId } : null,
    surveyReport:
      s.status === 'SUBMITTED'
        ? { submittedAt: ms(s.assignedAt), surveyorId, items, note: '', photos: [], proposal: { ...MIN_SURVEY_INPUT, distanceKm: km } }
        : null,
    estimatedHours: null,
    vehicleIncident: null,
    negotiation: null,
    surveyMethod: s.status === 'SUBMITTED' ? s.surveyMethod : null,
    quoteItems: [],
    discountPercent: 0,
    surcharges: [],
    surveyRecord: null,
    depositRequired: 0,
    depositPaid: 0,
    balancePaid: 0,
    materials: emptyMaterialSlip(),
    finalRevenue: null,
    flags: { isVehicleIncident: false, waitingMinutes: 0, hoursUntilDeparture: Math.round((ms(s.desiredStartAt) - Date.now()) / 360_000) / 10 },
    fieldStage: 'NOT_STARTED',
    vehicleId: null,
    vehicleIds: [],
    crewIds: [],
    crew: [],
    leaderId: null,
    // API người khảo sát không trả nhật ký đơn: dựng thông báo "được phân khảo sát" từ chính lần phân công.
    auditLog: s.staff
      ? [
          {
            id: `sv${s.id}`,
            timestamp: ms(s.assignedAt),
            actor: 'Điều phối',
            actorRole: 'COORDINATOR',
            action: 'Bạn được phân khảo sát',
            detail: [METHOD_LABEL[s.surveyMethod], f.surveyDate ? `${formatDateVN(f.surveyDate)} ${slot}`.trim() : '', route?.pickupAddress ?? s.pickupAddress].filter(Boolean).join(' · '),
          },
        ]
      : [],
    autoCancelDeadline: null,
    depositReservedUntil: null,
    createdAt: ms(s.bookingCreatedAt),
    bookingDetails: {
      from: { province: route?.pickupProvince ?? '', ward: route?.pickupWard ?? '', street: route?.pickupStreet ?? '', propertyType: '', floor: floorOption(route?.pickupFloor), note: route?.pickupNote ?? '' },
      to: { province: route?.dropoffProvince ?? '', ward: route?.dropoffWard ?? '', street: route?.dropoffStreet ?? '', propertyType: '', floor: floorOption(route?.dropoffFloor), note: route?.dropoffNote ?? '' },
      serviceMode: 'FULL_PACKAGE',
      surveyPreference: PREF[s.surveyMethod],
      laborCount: 0,
      surveyDate: f.surveyDate ?? '',
      surveyContactSlot: slot,
      flexibleTime: false,
      scheduleNote: '',
      email: '',
      customerNote: f.booking.note ?? '',
    },
    surveyMediaSubmittedAt: s.attachmentCount > 0 ? ms(s.createdAt) : null,
  };
};

export const loadStaffSnapshot = async (): Promise<Snapshot> => {
  const [me, groups, types] = await Promise.all([
    authApi.me(),
    catalogApi.services().catch(() => []),
    catalogApi.vehicleTypes().catch(() => vehicleTypes),
  ]);
  services = groups.flatMap((g) => g.services);
  vehicleTypes = types;
  const key = staffKey(me.id);
  setLiveStaffId(key);

  // API chỉ cho xem tối đa 31 ngày mỗi lần: lấy 2 tháng trước → 2 tháng sau theo từng khúc 31 ngày.
  const now = Date.now();
  const windows: { from: string; to: string }[] = [];
  for (let start = now - 62 * 86_400_000; start < now + 62 * 86_400_000; start += 31 * 86_400_000) {
    windows.push({ from: isoDate(new Date(start)), to: isoDate(new Date(start + 30 * 86_400_000)) });
  }
  const [jobs, work, ...chunks] = await Promise.all([
    loadFieldJobs(),
    surveyorApi.myWork(),
    ...windows.map((w) => surveyorApi.list(w).catch(() => [] as SurveySummary[])),
  ]);
  const history = chunks.flat();
  const byId = new Map<number, SurveySummary>();
  for (const s of [...history, ...work]) byId.set(s.id, s);
  // Mỗi đơn lấy lần khảo sát mới nhất.
  const latest = new Map<string, SurveySummary>();
  for (const s of byId.values()) {
    const prev = latest.get(s.bookingCode);
    if (!prev || s.id > prev.id) latest.set(s.bookingCode, s);
  }
  surveyRefs.clear();
  const surveys = await Promise.all([...latest.values()].map(async (s) => toOrder(s, await surveyorApi.get(s.id))));
  // Cùng một đơn vừa khảo sát vừa đi chuyến: lấy lệnh việc, giữ phần khảo sát để tab Khảo sát vẫn thấy.
  const byCode = new Map(surveys.map((o) => [o.id, o]));
  for (const j of jobs.orders) {
    const sv = byCode.get(j.id);
    byCode.set(j.id, sv ? { ...j, surveyAssignment: sv.surveyAssignment, surveyReport: sv.surveyReport, surveyMethod: sv.surveyMethod, auditLog: [...sv.auditLog, ...j.auditLog] } : j);
  }
  const self: StaffMember = { id: key, code: me.staffCode ?? '', name: me.fullName ?? me.email, phone: me.phoneNumber ?? '', userId: key, skills: ['DRIVE', 'LOAD'], license: null, status: 'ACTIVE' };
  return {
    orders: [...byCode.values()],
    claims: [],
    resources: {
      vehicles: jobs.vehicles,
      staff: [self, ...jobs.staff.filter((s) => s.id !== key)],
      downtimes: [],
    },
  };
};

// ---------- Gửi kết quả khảo sát ----------

const findService = (re: RegExp) => services.find((s) => re.test(s.name.normalize('NFC')));

/** Vật tư đóng gói của đề xuất → dòng vật tư theo bảng giá backend. */
const materialLines = (p: SurveyInput) =>
  [
    [findService(/carton.*lớn/i), p.cartons.L],
    [findService(/carton.*vừa/i), p.cartons.M],
    [findService(/carton.*nhỏ/i), p.cartons.S],
    [findService(/băng keo/i), p.tapeRolls],
    [findService(/màng pe/i), p.peFilmRolls],
  ]
    .filter((x): x is [CatalogService, number] => !!x[0] && Number(x[1]) > 0)
    .map(([s, q]) => ({ serviceId: s.id, quantity: q }));

const fileOf = async (url: string, name: string) => {
  const blob = await (await fetch(url)).blob();
  return new File([blob], name || 'anh-khao-sat.jpg', { type: blob.type || 'image/jpeg' });
};

/**
 * Số liệu người khảo sát chốt → thân báo giá. Dùng chung cho xem giá trước và gửi thật để hai số luôn khớp.
 * Ném lỗi khi bảng giá thiếu dịch vụ tháo lắp hoặc loại xe, thay vì lặng lẽ bỏ dòng.
 */
const quoteRequestOf = (orderId: string, p: SurveyInput, items: SurveyItem[], note: string): FieldQuoteRequest => {
  const serviceOf = (name: string) => services.find((s) => s.name.trim().toLowerCase() === name.trim().toLowerCase());
  const extras: { serviceId: number; quantity: number; note?: string }[] = [];
  const offCatalog: NonNullable<FieldQuoteRequest['offCatalog']> = [];
  for (const x of p.extras ?? []) {
    const svc = serviceOf(x.name);
    if (svc) extras.push({ serviceId: svc.id, quantity: x.qty, note: x.note || undefined });
    else offCatalog.push({ name: x.name.trim(), category: 'SURCHARGE', unit: x.unit.trim() || 'gói', quantity: x.qty, unitPrice: x.unitPrice ?? 0, note: x.note.trim() });
  }
  // Món bật "Tháo lắp" thành dòng dịch vụ có giá, để báo giá không thiếu tiền tháo lắp
  for (const line of assemblyLines(items)) {
    const svc = findService(assemblyServicePattern(line.kind));
    if (!svc) throw new Error(`Bảng giá không có dịch vụ "${line.label}" nên chưa gửi được báo giá. Nhờ Quản trị viên bật lại dịch vụ này.`);
    if (!extras.some((e) => e.serviceId === svc.id)) extras.push({ serviceId: svc.id, quantity: line.quantity, note: line.itemNames.join(', ').slice(0, 255) });
  }
  const vehicles = p.vehicles.map((v) => ({ vehicleTypeId: vehicleTypeIdOf(v.capacity), quantity: v.qty })).filter((v) => v.vehicleTypeId > 0 && v.quantity > 0);
  if (vehicles.length === 0) throw new Error('Loại xe đề xuất không có trong danh mục xe của hệ thống.');
  // Không sửa km thì không gửi, để giữ nguyên số của đơn
  const changedKm = p.distanceKm > 0 && p.distanceKm !== surveyRefs.get(orderId)?.distanceKm;
  return {
    distanceKm: changedKm ? p.distanceKm : undefined,
    vehicles,
    workers: p.workers,
    estimatedHours: p.estimatedHours,
    floorsFrom: p.floorsFrom,
    floorsTo: p.floorsTo,
    alleyFromM: p.alleyFrom,
    alleyToM: p.alleyTo,
    materials: materialLines(p),
    extras,
    offCatalog,
    note: note || undefined,
  };
};

/** Giá hệ thống sẽ gửi khách nếu bấm gửi bây giờ (chưa trừ voucher). */
export const previewSurveyQuote = (orderId: string, p: SurveyInput, items: SurveyItem[], signal?: AbortSignal): Promise<PricingResult> => {
  const r = surveyRefs.get(orderId);
  const { note: _note, ...body } = quoteRequestOf(orderId, p, items, '');
  return surveyorApi.preview({ ...body, distanceKm: p.distanceKm, depotToPickupKm: r?.depotToPickupKm ?? 0, depotToDropoffKm: r?.depotToDropoffKm ?? 0 }, signal);
};

export const submitSurveyReport = async (a: Extract<AppAction, { type: 'SUBMIT_SURVEY_REPORT' }>): Promise<string> => {
  const r = surveyRefs.get(a.orderId);
  if (!r) throw new Error(`Không tìm thấy lịch khảo sát của ${a.orderId}.`);
  // Dựng báo giá trước: thiếu dịch vụ / loại xe thì báo lỗi ngay, chưa đụng tới danh sách đồ và ảnh đã lưu
  const quote = quoteRequestOf(a.orderId, a.proposal, a.items, a.note);
  // Lần gửi trước có thể dừng giữa chừng: xóa ảnh và danh sách đồ đã lưu rồi ghi lại, không để trùng
  const saved = await surveyorApi.listAttachments(r.surveyId);
  await Promise.all(saved.filter((x) => x.source === 'SURVEYOR').map((x) => surveyorApi.deleteAttachment(r.surveyId, x.id)));
  await Promise.all(r.itemIds.map((id) => surveyorApi.deleteItem(r.surveyId, id)));
  r.itemIds = [];
  const created = [];
  for (const it of a.items) {
    const item = await surveyorApi.addItem(r.surveyId, {
      itemName: it.name.trim(),
      quantity: it.qty,
      isFragile: it.fragile,
      disassemblyRequired: it.disassemble,
      note: it.note?.trim() || undefined,
    });
    r.itemIds.push(item.id);
    created.push(item);
  }
  for (const ph of a.photos) {
    const item = created.find((c) => ph.subject && c.itemName === ph.subject);
    await surveyorApi.uploadAttachment(r.surveyId, await fileOf(ph.url, ph.name), { category: ph.category, subject: ph.subject, surveyItemId: item?.id });
  }
  const sent = await surveyorApi.sendQuote(r.bookingId, quote);
  clearDraft(a.orderId);
  return `Đã gửi báo giá ${a.orderId} cho khách: ${formatVND(Number(sent.finalAmount))}.`;
};

/** Khách vắng, không vào được nhà…: hệ thống trả đơn về hàng chờ để Điều phối hẹn lại. */
export const failSurvey = async (orderId: string, reason: string): Promise<void> => {
  const r = surveyRefs.get(orderId);
  if (!r) throw new Error(`Không tìm thấy lịch khảo sát của ${orderId}.`);
  await surveyorApi.fail(r.surveyId, reason);
};
