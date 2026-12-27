/**
 * Cầu nối API hiện trường cho đội vận chuyển (F-04, phía Leader):
 * nạp các chuyến được phân thành lệnh việc (Order) của giao diện cũ, và nối các thao tác hiện trường
 * (bước field_stage, nhận / trả vật tư, đồng hồ chờ, bản phát sinh, quyết toán) với API thật.
 * Mọi thay đổi giá là một version báo giá mới do backend tính; giao diện không tự tính phí chờ hay tổng tiền.
 */
import { FIELD_STAGE_LABEL } from '@/constants/order';
import { tripLogTitle } from '@/features/order/auditText';
import { SURCHARGE_TYPE_META } from '@/constants/surcharge';
import { landingPriceApi, type PriceTable } from '@/features/landing/priceApi';
import { catalogApi } from '@/features/customer/services/catalogApi';
import type { BookingStatus, CatalogService, CatalogServiceType } from '@/features/customer/services/types';
import {
  fieldApi,
  type CreateRevisionBody,
  type FieldItem,
  type FieldRevision,
  type FieldSchedule,
  type RevisionOffCatalogLine,
  type RevisionServiceLine,
  type SettlementBody,
  type WaitStatus,
} from '@/features/staff/services/fieldApi';
import type { VehicleIncident } from '@/features/coordinator/services/types';
import type { MaterialSlipApiStatus, MaterialSlipDetail } from '@/features/admin/services/inventoryApi';
import { ApiError } from '@/services/httpClient';
import { formatVND } from '@/services/format';
import { emptyMaterialSlip } from '@/services/materials';
import { tokenStorage } from '@/services/httpClient';
import { primaryRole } from '@/features/auth/session';
import { toMaterialSlip } from '@/services/store/materialBridge';
import type { AppAction, CrewAssignment, EvidencePhoto, MaterialQuantities, Order, OrderStatus, StaffMember, Vehicle } from '@/types';

// ---------- Tham chiếu chuyến thật ----------

export interface FieldRefs {
  scheduleId: number;
  bookingId: number;
  leader: boolean;
  serviceMode: 'FULL_PACKAGE' | 'TRUCK_ONLY';
  slipId: number | null;
  slipStatus: MaterialSlipApiStatus | null;
  /** null khi không phải Leader (API chờ chỉ cho Leader xem). */
  wait: WaitStatus | null;
  items: FieldItem[];
  /** Bản phát sinh đã báo và phản hồi của khách, mới nhất trước. */
  revisions: FieldRevision[];
  /** Giá mỗi km thêm của xe tôi đi, theo bảng giá đang áp dụng; null khi chưa có bảng giá. */
  kmPrice: number | null;
  /** Lúc bắt đầu làm (backend tính giờ hệ thống ghi từ mốc này tới lúc gửi quyết toán). */
  actualStartAt: string | null;
  /** Quyết toán Leader đã gửi trên máy này, chờ khách xác nhận (backend chưa trả trạng thái này cho Leader). */
  settlementSent: SentSettlement | null;
}
const fieldRefs = new Map<string, FieldRefs>();
let services: CatalogService[] = [];
let serviceGroups: CatalogServiceType[] = [];
let priceTable: PriceTable | null = null;

/** Giá km nối tiếp quãng đường đã báo giá: lấy theo bậc giá của loại xe. */
const kmPriceOf = (vehicleTypeId: number | null | undefined, quotedKm: number): number | null => {
  const tiers = priceTable?.vehicles.find((v) => v.id === vehicleTypeId)?.tiers ?? [];
  const tier = tiers.find((t) => quotedKm >= Number(t.fromKm) && (t.toKm === null || quotedKm < Number(t.toKm)));
  return tier ? Number(tier.pricePerKm) : null;
};

/** Bảng giá (đã nạp cùng danh sách chuyến) cho form phát sinh / quyết toán. */
export const fieldServiceGroups = (): CatalogServiceType[] => serviceGroups;

/** null = không đăng nhập vai trò nhân viên hoặc đơn không phải chuyến thật. */
export const liveFieldOf = (orderId: string): FieldRefs | null =>
  tokenStorage.get() && primaryRole(tokenStorage.getRoles()) === 'STAFF' ? (fieldRefs.get(orderId) ?? null) : null;

const refOf = (orderId: string): FieldRefs => {
  const r = fieldRefs.get(orderId);
  if (!r) throw new Error(`Không tìm thấy chuyến của đơn ${orderId} trên hệ thống.`);
  return r;
};
const leaderOf = (orderId: string): FieldRefs => {
  const r = refOf(orderId);
  if (!r.leader) throw new Error('Chỉ trưởng nhóm (Leader) của chuyến mới được thực hiện thao tác này.');
  return r;
};

// ---------- Quyết toán đã gửi (nhớ theo trình duyệt) ----------

interface SentSettlement {
  version: number;
  finalAmount: number;
  at: number;
}
const SENT_KEY = 'moveflow.fieldSettlementSent';
const readSent = (): Record<string, SentSettlement> => {
  try {
    return JSON.parse(localStorage.getItem(SENT_KEY) ?? '{}') as Record<string, SentSettlement>;
  } catch {
    return {};
  }
};
const writeSent = (v: Record<string, SentSettlement>) => {
  try {
    localStorage.setItem(SENT_KEY, JSON.stringify(v));
  } catch {
    /* bỏ qua: trình duyệt chặn lưu trữ */
  }
};

/**
 * Số vật tư Leader khai đã dùng lúc gửi quyết toán (theo dòng phiếu), để điền sẵn khi khai trả kho sau bàn giao:
 * số tính tiền khách và số trả kho phải khớp nhau. Nhớ theo trình duyệt, xóa khi phiếu đã khai trả.
 */
const USAGE_KEY = 'moveflow.fieldMaterialUsage';
const readUsage = (): Record<string, MaterialQuantities> => {
  try {
    return JSON.parse(localStorage.getItem(USAGE_KEY) ?? '{}') as Record<string, MaterialQuantities>;
  } catch {
    return {};
  }
};
const writeUsage = (v: Record<string, MaterialQuantities>) => {
  try {
    localStorage.setItem(USAGE_KEY, JSON.stringify(v));
  } catch {
    /* bỏ qua: trình duyệt chặn lưu trữ */
  }
};
export const declaredUsageOf = (orderId: string): MaterialQuantities => {
  const r = liveFieldOf(orderId);
  return r ? (readUsage()[String(r.scheduleId)] ?? {}) : {};
};

// ---------- Chuyến backend → lệnh việc giao diện cũ ----------

const ms = (iso: string | null | undefined) => (iso ? new Date(iso).getTime() : Date.now());
const staffKey = (userId: number) => `u${userId}`;
const vehicleKey = (id: number) => `v${id}`;

const STATUS: Partial<Record<BookingStatus, OrderStatus>> = {
  QUOTED_PENDING_SCHEDULE: 'QUOTED_PENDING_SCHEDULE',
  ASSIGNED: 'ASSIGNED',
  IN_TRANSIT: 'IN_TRANSIT',
  PENDING_PAYMENT_OR_CLAIM: 'PENDING_PAYMENT_OR_CLAIM',
  COMPLETED: 'COMPLETED',
  CANCELLED: 'CANCELLED_EXPIRED',
  EXPIRED: 'CANCELLED_EXPIRED',
};

interface JobSources {
  d: FieldSchedule;
  /** Sự cố xe Điều phối chưa xử lý xong. */
  incident: VehicleIncident | null;
  slip: MaterialSlipDetail | null;
  wait: WaitStatus | null;
  items: FieldItem[];
}

const toJob = ({ d, incident, slip, wait, items }: JobSources, sent: Record<string, SentSettlement>): Order => {
  const route = d.route;
  const staff = (d.staff ?? []).filter((s) => s.status === 'ASSIGNED');
  const vehicles = (d.vehicles ?? []).filter((v) => v.status === 'ASSIGNED');
  const crew: CrewAssignment[] = staff.map((s) => ({
    staffId: staffKey(s.userId),
    role: s.role,
    vehicleId: s.vehicleId != null ? vehicleKey(s.vehicleId) : null,
  }));
  const leader = staff.find((s) => s.leader) ?? null;
  const myVehicle = vehicles.find((v) => v.licensePlate === d.myLicensePlate) ?? vehicles[0] ?? null;
  const serviceMode = d.serviceMode;
  const settlementSent = d.fieldStage === 'ARRIVED' ? (sent[String(d.id)] ?? null) : null;
  let status: OrderStatus = STATUS[d.bookingStatus] ?? 'ASSIGNED';
  if (wait?.running) status = 'PAUSED_WAITING_CUSTOMER';

  fieldRefs.set(d.bookingCode, {
    scheduleId: d.id,
    bookingId: d.bookingId,
    leader: d.iAmLeader,
    serviceMode,
    slipId: slip?.id ?? null,
    slipStatus: slip?.status ?? null,
    wait,
    items,
    revisions: d.revisions ?? [],
    kmPrice: kmPriceOf(myVehicle?.vehicleTypeId, Number(route?.estimatedDistanceKm ?? 0)),
    actualStartAt: d.actualStartAt ?? null,
    settlementSent,
  });

  return {
    id: d.bookingCode,
    customerName: d.contactName ?? '',
    phone: d.contactPhone ?? '',
    fromAddress: route?.pickupAddress ?? '',
    toAddress: route?.dropoffAddress ?? '',
    houseType: route?.pickupHouseType ?? 'GROUND_FLOOR',
    scheduledDate: d.scheduledStartAt.slice(0, 10),
    timeSlot: d.scheduledStartAt.slice(11, 16),
    status,
    customerPhotos: [],
    items: items.map((i) => ({ id: `si${i.id}`, name: i.itemName, quantity: i.quantity, volumeM3: null, fragile: !!i.isFragile })),
    requestedServices: [],
    referenceQuote: null,
    surveyAssignment: null,
    surveyReport: null,
    estimatedHours: null,
    vehicleIncident: incident ? { kind: incident.kind, note: incident.description ?? '', reportedAt: ms(incident.reportedAt) } : null,
    negotiation: null,
    surveyMethod: null,
    // Leader không đọc được báo giá; phát sinh là version báo giá mới phía khách xác nhận.
    quoteItems: [],
    discountPercent: 0,
    surcharges: [],
    surveyRecord: null,
    depositRequired: 0,
    depositPaid: 0,
    balancePaid: 0,
    materials: slip ? toMaterialSlip(slip) : emptyMaterialSlip(),
    usesMaterials: d.materialsRequired,
    finalRevenue: null,
    flags: {
      isVehicleIncident: incident !== null,
      waitingMinutes: wait ? wait.waitingMinutes + (wait.running ? wait.runningMinutes : 0) : 0,
      hoursUntilDeparture: Math.round((ms(d.scheduledStartAt) - Date.now()) / 360_000) / 10,
    },
    fieldStage: d.fieldStage,
    vehicleId: myVehicle ? vehicleKey(myVehicle.vehicleId) : null,
    vehicleIds: vehicles.map((v) => vehicleKey(v.vehicleId)),
    crewIds: crew.map((c) => c.staffId),
    crew,
    leaderId: leader ? staffKey(leader.userId) : null,
    auditLog: (d.logs ?? []).map((l, i) => ({
      id: `fl${d.id}-${i}`,
      timestamp: ms(l.at),
      actor: l.actorUserId != null ? (staff.find((s) => s.userId === l.actorUserId)?.fullName ?? 'Nhân viên') : 'Hệ thống',
      actorRole: 'STAFF',
      action: tripLogTitle(l.tag),
      detail: l.content ?? '',
    })),
    autoCancelDeadline: null,
    depositReservedUntil: null,
    createdAt: ms(d.scheduledStartAt),
    bookingDetails: {
      from: { province: route?.pickupProvince ?? '', ward: route?.pickupWard ?? '', street: route?.pickupStreet ?? '', propertyType: '', floor: '', note: route?.pickupNote ?? '' },
      to: { province: route?.dropoffProvince ?? '', ward: route?.dropoffWard ?? '', street: route?.dropoffStreet ?? '', propertyType: '', floor: '', note: route?.dropoffNote ?? '' },
      serviceMode,
      surveyPreference: null,
      laborCount: 0,
      surveyDate: '',
      surveyContactSlot: '',
      flexibleTime: false,
      scheduleNote: '',
      email: '',
      customerNote: '',
    },
    surveyMediaSubmittedAt: null,
  };
};

/** 404 / 403 (chưa có phiếu, không phải Leader) → null; lỗi khác vẫn báo. */
const optional = <T>(p: Promise<T>): Promise<T | null> =>
  p.catch((e: unknown) => {
    if (e instanceof ApiError && (e.status === 404 || e.status === 403)) return null;
    throw e;
  });

export interface FieldJobsSnapshot {
  orders: Order[];
  vehicles: Vehicle[];
  staff: StaffMember[];
}

/** Lệnh việc vận chuyển của nhân viên đang đăng nhập (mọi chuyến được phân, kể cả đã bàn giao). */
export const loadFieldJobs = async (): Promise<FieldJobsSnapshot> => {
  const [list, groups, table] = await Promise.all([
    fieldApi.mySchedules(),
    catalogApi.services().catch(() => []),
    landingPriceApi.table().catch(() => priceTable),
  ]);
  priceTable = table;
  if (groups.length) {
    serviceGroups = groups;
    services = groups.flatMap((g) => g.services);
  }
  const loaded = await Promise.all(
    list.map(async (s): Promise<JobSources> => {
      const d = await fieldApi.schedule(s.id);
      const running = ['ASSIGNED', 'IN_TRANSIT'].includes(d.bookingStatus);
      const incidents = running ? ((await optional(fieldApi.incidents(d.id))) ?? []) : [];
      const incident = incidents.find((i) => i.status === 'REPORTED') ?? null;
      if (!d.iAmLeader) return { d, incident, slip: null, wait: null, items: [] };
      const [slip, wait, items] = await Promise.all([
        // Chỉ thuê xe: không có phiếu vật tư và danh sách đồ khảo sát (gọi sẽ báo lỗi)
        d.serviceMode === 'TRUCK_ONLY' ? null : optional(fieldApi.materialSlip(d.id)),
        optional(fieldApi.wait(d.id)),
        d.serviceMode === 'TRUCK_ONLY' ? null : optional(fieldApi.items(d.id)),
      ]);
      return { d, incident, slip, wait, items: items ?? [] };
    }),
  );

  // Quyết toán đã sang HANDED_OVER thì bỏ dấu "đã gửi".
  const sent = readSent();
  for (const { d } of loaded) if (d.fieldStage !== 'ARRIVED') delete sent[String(d.id)];
  writeSent(sent);
  const usage = readUsage();
  for (const { d, slip } of loaded) if (slip?.status !== 'RECEIVED') delete usage[String(d.id)];
  writeUsage(usage);

  fieldRefs.clear();
  const orders = loaded.map((x) => toJob(x, sent));
  const vehicles = new Map<string, Vehicle>();
  const staff = new Map<string, StaffMember>();
  for (const { d } of loaded) {
    for (const v of d.vehicles ?? []) {
      vehicles.set(vehicleKey(v.vehicleId), {
        id: vehicleKey(v.vehicleId),
        plateNumber: v.licensePlate,
        capacityTons: Number(v.capacityTons),
        status: 'BUSY',
        currentShiftTime: null,
        busyOrderId: d.bookingCode,
      });
    }
    for (const s of d.staff ?? []) {
      staff.set(staffKey(s.userId), {
        id: staffKey(s.userId),
        code: s.staffCode,
        name: s.fullName,
        phone: s.phoneNumber ?? '',
        userId: staffKey(s.userId),
        skills: ['DRIVE', 'LOAD'],
        license: null,
        status: 'ACTIVE',
      });
    }
  }
  return { orders, vehicles: [...vehicles.values()], staff: [...staff.values()] };
};

// ---------- Thao tác hiện trường → API ----------

const sameName = (a: string, b: string) => a.normalize('NFC').trim().toLowerCase() === b.normalize('NFC').trim().toLowerCase();
const findService = (name: string) => services.find((s) => sameName(s.name, name));

const fileOf = async (url: string, name: string) => {
  const blob = await (await fetch(url)).blob();
  return new File([blob], name || 'anh-hien-truong.jpg', { type: blob.type || 'image/jpeg' });
};

/** Bản phát sinh chỉ lập được trước khi đội bắt đầu làm. */
const REVISION_STAGES = ['NOT_STARTED', 'MATERIALS_PICKED'];
export const canReportRevision = (order: Order): boolean => REVISION_STAGES.includes(order.fieldStage);

/** Còn bản phát sinh chờ khách phản hồi thì chưa được bắt đầu làm. */
export const hasPendingRevision = (orderId: string): boolean => !!liveFieldOf(orderId)?.revisions.some((r) => r.status === 'SENT');

/** Món chưa ghi tình trạng lúc bốc (đơn trọn gói). */
export const missingPickup = (orderId: string): FieldItem[] => (liveFieldOf(orderId)?.items ?? []).filter((i) => !(i.pickupCondition ?? '').trim());

export const FIELD_ACTIONS: Partial<Record<AppAction['type'], (a: never, orders: Order[]) => Promise<string>>> = {
  ADVANCE_FIELD_STAGE: async (a: Extract<AppAction, { type: 'ADVANCE_FIELD_STAGE' }>) => {
    const r = leaderOf(a.orderId);
    if (a.stage === 'MATERIALS_PICKED') {
      throw new Error(
        r.slipId
          ? 'Kiểm từng dòng trên phiếu vật tư rồi bấm "Nhận vật tư tại kho" để xác nhận.'
          : 'Kho chưa lập phiếu vật tư cho chuyến này. Báo Admin lập phiếu trước khi nhận vật tư.',
      );
    }
    // HANDED_OVER do khách xác nhận quyết toán; Leader gửi quyết toán khi đã tới nơi.
    if (a.stage === 'HANDED_OVER') return sendSettlement(a.orderId);
    await fieldApi.advance(r.scheduleId, a.stage);
    return `Đã cập nhật: ${FIELD_STAGE_LABEL[a.stage]}.`;
  },

  /** Nhận vật tư: lấy phiếu của chuyến rồi nhận (PREPARED → RECEIVED, chuyến sang MATERIALS_PICKED). */
  CONFIRM_MATERIALS_RECEIVED: async (a: Extract<AppAction, { type: 'CONFIRM_MATERIALS_RECEIVED' }>) => {
    const r = leaderOf(a.orderId);
    const slip = await fieldApi.materialSlip(r.scheduleId);
    if (slip.status !== 'PREPARED') throw new Error('Phiếu vật tư không còn ở trạng thái chờ nhận.');
    const short = slip.lines.filter((l) => (a.received[`ml${l.id}`] ?? l.issued) < l.issued);
    if (short.length > 0) {
      throw new Error(
        `Hệ thống chưa ghi được nhận thiếu (${short.map((l) => l.itemName).join(', ')}). Báo Admin sửa phiếu theo số thực có rồi nhận lại.`,
      );
    }
    await fieldApi.receiveSlip(slip.id);
    return 'Đã nhận đủ vật tư theo phiếu. Chuyến chuyển sang "Đã nhận vật tư".';
  },

  /** Leader khai số mang về kho: vật tư tiêu hao trả = nhận − đã dùng, dụng cụ trả đủ. RECEIVED → RETURN_PENDING. */
  REPORT_MATERIAL_USAGE: async (a: Extract<AppAction, { type: 'REPORT_MATERIAL_USAGE' }>, orders) => {
    const r = leaderOf(a.orderId);
    const o = orders.find((x) => x.id === a.orderId);
    if (!o || !r.slipId) throw new Error('Chuyến không có phiếu vật tư.');
    const lines = o.materials.lines.map((l) => {
      const got = l.received ?? l.issued;
      return { lineId: Number(l.id.replace(/^[a-z]+/, '')), returned: l.kind === 'TOOL' ? got : Math.max(0, got - (a.used[l.id] ?? 0)) };
    });
    await fieldApi.returnSlip(r.slipId, lines);
    return 'Đã khai số vật tư mang về. Mang vật tư dư & dụng cụ về kho để Admin kiểm nhận.';
  },

  /** Báo sự cố xe đang chạy; Điều phối thấy ở mục Sự cố để đổi xe / tài xế. */
  REPORT_VEHICLE_INCIDENT: async (a: Extract<AppAction, { type: 'REPORT_VEHICLE_INCIDENT' }>, orders) => {
    const r = refOf(a.orderId);
    const vehicleId = orders.find((x) => x.id === a.orderId)?.vehicleId;
    if (!vehicleId) throw new Error('Chuyến chưa có xe để báo sự cố.');
    await fieldApi.reportIncident(r.scheduleId, { vehicleId: Number(vehicleId.replace(/^[a-z]+/, '')), kind: a.kind, description: a.note.trim() });
    return 'Đã báo sự cố xe tới Trung tâm điều phối.';
  },

  START_WAIT_TIMER: async (a: Extract<AppAction, { type: 'START_WAIT_TIMER' }>) => {
    const r = leaderOf(a.orderId);
    const w = await fieldApi.startWait(r.scheduleId);
    return `Đã bật đồng hồ chờ khách. ${w.freeMinutes} phút đầu (tính trên tổng các lần chờ) miễn phí.`;
  },
  STOP_WAIT_TIMER: async (a: Extract<AppAction, { type: 'STOP_WAIT_TIMER' }>) => {
    const r = leaderOf(a.orderId);
    const w = await fieldApi.stopWait(r.scheduleId);
    return `Đã dừng chờ: tổng ${w.waitingMinutes} phút, phí chờ ${formatVND(Number(w.waitFee))}.`;
  },

  /**
   * Báo sai lệch = lập bản phát sinh: một version báo giá mới SENT gửi thẳng khách chấp nhận.
   * Dòng có trong bảng giá → extras / materials; còn lại → khoản ngoài bảng giá (kèm mô tả).
   * Dịch vụ hệ thống (có code, VD nhân công cho đồ phát sinh) backend không nhận làm dịch vụ thêm (3020): gửi thành
   * khoản ngoài bảng giá theo đơn giá bảng giá, kèm lý do.
   * "Đồ đạc nhiều hơn khai báo" thêm món vào danh sách đồ, tình trạng lúc bốc lấy từ mô tả.
   */
  STAFF_PROPOSE_SURCHARGE: async (a: Extract<AppAction, { type: 'STAFF_PROPOSE_SURCHARGE' }>, orders) => {
    const r = leaderOf(a.orderId);
    const o = orders.find((x) => x.id === a.orderId);
    if (!o || !REVISION_STAGES.includes(o.fieldStage)) {
      throw new Error('Chỉ lập phát sinh trước khi bắt đầu làm (chưa bắt đầu / đã nhận vật tư). Sau đó điều chỉnh khi gửi quyết toán.');
    }
    const lines = a.report.lines;
    if (lines.length === 0) throw new Error('Thêm ít nhất 1 dòng sai lệch.');

    const extras: RevisionServiceLine[] = [];
    const materials: RevisionServiceLine[] = [];
    const offCatalog: RevisionOffCatalogLine[] = [];
    const newItems: NonNullable<CreateRevisionBody['newItems']> = [];
    for (const d of lines) {
      const meta = SURCHARGE_TYPE_META[d.type];
      const why = [d.surveyed && `Khảo sát: ${d.surveyed}`, `Thực tế: ${d.actual}`, d.description].filter(Boolean).join('. ').slice(0, 1000);
      const catalogName = meta.mode === 'CATALOG' ? d.name.slice(meta.label.length + 2) : d.name;
      const svc = findService(catalogName);
      if (svc && !svc.code) {
        (d.type === 'PACKING_MATERIAL' ? materials : extras).push({ serviceId: svc.id, quantity: d.quantity, note: why });
      } else {
        const unitPrice = svc ? Number(svc.basePrice) : d.unitPrice;
        if (unitPrice <= 0) throw new Error(`"${d.name}": chưa có đơn giá.`);
        offCatalog.push({
          name: d.name.slice(0, 255),
          category: d.type === 'PACKING_MATERIAL' ? 'MATERIAL' : meta.mode === 'CATALOG' ? 'SERVICE' : 'SURCHARGE',
          unit: d.unit || meta.unit || 'gói',
          quantity: d.quantity,
          unitPrice,
          note: why,
        });
      }
      if (d.type === 'EXTRA_ITEMS') {
        newItems.push({ itemName: d.actual.trim().slice(0, 255), quantity: d.quantity, pickupCondition: d.description.trim().slice(0, 1000) });
      }
    }

    // Ảnh bằng chứng lưu trước (stage PICKUP), để bản phát sinh có căn cứ ngay khi khách xem.
    for (const d of lines) {
      for (const ph of d.photos) {
        await fieldApi.uploadPhoto(r.scheduleId, await fileOf(ph.url, ph.name), {
          stage: 'PICKUP',
          category: d.type === 'EXTRA_ITEMS' ? 'BIG' : 'OTHER',
          subject: d.name,
        });
      }
    }

    const note = (a.report.note.trim() || lines.map((d) => `${d.name}: ${d.actual}`).join('; ')).slice(0, 1000);
    const q = await fieldApi.createRevision(r.scheduleId, {
      note,
      newItems: newItems.length ? newItems : undefined,
      materials: materials.length ? materials : undefined,
      extras: extras.length ? extras : undefined,
      offCatalog: offCatalog.length ? offCatalog : undefined,
    });
    return `Đã gửi bản phát sinh (báo giá v${q.version}, tổng ${formatVND(Number(q.finalAmount))}) cho khách. Chờ khách chấp nhận trước khi bắt đầu làm.`;
  },

  STAFF_CANCEL_SURCHARGE: async () => {
    throw new Error('Bản phát sinh đã gửi thẳng cho khách, không rút được. Nếu sai, lập bản phát sinh mới hoặc báo Điều phối.');
  },
};

/**
 * Gửi quyết toán (khi đã tới nơi): giờ làm thực tế, vật tư / dịch vụ / khoản ngoài bảng giá phát sinh lúc làm.
 * Body rỗng = giữ số đang hiệu lực. Tiền đổi → báo giá version mới chờ khách xác nhận.
 */
export const sendSettlement = async (orderId: string, body?: SettlementBody, used?: MaterialQuantities): Promise<string> => {
  const r = leaderOf(orderId);
  const q = await fieldApi.sendSettlement(r.scheduleId, body);
  const sent = readSent();
  sent[String(r.scheduleId)] = { version: q.version, finalAmount: Number(q.finalAmount), at: Date.now() };
  writeSent(sent);
  if (used) writeUsage({ ...readUsage(), [String(r.scheduleId)]: used });
  return `Đã gửi quyết toán (báo giá v${q.version}, ${formatVND(Number(q.finalAmount))}) cho khách xác nhận. Chuyến chuyển "Đã bàn giao" khi khách xác nhận.`;
};

/** Ghi tình trạng và ảnh lúc bốc của từng món (căn cứ đối chiếu khi khách khiếu nại). */
export const recordPickup = async (orderId: string, conditions: Record<number, string>, photos: Record<number, EvidencePhoto[]>): Promise<void> => {
  const r = leaderOf(orderId);
  for (const [itemId, condition] of Object.entries(conditions)) {
    await fieldApi.recordCondition(r.scheduleId, Number(itemId), 'PICKUP', condition);
  }
  for (const item of r.items) {
    for (const ph of photos[item.id] ?? []) {
      await fieldApi.uploadPhoto(r.scheduleId, await fileOf(ph.url, ph.name), { stage: 'PICKUP', category: 'BIG', subject: item.itemName, surveyItemId: item.id });
    }
  }
};

/** Ghi tình trạng sau khi giao cho từng món và ảnh lúc giao (trước khi gửi quyết toán). */
export const recordDropoff = async (orderId: string, conditions: Record<number, string>, photos: File[]): Promise<void> => {
  const r = leaderOf(orderId);
  for (const [itemId, condition] of Object.entries(conditions)) {
    await fieldApi.recordCondition(r.scheduleId, Number(itemId), 'DROPOFF', condition);
  }
  for (const f of photos) await fieldApi.uploadPhoto(r.scheduleId, f, { stage: 'DROPOFF', category: 'OTHER', subject: 'Ảnh lúc giao' });
};
