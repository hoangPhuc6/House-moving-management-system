/**
 * Cầu nối API cho kho & phiếu vật tư (F-04, phía Admin):
 * - Nạp phiếu vật tư thật của từng đơn thành MaterialSlip của giao diện cũ (đơn chờ lập phiếu = phiếu nháp theo gợi ý báo giá).
 * - Thao tác phiếu (lập / sửa / xuất thêm / kiểm nhận trả) và kho (thêm / sửa / ngừng hàng, nhập, hủy, kiểm kê) gọi API thật rồi nạp lại.
 * Tồn kho do backend trừ / cộng; giao diện không tự sửa tồn khi đang dùng dữ liệu thật.
 */
import {
  adminMaterialApi,
  inventoryApi,
  materialSlipApi,
  type InventoryTransaction,
  type Material,
  type MaterialSlipApiStatus,
  type MaterialSlipDetail,
  type MaterialSlipLineInput,
  type MaterialSlipSuggestion,
} from '@/features/admin/services/inventoryApi';
import type { PageResponse } from '@/services/httpClient';
import { emptyMaterialSlip, withAddedLines } from '@/services/materials';
import type { AppAction, CatalogAction, InventoryItem, InventoryTxn, MaterialLine, MaterialSlip, MaterialSlipStatus, Order } from '@/types';

// ---------- Khóa chuỗi (giao diện) ↔ id số (backend) ----------

export const itemKey = (id: number) => `inv${id}`;
const lineKey = (id: number) => `ml${id}`;
const numOf = (key: string) => Number(key.replace(/^[a-z]+/, ''));
const ms = (iso: string | null | undefined) => (iso ? new Date(iso).getTime() : null);

/** Phiếu thật của đơn (theo mã đơn); không có = đơn chưa lập phiếu. */
interface SlipRef {
  bookingId: number;
  slipId: number | null;
  status: MaterialSlipApiStatus | null;
}
const slipRefs = new Map<string, SlipRef>();

const pageAll = async <T>(fetch: (page: number) => Promise<PageResponse<T>>, max = 10): Promise<T[]> => {
  const out: T[] = [];
  for (let p = 0; p < max; p += 1) {
    const res = await fetch(p);
    out.push(...res.items);
    if (res.last || res.items.length === 0) break;
  }
  return out;
};
const safe = <T>(p: Promise<T>, fallback: T): Promise<T> => p.catch(() => fallback);

// ---------- Phiếu backend → phiếu giao diện ----------

const STATUS: Record<Exclude<MaterialSlipApiStatus, 'CANCELLED'>, MaterialSlipStatus> = {
  // Backend trừ tồn ngay khi lập phiếu = "đã xuất, chờ đội nhận".
  PREPARED: 'ISSUED',
  RECEIVED: 'RECEIVED',
  RETURN_PENDING: 'USAGE_REPORTED',
  RETURNED: 'RETURNED',
};

/**
 * Backend không ghi số nhận từng dòng (Leader nhận đúng số đã xuất) và không tách "đã dùng" khỏi "đã trả":
 * - đã nhận = đã xuất khi phiếu từ RECEIVED trở đi;
 * - vật tư tiêu hao: đã dùng = shortfall (xuất − trả); dụng cụ: shortfall là hư / mất;
 * - lúc RETURN_PENDING, "đã trả" là số Leader khai để Admin đối chiếu khi kiểm nhận.
 */
export const toMaterialSlip = (d: MaterialSlipDetail): MaterialSlip => {
  if (d.status === 'CANCELLED') return emptyMaterialSlip();
  const status = STATUS[d.status];
  const held = d.status !== 'PREPARED';
  const declared = d.status === 'RETURN_PENDING' || d.status === 'RETURNED';
  const lines: MaterialLine[] = d.lines.map((l) => {
    const shortfall = l.shortfall ?? (l.returned != null ? l.issued - l.returned : 0);
    return {
      id: lineKey(l.id),
      inventoryItemId: itemKey(l.inventoryItemId),
      serviceId: l.serviceId,
      name: l.itemName,
      unit: l.unit,
      kind: l.kind,
      planned: l.issued,
      issued: l.issued,
      received: held ? l.issued : null,
      used: declared ? (l.kind === 'CONSUMABLE' ? shortfall : 0) : null,
      returned: declared ? l.returned : null,
      lost: d.status === 'RETURNED' && l.kind === 'TOOL' ? Math.max(0, shortfall) : 0,
    };
  });
  return {
    status,
    lines,
    issuedAt: ms(d.createdAt),
    receivedAt: ms(d.receivedAt),
    usageReportedAt: null,
    returnedAt: ms(d.returnedAt),
    receiveNote: '',
    resolutionNote: d.note ?? '',
  };
};

/** Đơn chờ lập phiếu: phiếu nháp theo gợi ý từ báo giá đã chấp nhận (dụng cụ Admin tự thêm). */
const draftOf = (s: MaterialSlipSuggestion): MaterialSlip => ({
  ...emptyMaterialSlip(),
  status: 'DRAFT',
  lines: s.lines.map((l) => ({
    id: `sg${l.inventoryItemId}`,
    inventoryItemId: itemKey(l.inventoryItemId),
    name: l.itemName,
    unit: l.unit,
    kind: l.kind,
    planned: l.quantity,
    issued: 0,
    received: null,
    used: null,
    returned: null,
    lost: 0,
  })),
});

/**
 * Phiếu vật tư của mọi đơn (theo bookingId): phiếu đã lập + phiếu nháp của đơn chờ lập.
 * Điều phối cũng xem được; lỗi quyền / mạng thì trả rỗng để các khu khác vẫn chạy.
 */
export const loadMaterialSlips = async (codeOf: (bookingId: number) => string | undefined): Promise<Map<number, MaterialSlip>> => {
  const [summaries, pending] = await Promise.all([
    safe(pageAll((page) => materialSlipApi.list({ page, size: 100 })), []),
    safe(pageAll((page) => materialSlipApi.pendingBookings(page, 100)), []),
  ]);
  const live = summaries.filter((s) => s.status !== 'CANCELLED');
  const [details, suggestions] = await Promise.all([
    Promise.all(live.map((s) => safe(materialSlipApi.get(s.id), null))),
    Promise.all(pending.map((p) => safe(materialSlipApi.suggestion(p.bookingId), null))),
  ]);

  slipRefs.clear();
  const out = new Map<number, MaterialSlip>();
  for (const p of pending) {
    const code = codeOf(p.bookingId) ?? p.bookingCode;
    slipRefs.set(code, { bookingId: p.bookingId, slipId: null, status: null });
  }
  // Báo giá không có vật tư lấy từ kho: không có phiếu để lập, đội xe bắt đầu làm luôn
  for (const s of suggestions) if (s?.lines.length) out.set(s.bookingId, draftOf(s));
  for (const d of details) {
    if (!d) continue;
    slipRefs.set(codeOf(d.bookingId) ?? d.bookingCode, { bookingId: d.bookingId, slipId: d.id, status: d.status });
    out.set(d.bookingId, toMaterialSlip(d));
  }
  return out;
};

// ---------- Thao tác phiếu vật tư (Admin) ----------

const slipRefOf = (orderId: string): SlipRef => {
  const r = slipRefs.get(orderId);
  if (!r) throw new Error(`Đơn ${orderId} không có trong danh sách chờ lập phiếu vật tư (chỉ đơn trọn gói đã cọc / đã xếp đội).`);
  return r;
};

const linesOf = (slip: MaterialSlip, qty: Record<string, number>): MaterialSlipLineInput[] =>
  slip.lines
    .map((l) => ({ inventoryItemId: numOf(l.inventoryItemId), quantity: qty[l.id] ?? 0 }))
    .filter((l) => l.inventoryItemId > 0 && l.quantity > 0);

export const MATERIAL_ACTIONS: Partial<Record<AppAction['type'], (a: never, orders: Order[]) => Promise<string>>> = {
  /** Phiếu nháp → lập phiếu PREPARED; phiếu PREPARED → sửa dòng; phiếu Leader đang giữ → xuất thêm. */
  ISSUE_MATERIALS: async (a: Extract<AppAction, { type: 'ISSUE_MATERIALS' }>, orders) => {
    const o = orders.find((x) => x.id === a.orderId);
    if (!o) throw new Error(`Không tìm thấy đơn ${a.orderId}.`);
    const r = slipRefOf(a.orderId);
    const lines = linesOf(withAddedLines(o.materials, a.addedLines), a.issued);
    if (lines.length === 0) throw new Error('Phiếu phải có ít nhất một dòng số lượng lớn hơn 0.');
    if (r.slipId == null) {
      await materialSlipApi.create(r.bookingId, lines);
      return `${a.orderId}: đã lập phiếu vật tư và trừ tồn, chờ Leader nhận.`;
    }
    if (r.status === 'PREPARED') {
      await materialSlipApi.replaceLines(r.slipId, lines);
      return `${a.orderId}: đã sửa phiếu vật tư, tồn kho đã cập nhật theo phần chênh.`;
    }
    if (r.status === 'RECEIVED' || r.status === 'RETURN_PENDING') {
      await materialSlipApi.issueAdditional(r.slipId, lines);
      return `${a.orderId}: đã xuất thêm vật tư cho đội.`;
    }
    throw new Error(`Phiếu vật tư của ${a.orderId} đã kiểm nhận, không xuất / sửa được nữa.`);
  },
  /** Admin kiểm nhận hàng trả: RETURN_PENDING → RETURNED (số đếm lại từng dòng, biên bản khi chênh). */
  RETURN_MATERIALS: async (a: Extract<AppAction, { type: 'RETURN_MATERIALS' }>, orders) => {
    const o = orders.find((x) => x.id === a.orderId);
    const r = slipRefOf(a.orderId);
    if (!o || r.slipId == null) throw new Error(`Đơn ${a.orderId} chưa có phiếu vật tư.`);
    // Đơn hủy lúc đội đang giữ hàng: Admin thu hồi thẳng, không chờ Leader khai.
    const recall = r.status === 'RECEIVED' && o.status === 'CANCELLED_EXPIRED';
    if (r.status !== 'RETURN_PENDING' && !recall) {
      throw new Error(
        r.status === 'RETURNED'
          ? `Phiếu vật tư của ${a.orderId} đã kiểm nhận.`
          : `Leader chưa khai số trả cho phiếu của ${a.orderId}; chỉ kiểm nhận được khi phiếu ở trạng thái chờ kiểm nhận.`,
      );
    }
    const lines = o.materials.lines.map((l) => ({ lineId: numOf(l.id), returned: a.returned[l.id] ?? 0 }));
    await materialSlipApi.confirmReturn(r.slipId, lines, a.note);
    return `${a.orderId}: đã kiểm nhận hàng trả, phiếu vật tư đã quyết toán. Đơn tự hoàn tất khi khách đã thanh toán đủ.`;
  },
  /** Backend tự hoàn tất đơn khi thu đủ và phiếu RETURNED; Admin không đóng tay. */
  CLOSE_ORDER: async () => {
    throw new Error('Hệ thống tự hoàn tất đơn khi khách đã thanh toán đủ (FINAL thành công) và phiếu vật tư đã kiểm nhận. Không cần đóng hồ sơ tay.');
  },
};

// ---------- Kho (Admin) ----------

const toItem = (m: Material): InventoryItem => ({
  id: itemKey(m.id),
  name: m.name,
  unit: m.unit,
  kind: m.kind,
  stock: m.stock,
  minStock: m.minStock,
  serviceId: m.serviceId,
  serviceName: m.serviceName,
  active: m.isActive,
});

const toTxn = (t: InventoryTransaction): InventoryTxn => ({
  id: `tx${t.id}`,
  itemId: itemKey(t.itemId),
  type: t.txnType,
  quantity: t.txnType === 'ADJUST' ? t.stockAfter : Math.abs(t.delta),
  delta: t.delta,
  orderId: t.bookingCode,
  by: t.createdBy ?? '',
  note: t.note ?? '',
  at: ms(t.createdAt) ?? Date.now(),
});

export interface InventorySnapshot {
  inventory: InventoryItem[];
  txns: InventoryTxn[];
  /** Hàng dưới mức tối thiểu theo backend (stock < minStock). */
  lowIds: Set<string>;
}

export const loadInventory = async (): Promise<InventorySnapshot> => {
  const [materials, txns, low] = await Promise.all([
    pageAll((page) => inventoryApi.materials({ page, size: 100 })),
    // Tab Lịch sử tự tải theo trang (InventoryHistory); ở đây chỉ cần vài giao dịch mới nhất để biết kho vừa đổi.
    inventoryApi.transactions({ page: 0, size: 20 }).then((r) => r.items),
    inventoryApi.lowStock(),
  ]);
  return {
    inventory: materials.map(toItem),
    txns: txns.map(toTxn),
    lowIds: new Set(low.map((m) => itemKey(m.id))),
  };
};

export const INVENTORY_ACTIONS: Partial<Record<CatalogAction['type'], (a: never) => Promise<string>>> = {
  ADD_INVENTORY_ITEM: async (a: Extract<CatalogAction, { type: 'ADD_INVENTORY_ITEM' }>) => {
    const { item } = a;
    if (item.kind === 'CONSUMABLE' && !a.serviceId) {
      throw new Error('Vật tư tiêu hao phải gắn với một dịch vụ đóng gói (PACKING) trong bảng giá để lấy giá bán.');
    }
    const created = await adminMaterialApi.create({
      name: item.name,
      unit: item.unit,
      kind: item.kind,
      serviceId: item.kind === 'CONSUMABLE' ? a.serviceId : undefined,
      minStock: item.minStock,
    });
    if (item.stock > 0) {
      try {
        await inventoryApi.importStock([{ inventoryItemId: created.id, quantity: item.stock }], 'Tồn ban đầu khi thêm hàng kho');
      } catch (e) {
        throw new Error(`Đã thêm "${created.name}" nhưng chưa nhập được tồn ban đầu: ${e instanceof Error ? e.message : String(e)}`);
      }
    }
    return `Đã thêm "${created.name}" vào kho.`;
  },
  UPDATE_INVENTORY_ITEM: async (a: Extract<CatalogAction, { type: 'UPDATE_INVENTORY_ITEM' }>) => {
    const saved = await adminMaterialApi.update(numOf(a.id), { name: a.name, unit: a.unit, minStock: a.minStock, serviceId: a.serviceId });
    return `Đã lưu "${saved.name}".`;
  },
  SET_INVENTORY_ACTIVE: async (a: Extract<CatalogAction, { type: 'SET_INVENTORY_ACTIVE' }>) => {
    const saved = await adminMaterialApi.setActive(numOf(a.id), a.active);
    return a.active ? `Đã dùng lại "${saved.name}".` : `Đã ngừng dùng "${saved.name}", tồn kho giữ nguyên.`;
  },
  INVENTORY_TXN: async (a: Extract<CatalogAction, { type: 'INVENTORY_TXN' }>) => {
    const id = numOf(a.itemId);
    switch (a.txnType) {
      case 'IN':
        await inventoryApi.importStock([{ inventoryItemId: id, quantity: a.quantity }], a.note);
        return 'Đã nhập kho.';
      case 'OUT':
        if (!a.note.trim()) throw new Error('Xuất hủy hàng hư phải ghi lý do.');
        await inventoryApi.damage(id, a.quantity, a.note);
        return 'Đã xuất hủy hàng hư.';
      case 'ADJUST':
        if (!a.note.trim()) throw new Error('Kiểm kê phải ghi lý do điều chỉnh.');
        await inventoryApi.adjust(id, a.quantity, a.note);
        return 'Đã điều chỉnh tồn theo kiểm kê.';
      case 'RETURN':
        throw new Error('Hệ thống chưa có API hoàn kho ngoài phiếu vật tư. Hàng trả theo đơn kiểm nhận ở tab "Phiếu vật tư theo đơn"; hàng mua thêm dùng "Nhập kho".');
    }
  },
};
