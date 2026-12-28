/**
 * Cầu nối API → mô hình Order của giao diện cũ (khu Điều phối & Admin).
 * Giao diện giữ nguyên, đọc state.orders / state.claims / state.resources như bản cũ;
 * dữ liệu được nạp từ backend, các thao tác có API được gọi thật rồi nạp lại.
 * Phần bản cũ có mà API chưa trả (thương lượng, phát sinh hiện trường, danh sách đồ khai báo…) để trống.
 * Phiếu vật tư & kho (F-04) nạp / thao tác qua materialBridge; lệnh việc hiện trường của đội qua fieldBridge.
 */
import { http, tokenStorage, type PageResponse } from '@/services/httpClient';
import { formatVND } from '@/services/format';
import { emptyMaterialSlip } from '@/services/materials';
import { primaryRole } from '@/features/auth/session';
import { setLiveStaffId } from '@/features/staff/session';
import { loadStaffSnapshot, submitSurveyReport } from '@/services/store/staffBridge';
import { CUSTOMER_ACTIONS, loadCustomerSnapshot } from '@/services/store/customerBridge';
import { FIELD_ACTIONS } from '@/services/store/fieldBridge';
import { loadMaterialSlips, MATERIAL_ACTIONS } from '@/services/store/materialBridge';
import { catalogApi } from '@/features/customer/services/catalogApi';
import { formatDateTime } from '@/features/customer/bookings/status';
import type {
  BookingDetailResponse,
  BookingStatus,
  Claim,
  Quotation,
  QuotationItem,
  VehicleTypeCatalog,
  CatalogService,
} from '@/features/customer/services/types';
import {
  incidentApi,
  managementBookingApi,
  managementClaimApi,
  managementPaymentApi,
  managementSurveyApi,
  scheduleApi,
  downtimeApi,
  type BookingCollection,
} from '@/features/coordinator/services/coordinatorApi';
import type {
  AvailableStaff,
  AvailableVehicle,
  ScheduleDetail,
  SurveyorOption,
  SurveySummary,
  VehicleIncident as ApiIncident,
  ResourceDowntime as ApiDowntime,
} from '@/features/coordinator/services/types';
import type {
  AppAction,
  AuditLogEntry,
  ClaimTicket,
  CrewAssignment,
  Order,
  OrderStatus,
  QuoteItem,
  ResourceAllocation,
  ResourceDowntime,
  StaffMember,
  StaffSkill,
  SurveyInput,
  Vehicle,
} from '@/types';

// ---------- Bảng tra id chuỗi (giao diện) ↔ id số (backend) ----------

export interface OrderRefs {
  bookingId: number;
  serviceMode: BookingDetailResponse['serviceMode'];
  apiStatus: BookingStatus;
  surveyId: number | null;
  scheduleId: number | null;
  incidentId: number | null;
  quotation: Quotation | null;
  /** Đơn áp voucher: số giảm do backend tính, không giảm tay thêm được. */
  hasVoucher: boolean;
  desiredStartAt: string;
}

export const orderRefs = new Map<string, OrderRefs>();
export const claimRefs = new Map<string, number>();
export const downtimeRefs = new Map<string, number>();
let vehicleTypes: VehicleTypeCatalog[] = [];
let services: CatalogService[] = [];

const vehicleKey = (id: number) => `v${id}`;
const staffKey = (userId: number) => `u${userId}`;
const numOf = (key: string) => Number(key.replace(/^[a-z]+/, ''));

/** MANAGE: Điều phối / Admin; STAFF: nhân viên (tab Khảo sát); CUSTOMER: khách hàng. null = chưa đăng nhập → dữ liệu demo. */
export const bridgeRole = (): 'MANAGE' | 'STAFF' | 'CUSTOMER' | null => {
  if (!tokenStorage.get()) return null;
  const role = primaryRole(tokenStorage.getRoles());
  if (role === 'COORDINATOR' || role === 'ADMIN') return 'MANAGE';
  if (role === 'STAFF') return 'STAFF';
  if (role === 'CUSTOMER') return 'CUSTOMER';
  return null;
};
export const bridgeEnabled = (): boolean => bridgeRole() !== null;

// ---------- Chuyển đổi ----------

const ms = (iso: string | null | undefined) => (iso ? new Date(iso).getTime() : Date.now());

const STATUS_MAP: Record<BookingStatus, OrderStatus> = {
  NEW_PENDING_SURVEY: 'NEW_PENDING_SURVEY',
  // Đơn chỉ thuê xe chờ duyệt: bản cũ để ở "chờ khảo sát", Điều phối gọi khách xác nhận xe rồi gửi báo giá.
  PENDING_REVIEW: 'NEW_PENDING_SURVEY',
  SURVEYED_PENDING_CONFIRM: 'SURVEYED_PENDING_CONFIRM',
  QUOTED_PENDING_SCHEDULE: 'QUOTED_PENDING_SCHEDULE',
  ASSIGNED: 'ASSIGNED',
  IN_TRANSIT: 'IN_TRANSIT',
  PENDING_PAYMENT_OR_CLAIM: 'PENDING_PAYMENT_OR_CLAIM',
  COMPLETED: 'COMPLETED',
  CANCELLED: 'CANCELLED_EXPIRED',
  EXPIRED: 'CANCELLED_EXPIRED',
};

const capacityOfType = (typeId: number | null) => vehicleTypes.find((t) => t.id === typeId)?.capacityTons ?? 0;
const typeOfCapacity = (capacity: number) => vehicleTypes.find((t) => t.capacityTons === capacity)?.id;

const toQuoteItem = (i: QuotationItem): QuoteItem => ({
  id: `q${i.id}`,
  name: i.itemName,
  category: i.category === 'OUT_OF_AREA' ? 'SURCHARGE' : i.category,
  unit: i.unit,
  unitPrice: Number(i.unitPrice),
  quantity: Number(i.quantity),
  note: i.note ?? undefined,
  offCatalog: i.isOffCatalog || undefined,
});

const baselineOf = (q: Quotation): SurveyInput => {
  const vehicles = q.items
    .filter((i) => i.category === 'VEHICLE')
    .map((i) => ({ capacity: capacityOfType(i.vehicleTypeId), qty: Number(i.quantity) }));
  return {
    distanceKm: q.basis?.distanceKm ?? 0,
    vehicles,
    workers: q.basis?.workers ?? 0,
    cartons: { S: 0, M: 0, L: 0 },
    tapeRolls: 0,
    peFilmRolls: 0,
    floorsFrom: q.basis?.floorsFrom ?? 0,
    floorsTo: q.basis?.floorsTo ?? 0,
    alleyFrom: q.basis?.alleyFromM ?? 0,
    alleyTo: q.basis?.alleyToM ?? 0,
    estimatedHours: q.estimatedHours ?? 0,
  };
};

/** Báo giá đang có hiệu lực: bản mới nhất chưa bị thay / hết hạn. */
const activeQuotation = (qs: Quotation[]): Quotation | null =>
  [...qs].sort((a, b) => b.version - a.version).find((q) => q.status === 'SENT' || q.status === 'ACCEPTED') ?? null;

/** Bản mới nhất bị khách từ chối (yêu cầu thương lượng) khi đơn còn chờ chốt: Điều phối sửa từ bản này rồi gửi lại. */
const rejectedQuotation = (status: BookingStatus, qs: Quotation[]): Quotation | null => {
  const latest = [...qs].sort((a, b) => b.version - a.version)[0];
  return status === 'SURVEYED_PENDING_CONFIRM' && latest?.status === 'REJECTED' ? latest : null;
};

/** Lời khách nhắn khi từ chối báo giá, backend ghi ở nhật ký đơn: "Khách từ chối báo giá phiên bản N: <lý do>". */
const negotiationOf = (b: BookingDetailResponse): Order['negotiation'] => {
  const log = b.auditLogs.filter((l) => l.action === 'QUOTE_REJECTED').sort((x, y) => y.id - x.id)[0];
  const reason = log?.detail?.replace(/^Khách từ chối báo giá phiên bản \d+:?\s*/, '').trim();
  return { requestedAt: ms(log?.createdAt), message: reason || 'Khách từ chối báo giá, không ghi lý do.' };
};

const PREF: Record<string, 'VIDEO_CALL' | 'ON_SITE' | 'PHOTOS_ONLY'> = { PHOTO: 'PHOTOS_ONLY', VIDEO_CALL: 'VIDEO_CALL', ON_SITE: 'ON_SITE' };

const auditOf = (b: BookingDetailResponse): AuditLogEntry[] =>
  b.auditLogs.map((l) => ({
    id: `al${l.id}`,
    timestamp: ms(l.createdAt),
    actor: l.actorName ?? 'Hệ thống',
    actorRole: l.actorRole ?? 'SYSTEM',
    action: l.action,
    detail: l.detail ?? '',
  }));

interface OrderSources {
  booking: BookingDetailResponse;
  survey: SurveySummary | null;
  quotations: Quotation[];
  schedule: ScheduleDetail | null;
  incident: ApiIncident | null;
  collected: BookingCollection | null;
}

/** Cọc bảo lưu có hạn 3 tháng kể từ ngày hủy (DepositCreditLedger ở backend). */
const heldUntil = (cancelledAt: string): string => {
  const [y, m, d] = cancelledAt.slice(0, 10).split('-').map(Number);
  const last = new Date(y!, m! + 3, 0).getDate();
  return new Date(y!, m! + 2, Math.min(d!, last)).toLocaleDateString('vi-VN');
};

const floorLabel = (n: number) => (n <= 0 ? 'Tầng trệt' : `Tầng ${n + 1}`);

export const toOrder = ({ booking: b, survey, quotations, schedule, incident, collected }: OrderSources): Order => {
  const rejected = rejectedQuotation(b.status, quotations);
  const q = rejected ?? activeQuotation(quotations);
  const route = b.route;
  const waitFee = Number(schedule?.schedule.waitFee ?? 0);
  const activeStaff = schedule?.schedule.staff.filter((s) => s.status === 'ASSIGNED') ?? [];
  const activeVehicles = schedule?.schedule.vehicles.filter((v) => v.status === 'ASSIGNED') ?? [];
  const crew: CrewAssignment[] = activeStaff.map((s) => ({
    staffId: staffKey(s.userId),
    role: s.role,
    vehicleId: s.vehicleId != null ? vehicleKey(s.vehicleId) : null,
  }));
  const leader = activeStaff.find((s) => s.leader) ?? activeStaff.find((s) => s.role === 'DRIVER') ?? null;
  const laborService = b.services.find((s) => /bốc|khuân|labor/i.test(s.serviceName));
  const hoursUntil = (ms(b.desiredStartAt) - Date.now()) / 3_600_000;

  orderRefs.set(b.bookingCode, {
    bookingId: b.id,
    serviceMode: b.serviceMode,
    apiStatus: b.status,
    surveyId: survey?.id ?? null,
    scheduleId: schedule?.schedule.id ?? null,
    incidentId: incident?.id ?? null,
    quotation: q,
    hasVoucher: b.auditLogs.some((l) => l.action === 'QUOTE_SENT' && /\(voucher /.test(l.detail ?? '')),
    desiredStartAt: b.desiredStartAt,
  });

  return {
    id: b.bookingCode,
    customerName: b.contactName || b.customerName,
    phone: b.contactPhone,
    fromAddress: route?.pickupAddress ?? '',
    toAddress: route?.dropoffAddress ?? '',
    houseType: route?.pickupHouseType ?? 'GROUND_FLOOR',
    scheduledDate: b.desiredStartAt.slice(0, 10),
    timeSlot: b.desiredStartAt.slice(11, 16),
    status: STATUS_MAP[b.status],
    customerPhotos: Array.from({ length: survey?.attachmentCount ?? 0 }, (_, i) => ({ category: 'OTHER' as const, name: `Tệp khách gửi ${i + 1}` })),
    // API chưa trả danh sách đồ khách khai báo.
    items: [],
    requestedServices: b.services.map((s) => s.serviceName),
    requestedQty: Object.fromEntries(b.services.map((s) => [s.serviceName, Number(s.quantity)])),
    referenceQuote: null,
    surveyAssignment: survey?.staff
      ? { assignedAt: ms(survey.assignedAt), note: '', surveyorId: staffKey(survey.staff.userId) }
      : null,
    surveyReport: null,
    // Đơn thuê xe chưa duyệt chưa có báo giá: lấy số giờ khách thuê
    estimatedHours: q?.estimatedHours != null ? Number(q.estimatedHours) : b.rentalHours != null ? Number(b.rentalHours) : null,
    vehicleIncident: incident ? { kind: incident.kind, note: incident.description ?? '', reportedAt: ms(incident.reportedAt) } : null,
    negotiation: rejected ? negotiationOf(b) : null,
    surveyMethod: q ? (survey?.surveyMethod ?? (b.serviceMode === 'TRUCK_ONLY' ? 'TRUCK_CONFIRM' : null)) : null,
    quoteItems: q ? q.items.map(toQuoteItem) : [],
    quotedWorkers: q?.basis?.workers ?? null,
    discountPercent: q && Number(q.amount) > 0 ? Math.round((Number(q.discountAmount) / Number(q.amount)) * 100) : 0,
    // API chưa có phát sinh hiện trường cho Điều phối.
    surcharges: [],
    surveyRecord: q
      ? { method: survey?.surveyMethod ?? 'TRUCK_CONFIRM', baseline: baselineOf(q), note: q.note ?? '', photos: [], recordedAt: ms(q.createdAt) }
      : null,
    depositRequired: Number(q?.depositRequired ?? 0),
    depositPaid: Number(collected?.depositPaid ?? 0),
    balancePaid: Number(collected?.finalPaid ?? 0),
    materials: emptyMaterialSlip(),
    // Giá chốt của backend chưa gồm phí chờ (cộng riêng khi thu tiền cuối).
    finalRevenue: b.status === 'COMPLETED' ? Number(b.finalAmount ?? q?.finalAmount ?? 0) + waitFee : null,
    flags: {
      isVehicleIncident: !!incident,
      waitingMinutes: schedule?.schedule.waitingMinutes ?? 0,
      waitFee,
      hoursUntilDeparture: Math.round(hoursUntil * 10) / 10,
    },
    fieldStage: schedule?.schedule.fieldStage ?? 'NOT_STARTED',
    // Đang có sự cố thì xe chính là xe hỏng (đơn nhiều xe)
    vehicleId: incident ? vehicleKey(incident.vehicleId) : activeVehicles[0] ? vehicleKey(activeVehicles[0].vehicleId) : null,
    vehicleIds: activeVehicles.map((v) => vehicleKey(v.vehicleId)),
    crewIds: crew.map((c) => c.staffId),
    crew,
    leaderId: leader ? staffKey(leader.userId) : null,
    auditLog: auditOf(b),
    autoCancelDeadline: b.status === 'SURVEYED_PENDING_CONFIRM' && !rejected && q?.validUntil ? ms(q.validUntil) : null,
    depositReservedUntil: b.cancelMode === 'HOLD' && b.cancelledAt ? heldUntil(b.cancelledAt) : null,
    createdAt: ms(b.createdAt),
    bookingDetails: {
      from: {
        province: route?.pickupProvince ?? '',
        ward: route?.pickupWard ?? '',
        street: route?.pickupStreet ?? '',
        propertyType: '',
        floor: floorLabel(route?.pickupFloor ?? 0),
        note: route?.pickupNote ?? '',
        point: route ? { lat: route.pickupLat, lng: route.pickupLng } : undefined,
      },
      to: {
        province: route?.dropoffProvince ?? '',
        ward: route?.dropoffWard ?? '',
        street: route?.dropoffStreet ?? '',
        propertyType: '',
        floor: floorLabel(route?.dropoffFloor ?? 0),
        note: route?.dropoffNote ?? '',
        point: route ? { lat: route.dropoffLat, lng: route.dropoffLng } : undefined,
      },
      serviceMode: b.serviceMode,
      surveyPreference: survey ? (PREF[survey.surveyMethod] ?? null) : null,
      laborCount: b.serviceMode === 'TRUCK_ONLY' ? (laborService?.quantity ?? 0) : 0,
      vehicles: b.vehicles.map((v) => ({ capacity: capacityOfType(v.vehicleTypeId), qty: v.quantity })),
      surveyDate: survey?.surveyDate ?? '',
      surveyContactSlot: survey?.timeSlot?.label ?? '',
      flexibleTime: false,
      scheduleNote: '',
      email: '',
      customerNote: b.note ?? '',
    },
    surveyMediaSubmittedAt: survey && survey.attachmentCount > 0 ? ms(survey.createdAt) : null,
  };
};

const toClaim = (c: Claim): ClaimTicket => {
  const key = `KN-${String(c.id).padStart(4, '0')}`;
  claimRefs.set(key, c.id);
  const title = c.description.split('\n')[0]?.slice(0, 80) || 'Khiếu nại';
  return {
    id: key,
    bookingId: c.bookingId,
    orderId: c.bookingCode,
    customerName: c.reportedByName ?? '',
    title,
    description: c.description,
    status: c.status,
    // API không có số tiền khách yêu cầu.
    requestedAmount: 0,
    proposedAmount: c.status === 'PENDING_APPROVAL' && c.agreedAmount != null ? Number(c.agreedAmount) : null,
    approvedAmount: c.status === 'APPROVED' && c.agreedAmount != null ? Number(c.agreedAmount) : null,
    payoutStatus: c.payoutStatus,
    handlingNote: c.handlingNote ?? '',
    createdAt: ms(c.createdAt),
    // Tải khi mở phiếu, xem CrewEvidence
    packingEvidence: [],
    customerEvidence: c.attachments.map((a) => ({
      id: `ca${a.id}`,
      kind: a.fileType === 'VIDEO' ? 'VIDEO' : 'PHOTO',
      caption: 'Ảnh / video khách gửi',
      takenAt: formatDateTime(a.createdAt),
      tone: 'neutral' as const,
      url: a.accessUrl,
    })),
  };
};

// ---------- Nạp dữ liệu ----------

const pageAll = async <T>(fetch: (page: number) => Promise<PageResponse<T>>, max = 5): Promise<T[]> => {
  const out: T[] = [];
  for (let p = 0; p < max; p += 1) {
    const res = await fetch(p);
    out.push(...res.items);
    if (res.last || res.items.length === 0) break;
  }
  return out;
};

const safe = <T>(p: Promise<T>, fallback: T): Promise<T> => p.catch(() => fallback);

const hasQuote = (s: BookingStatus) => !['NEW_PENDING_SURVEY', 'PENDING_REVIEW'].includes(s);
const hasSchedule = (s: BookingStatus) => ['QUOTED_PENDING_SCHEDULE', 'ASSIGNED', 'IN_TRANSIT', 'PENDING_PAYMENT_OR_CLAIM', 'COMPLETED'].includes(s);
const hasMoney = (s: BookingStatus) => !['NEW_PENDING_SURVEY', 'PENDING_REVIEW'].includes(s);

export interface Snapshot {
  orders: Order[];
  claims: ClaimTicket[];
  resources: ResourceAllocation;
}

const isoLocal = (d: Date) => {
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}:00`;
};

export const loadSnapshot = async (): Promise<Snapshot> => {
  if (bridgeRole() === 'STAFF') return loadStaffSnapshot();
  setLiveStaffId(null);
  [vehicleTypes, services] = await Promise.all([safe(catalogApi.vehicleTypes(), vehicleTypes), safe(catalogApi.services().then((g) => g.flatMap((t) => t.services)), services)]);
  if (bridgeRole() === 'CUSTOMER') return loadCustomerSnapshot();
  const isAdmin = primaryRole(tokenStorage.getRoles()) === 'ADMIN';
  const now = new Date();
  const soon = new Date(now.getTime() + 3_600_000);

  const [summaries, surveys, incidents, claims, movers, freeVehicles, freeStaff, adminVehicles, downtimes] = await Promise.all([
    pageAll((page) => managementBookingApi.list({ page, size: 100, sort: 'createdAt,desc' })),
    safe(pageAll((page) => managementSurveyApi.list({ page, size: 100 })), [] as SurveySummary[]),
    safe(pageAll((page) => incidentApi.list({ status: 'REPORTED', page, size: 100 })), [] as ApiIncident[]),
    safe(pageAll((page) => managementClaimApi.list({ page, size: 100 })), [] as Claim[]),
    safe(managementSurveyApi.movers(), [] as SurveyorOption[]),
    safe(scheduleApi.availableVehicles(isoLocal(now), isoLocal(soon)), [] as AvailableVehicle[]),
    safe(scheduleApi.availableStaff(isoLocal(now), isoLocal(soon)), [] as AvailableStaff[]),
    // Chỉ Admin xem được toàn bộ xe; Điều phối dùng danh sách xe rảnh + xe đã gán.
    isAdmin
      ? safe(http.get<PageResponse<AvailableVehicle>>('/api/v1/admin/vehicles', { params: { page: 0, size: 200 } }).then((r) => r.items), [] as AvailableVehicle[])
      : Promise.resolve([] as AvailableVehicle[]),
    safe(downtimeApi.list({ size: 200 }).then((r) => r.items), [] as ApiDowntime[]),
  ]);

  const surveyOf = new Map<number, SurveySummary>();
  for (const s of surveys) {
    const prev = surveyOf.get(s.bookingId);
    if (!prev || s.id > prev.id) surveyOf.set(s.bookingId, s);
  }
  const incidentOf = new Map<number, ApiIncident>();
  for (const i of incidents) incidentOf.set(i.bookingId, i);

  const orders = await Promise.all(
    summaries.map(async (s) => {
      const [booking, quotations, schedule, collected] = await Promise.all([
        managementBookingApi.get(s.id),
        hasQuote(s.status) ? safe(managementBookingApi.quotations(s.id), [] as Quotation[]) : Promise.resolve([] as Quotation[]),
        hasSchedule(s.status) ? safe(scheduleApi.ofBooking(s.id), null) : Promise.resolve(null),
        hasMoney(s.status) ? safe(managementPaymentApi.collected(s.id), null) : Promise.resolve(null),
      ]);
      return { booking, survey: surveyOf.get(s.id) ?? null, quotations, schedule: schedule ?? null, incident: incidentOf.get(s.id) ?? null, collected };
    }),
  );

  orderRefs.clear();
  const codeOf = new Map(orders.map((o) => [o.booking.id, o.booking.bookingCode]));
  const slips = await loadMaterialSlips((id) => codeOf.get(id));
  const mapped = orders.map((o) => {
    const order = toOrder(o);
    const slip = slips.get(o.booking.id);
    return { ...order, materials: slip ?? order.materials, usesMaterials: !!slip?.lines.length };
  });

  // ---- Nguồn lực: gộp danh sách xe / người từ các nguồn có quyền đọc ----
  const vehicleMap = new Map<string, Vehicle>();
  const addVehicle = (id: number, plate: string, tons: number, busy: string | null) => {
    const key = vehicleKey(id);
    const prev = vehicleMap.get(key);
    vehicleMap.set(key, {
      id: key,
      plateNumber: plate,
      capacityTons: tons,
      status: busy || prev?.status === 'BUSY' ? 'BUSY' : 'AVAILABLE',
      currentShiftTime: null,
      busyOrderId: busy ?? prev?.busyOrderId ?? null,
    });
  };
  for (const v of [...adminVehicles, ...freeVehicles]) addVehicle(v.id, v.licensePlate, v.capacityTons, null);
  const staffMap = new Map<string, StaffMember>();
  const addStaff = (userId: number, code: string, name: string, phone: string | null, license?: string | null, skills?: StaffSkill[] | null) => {
    const key = staffKey(userId);
    const prev = staffMap.get(key);
    // Bằng lái thật theo available-staff (null = không có bằng). Không rõ (undefined) thì giữ giá trị đã biết,
    // chưa biết gì thì cho chọn, backend kiểm khi gán đội. API chưa trả ngày hết hạn nên hạn do backend kiểm.
    const known = license !== undefined;
    const lic = known
      ? license
        ? { licenseClass: license === 'B2' ? ('B2' as const) : ('C' as const), expiresAt: '2099-12-31' }
        : null
      : prev
        ? prev.license
        : { licenseClass: 'C' as const, expiresAt: '2099-12-31' };
    const knowsAssembly = skills ? skills.includes('ASSEMBLY') : !!prev?.skills.includes('ASSEMBLY');
    staffMap.set(key, {
      id: key,
      code: code || prev?.code || '',
      name: name || prev?.name || '',
      phone: phone ?? prev?.phone ?? '',
      userId: key,
      // Ai cũng bốc xếp được, có bằng lái thì lái được; tháo lắp thì theo hồ sơ nhân viên.
      skills: [...(lic ? (['DRIVE', 'LOAD'] as const) : (['LOAD'] as const)), ...(knowsAssembly ? (['ASSEMBLY'] as const) : [])],
      license: lic,
      status: 'ACTIVE',
    });
  };
  for (const m of movers) addStaff(m.userId, m.staffCode, m.fullName, null);
  for (const s of freeStaff) addStaff(s.userId, s.staffCode, s.fullName, null, s.licenseClass ?? null, s.skills);
  for (const o of orders) {
    const sch = o.schedule?.schedule;
    if (!sch) continue;
    // Chỉ xe đang chạy mới là bận lúc này; xe đã xếp cho ngày khác vẫn nhận chuyến khác giờ (màn xếp xe hỏi backend theo khung giờ).
    const running = o.booking.status === 'IN_TRANSIT';
    for (const v of sch.vehicles) if (v.status === 'ASSIGNED') addVehicle(v.vehicleId, v.licensePlate, v.capacityTons, running ? o.booking.bookingCode : null);
    for (const s of sch.staff) if (s.status === 'ASSIGNED') addStaff(s.userId, s.staffCode, s.fullName, s.phoneNumber);
  }

  downtimeRefs.clear();
  const mappedDowntimes: ResourceDowntime[] = downtimes.map((d) => {
    const key = `dt${d.id}`;
    downtimeRefs.set(key, d.id);
    return {
      id: key,
      target: d.target,
      resourceId: d.target === 'VEHICLE' ? vehicleKey(d.vehicleId ?? 0) : staffKey(d.staffUserId ?? 0),
      reason: d.reason,
      from: d.fromDate,
      to: d.toDate,
      note: d.note ?? '',
      createdAt: ms(d.createdAt),
    };
  });

  return {
    orders: mapped,
    claims: claims.map(toClaim),
    resources: { vehicles: [...vehicleMap.values()], staff: [...staffMap.values()], downtimes: mappedDowntimes },
  };
};

// ---------- Thao tác → API ----------

const refsOf = (orderId: string): OrderRefs => {
  const r = orderRefs.get(orderId);
  if (!r) throw new Error(`Không tìm thấy đơn ${orderId} trên hệ thống.`);
  return r;
};

const addHours = (iso: string, h: number) => isoLocal(new Date(new Date(iso).getTime() + h * 3_600_000));

const sameName = (a: string, b: string) => a.normalize('NFC').trim().toLowerCase() === b.normalize('NFC').trim().toLowerCase();
const findService = (re: RegExp) => services.find((x) => re.test(x.name.normalize('NFC')));

/** Vật tư theo ô số liệu khảo sát → dòng vật tư của bảng giá backend (tên thùng hai bên khác nhau nên dò theo cỡ). */
const materialsOfInput = (input: SurveyInput) =>
  (
    [
      [/carton.*lớn/i, input.cartons.L, 'thùng lớn'],
      [/carton.*vừa/i, input.cartons.M, 'thùng vừa'],
      [/carton.*nhỏ/i, input.cartons.S, 'thùng nhỏ'],
      [/băng keo/i, input.tapeRolls, 'băng keo'],
      [/màng pe/i, input.peFilmRolls, 'màng PE'],
    ] as [RegExp, number, string][]
  )
    .filter(([, qty]) => qty > 0)
    .map(([re, quantity, label]) => {
      const svc = findService(re);
      if (!svc) throw new Error(`Bảng giá trên hệ thống chưa có ${label}. Bỏ mục này hoặc báo Admin thêm vào bảng giá.`);
      return { serviceId: svc.id, quantity };
    });

const offCatalogLine = (i: QuoteItem) => ({
  name: i.name.trim(),
  category: i.category,
  unit: i.unit,
  quantity: i.quantity,
  unitPrice: i.unitPrice,
  note: i.note?.trim() ?? '',
});

/** Dịch vụ thêm tay phải có trong bảng giá backend; không khớp thì báo lỗi, không lặng lẽ bỏ dòng. */
const serviceLine = (i: QuoteItem) => {
  const svc = services.find((x) => sameName(x.name, i.name));
  if (!svc) throw new Error(`"${i.name}" không có trong bảng giá trên hệ thống. Nhập thành khoản ngoài bảng giá.`);
  return { serviceId: svc.id, quantity: i.quantity, note: i.note };
};

/** Báo giá đầu: phần tự tính lấy từ số liệu khảo sát, cộng dịch vụ thêm và khoản ngoài bảng giá. */
const quoteBody = (input: SurveyInput, items: QuoteItem[], estimatedHours: number, note: string) => ({
  vehicles: input.vehicles
    .map((v) => ({ vehicleTypeId: typeOfCapacity(v.capacity) ?? 0, quantity: v.qty }))
    .filter((v) => v.vehicleTypeId > 0 && v.quantity > 0),
  workers: input.workers,
  estimatedHours,
  floorsFrom: input.floorsFrom,
  floorsTo: input.floorsTo,
  alleyFromM: input.alleyFrom,
  alleyToM: input.alleyTo,
  materials: materialsOfInput(input),
  extras: items.filter((i) => i.category === 'SERVICE' && !i.offCatalog).map(serviceLine),
  offCatalog: items.filter((i) => i.offCatalog).map(offCatalogLine),
  note: note.trim() || undefined,
});

/**
 * Báo giá lại từ bản đang có: đọc từng dòng đã lưu ở backend rồi áp thay đổi của Điều phối.
 * Dòng hệ thống tự tính (ngoài giờ, lầu, hẻm, ngoài vùng) không sửa tay được: báo lỗi thay vì bỏ qua.
 */
const requoteBody = (
  o: Order,
  r: OrderRefs,
  change: Pick<Extract<AppAction, { type: 'UPDATE_QUOTE_ITEMS' }>, 'patches' | 'removedIds' | 'added' | 'discountPercent' | 'note'>,
) => {
  if (!o.surveyRecord || !r.quotation) throw new Error('Đơn chưa có báo giá để sửa.');
  if (r.hasVoucher && change.discountPercent !== o.discountPercent) {
    throw new Error('Đơn đã áp voucher nên không giảm giá tay thêm được. Để nguyên ô giảm giá rồi gửi lại.');
  }
  const base = o.surveyRecord.baseline;
  const vehicles: { vehicleTypeId: number; quantity: number }[] = [];
  const materials: { serviceId: number; quantity: number; note?: string }[] = [];
  const extras: { serviceId: number; quantity: number; note?: string }[] = [];
  const offCatalog: ReturnType<typeof offCatalogLine>[] = [];
  const oldWorkers = base.workers;
  let workers = oldWorkers;
  let subtotal = 0;
  let overtime = 0;

  for (const line of o.quoteItems) {
    const api = r.quotation.items.find((x) => `q${x.id}` === line.id);
    const removed = change.removedIds.includes(line.id);
    const now: QuoteItem = { ...line, ...(change.patches.find((x) => x.id === line.id) ?? {}) };
    const quantity = removed ? 0 : now.quantity;
    const code = services.find((x) => x.id === api?.serviceId)?.code ?? null;
    if (line.offCatalog) {
      if (quantity > 0) offCatalog.push(offCatalogLine(now));
    } else if (api?.vehicleTypeId != null && api.category !== 'OUT_OF_AREA') {
      // Dòng phí ngoài vùng cũng gắn loại xe nhưng không phải một xe, để hệ thống tự tính lại
      if (quantity > 0) vehicles.push({ vehicleTypeId: api.vehicleTypeId, quantity });
    } else if (code === 'LABOR') {
      workers = quantity;
    } else if (api?.serviceId == null || code) {
      if (quantity !== line.quantity) {
        throw new Error(`Dòng "${line.name}" do hệ thống tự tính, không sửa tay được. Cần bớt tiền thì dùng ô giảm giá toàn đơn.`);
      }
      if (code === 'LABOR_OVERTIME') {
        overtime = line.unitPrice * line.quantity;
        continue;
      }
    } else if (quantity > 0) {
      (line.category === 'MATERIAL' ? materials : extras).push({ serviceId: api.serviceId, quantity, note: line.note });
    }
    subtotal += quantity * now.unitPrice;
  }
  for (const i of change.added) {
    if (i.offCatalog) offCatalog.push(offCatalogLine(i));
    else (i.category === 'MATERIAL' ? materials : extras).push(serviceLine(i));
    subtotal += i.quantity * i.unitPrice;
  }
  // Ngoài giờ = số giờ vượt × số người: đổi số người thì dòng này đổi theo.
  subtotal += oldWorkers > 0 ? (overtime * workers) / oldWorkers : 0;

  return {
    vehicles,
    workers,
    estimatedHours: o.estimatedHours ?? base.estimatedHours,
    floorsFrom: base.floorsFrom,
    floorsTo: base.floorsTo,
    alleyFromM: base.alleyFrom,
    alleyToM: base.alleyTo,
    materials,
    extras,
    offCatalog,
    discountAmount: r.hasVoucher ? undefined : Math.round((subtotal * change.discountPercent) / 100),
    note: change.note.trim() || undefined,
  };
};

const requote = async (orders: Order[], orderId: string, change: Parameters<typeof requoteBody>[2]) => {
  const o = orders.find((x) => x.id === orderId);
  if (!o) throw new Error('Đơn chưa có báo giá để sửa.');
  const r = refsOf(orderId);
  const q = await managementBookingApi.createQuote(r.bookingId, requoteBody(o, r, change));
  return `Đã gửi lại báo giá ${orderId}: tổng ${formatVND(Number(q.finalAmount))}.`;
};

/**
 * Các thao tác có API. Trả về thông báo thành công; ném lỗi khi backend từ chối.
 * Thao tác không có ở đây (và không có trong MATERIAL_ACTIONS / FIELD_ACTIONS) chạy trên store cục bộ như bản cũ (chưa có API).
 */
export const API_ACTIONS: Partial<Record<AppAction['type'], (a: never, orders: Order[]) => Promise<string>>> = {
  SUBMIT_SURVEY_REPORT: (a: Extract<AppAction, { type: 'SUBMIT_SURVEY_REPORT' }>) => submitSurveyReport(a),
  ASSIGN_SURVEYOR: async (a: Extract<AppAction, { type: 'ASSIGN_SURVEYOR' }>) => {
    const r = refsOf(a.orderId);
    if (!r.surveyId) throw new Error('Đơn chưa có phiếu khảo sát.');
    await managementSurveyApi.assign(r.surveyId, numOf(a.surveyorId), a.note);
    return `Đã phân người khảo sát cho ${a.orderId}.`;
  },
  UNASSIGN_SURVEYOR: async (a: Extract<AppAction, { type: 'UNASSIGN_SURVEYOR' }>) => {
    const r = refsOf(a.orderId);
    if (!r.surveyId) throw new Error('Đơn chưa có phiếu khảo sát.');
    await managementSurveyApi.unassign(r.surveyId);
    return `Đã gỡ người khảo sát của ${a.orderId}, đơn chờ phân lại.`;
  },
  SUBMIT_SURVEY: async (a: Extract<AppAction, { type: 'SUBMIT_SURVEY' }>) => {
    const r = refsOf(a.orderId);
    if (r.serviceMode === 'TRUCK_ONLY' && r.apiStatus === 'PENDING_REVIEW') {
      await managementBookingApi.review(r.bookingId, 'APPROVE', a.evidence.note || undefined);
      return `Đã duyệt đơn thuê xe ${a.orderId}, báo giá đã gửi khách.`;
    }
    await managementBookingApi.createQuote(r.bookingId, quoteBody(a.input, a.items, a.estimatedHours, [a.evidence.note, a.adjustReason].filter(Boolean).join(' — ')));
    return `Đã gửi báo giá ${a.orderId} cho khách.`;
  },
  UPDATE_QUOTE_ITEMS: (a: Extract<AppAction, { type: 'UPDATE_QUOTE_ITEMS' }>, orders) => requote(orders, a.orderId, a),
  /** Giữ giá và gửi lại sau khi khách thương lượng: một bản báo giá mới cùng nội dung. */
  RESEND_QUOTE: (a: Extract<AppAction, { type: 'RESEND_QUOTE' }>, orders) =>
    requote(orders, a.orderId, {
      patches: [],
      removedIds: [],
      added: [],
      discountPercent: orders.find((x) => x.id === a.orderId)?.discountPercent ?? 0,
      note: a.note,
    }),
  ASSIGN_RESOURCES: async (a: Extract<AppAction, { type: 'ASSIGN_RESOURCES' }>, orders) => {
    const r = refsOf(a.orderId);
    const o = orders.find((x) => x.id === a.orderId);
    let scheduleId = r.scheduleId;
    if (!scheduleId) {
      const start = r.desiredStartAt.slice(0, 19);
      const created = await scheduleApi.create(r.bookingId, { scheduledStartAt: start, scheduledEndAt: addHours(start, o?.estimatedHours ?? 4) });
      scheduleId = created.schedule.id;
    }
    await scheduleApi.assignVehicles(scheduleId, a.vehicleIds.map(numOf));
    const leader = a.crew.find((c) => c.role === 'DRIVER')?.staffId;
    const result = await scheduleApi.assignStaff(
      scheduleId,
      a.crew.map((c) => ({ userId: numOf(c.staffId), role: c.role, vehicleId: c.vehicleId ? numOf(c.vehicleId) : null, leader: c.staffId === leader })),
    );
    // Backend chỉ chuyển đơn sang ASSIGNED khi đội khớp báo giá; chưa khớp thì báo rõ lý do.
    if (!result.team.complete) {
      throw new Error(`Đã lưu xe & đội nhưng đơn ${a.orderId} chưa chuyển sang "Đã xếp đội": ${result.team.missing.join('; ')}.`);
    }
    return `Đã gán xe & đội cho ${a.orderId}.`;
  },
  RESCHEDULE: async (a: Extract<AppAction, { type: 'RESCHEDULE' }>) => {
    const r = await managementBookingApi.reschedule(refsOf(a.orderId).bookingId, `${a.newDate}T${a.newSlot.slice(0, 5)}:00`, a.reason ?? '');
    const when = `${a.newSlot.slice(0, 5)} ngày ${a.newDate.split('-').reverse().join('/')}`;
    return r.teamReleased ? `Đã đổi giờ đi ${a.orderId} sang ${when}. Đội cũ bận giờ này, cần xếp lại xe và người.` : `Đã đổi giờ đi ${a.orderId} sang ${when}.`;
  },
  TRANSFER_VEHICLE: async (a: Extract<AppAction, { type: 'TRANSFER_VEHICLE' }>, orders) => {
    const r = refsOf(a.orderId);
    if (!r.incidentId) throw new Error('Đơn không có sự cố đang chờ xử lý.');
    const snap = lastSnapshot;
    const known = snap?.resources.vehicles.find((v) => v.plateNumber === a.plateNumber);
    const now = new Date();
    const vehicleId = known
      ? numOf(known.id)
      : (await scheduleApi.availableVehicles(isoLocal(now), isoLocal(new Date(now.getTime() + 3_600_000)))).find((v) => v.licensePlate === a.plateNumber)?.id;
    // Gửi thiếu xe thì backend hiểu là sửa tại chỗ, nên biển số lạ phải báo lỗi chứ không bỏ qua.
    if (!vehicleId) throw new Error(`Không có xe ${a.plateNumber} trong đội xe. Chọn biển số trong danh sách gợi ý.`);
    const driver = snap?.resources.staff.find((s) => s.name === a.driverName);
    if (!driver) throw new Error('Không tìm thấy tài xế đã chọn. Tải lại trang rồi thử lại.');
    await incidentApi.resolve(r.incidentId, {
      replacementVehicleId: vehicleId,
      // Tài xế cũ đi theo xe thay: backend tự chuyển người đang gắn với xe hỏng, gửi lại sẽ bị coi là trùng
      replacementDriverUserId: orders.find((o) => o.id === a.orderId)?.crewIds.includes(driver.id) ? undefined : numOf(driver.id),
      repairUntil: a.repairUntil || undefined,
    });
    return `Đã xử lý sự cố xe của ${a.orderId}.`;
  },
  CLAIM_INVESTIGATE: async (a: Extract<AppAction, { type: 'CLAIM_INVESTIGATE' }>) => {
    await managementClaimApi.investigate(claimId(a.claimId));
    return `Đã nhận xử lý ${a.claimId}.`;
  },
  CLAIM_PROPOSE_PAYOUT: async (a: Extract<AppAction, { type: 'CLAIM_PROPOSE_PAYOUT' }>) => {
    await managementClaimApi.propose(claimId(a.claimId), a.amount, a.note);
    return `Đã gửi đề xuất bồi thường ${a.claimId} cho Admin duyệt.`;
  },
  CLAIM_REJECT: async (a: Extract<AppAction, { type: 'CLAIM_REJECT' }>) => {
    const role = primaryRole(tokenStorage.getRoles());
    const id = claimId(a.claimId);
    if (role === 'ADMIN') await http.patch(`/api/v1/admin/claims/${id}/reject`, { note: a.note.trim() });
    else await managementClaimApi.reject(id, a.note);
    return `Đã từ chối ${a.claimId}.`;
  },
  CLAIM_APPROVE_PAYOUT: async (a: Extract<AppAction, { type: 'CLAIM_APPROVE_PAYOUT' }>) => {
    await http.patch(`/api/v1/admin/claims/${claimId(a.claimId)}/approve`, {});
    return `Đã duyệt chi bồi thường ${a.claimId}. Phiếu chi nằm ở trang Hoàn tiền.`;
  },
  CLAIM_SEND_BACK: async (a: Extract<AppAction, { type: 'CLAIM_SEND_BACK' }>) => {
    await http.patch(`/api/v1/admin/claims/${claimId(a.claimId)}/return`, { note: a.note.trim() });
    return `Đã trả ${a.claimId} về Điều phối.`;
  },
  ADD_DOWNTIME: async (a: Extract<AppAction, { type: 'ADD_DOWNTIME' }>) => {
    await downtimeApi.create({
      target: a.target,
      vehicleId: a.target === 'VEHICLE' ? numOf(a.resourceId) : undefined,
      staffUserId: a.target === 'STAFF' ? numOf(a.resourceId) : undefined,
      reason: a.reason,
      fromDate: a.from,
      toDate: a.to,
      note: a.note.trim() || undefined,
    });
    return 'Đã ghi lịch nghỉ.';
  },
  UPDATE_DOWNTIME: async (a: Extract<AppAction, { type: 'UPDATE_DOWNTIME' }>) => {
    const id = downtimeRefs.get(a.id);
    if (!id) throw new Error('Không tìm thấy lịch nghỉ.');
    await downtimeApi.update(id, { reason: a.reason, fromDate: a.from, toDate: a.to, note: a.note.trim() || undefined });
    return 'Đã lưu lịch nghỉ.';
  },
  END_DOWNTIME: async (a: Extract<AppAction, { type: 'END_DOWNTIME' }>) => {
    const id = downtimeRefs.get(a.id);
    if (!id) throw new Error('Không tìm thấy lịch nghỉ.');
    await downtimeApi.remove(id);
    return 'Đã kết thúc lịch nghỉ.';
  },
};

type ActionMap = Partial<Record<AppAction['type'], (a: never, orders: Order[]) => Promise<string>>>;
/**
 * Nút của bản demo chưa nối API: báo lỗi rõ thay vì hiện "thành công" rồi mất khi dữ liệu nạp lại.
 * Nối xong API nào thì bỏ tên ở đây.
 */
const NOT_WIRED: AppAction['type'][] = [
  'COORD_SEND_SURCHARGE',
  'COORD_REJECT_SURCHARGE',
  'COORD_WITHDRAW_SURCHARGE',
  'APPROVE_REFUND',
  'CANCEL_ORDER',
  'ADD_VEHICLE',
  'UPDATE_VEHICLE',
  'REMOVE_VEHICLE',
  'UPSERT_STAFF',
];
const notWired = async (): Promise<string> => {
  throw new Error('Chức năng này chưa nối với hệ thống nên chưa lưu được.');
};
/** Điều phối / Admin: thao tác đơn + phiếu vật tư (Admin). */
const MANAGE_ACTIONS: ActionMap = { ...Object.fromEntries(NOT_WIRED.map((t) => [t, notWired])), ...API_ACTIONS, ...MATERIAL_ACTIONS };
/** Nhân viên: gửi khảo sát + thao tác hiện trường của Leader. */
const STAFF_ACTIONS: ActionMap = { SUBMIT_SURVEY_REPORT: API_ACTIONS.SUBMIT_SURVEY_REPORT, ...FIELD_ACTIONS };

/** Bộ thao tác → API theo vai trò đang đăng nhập; undefined = chạy trên store cục bộ. */
export const actionHandler = (type: AppAction['type']) => {
  const role = bridgeRole();
  if (!role) return undefined;
  return (role === 'CUSTOMER' ? CUSTOMER_ACTIONS : role === 'STAFF' ? STAFF_ACTIONS : MANAGE_ACTIONS)[type];
};

const claimId = (key: string) => {
  const id = claimRefs.get(key);
  if (!id) throw new Error(`Không tìm thấy khiếu nại ${key}.`);
  return id;
};

let lastSnapshot: Snapshot | null = null;
export const rememberSnapshot = (s: Snapshot | null) => {
  lastSnapshot = s;
};
/** Đang dùng dữ liệu thật mà lần nạp đầu chưa xong. */
export const snapshotPending = (): boolean => bridgeEnabled() && lastSnapshot === null;
