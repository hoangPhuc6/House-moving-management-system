import { http, type PageResponse } from '@/services/httpClient';
import type { BookingStatus } from '@/features/customer/services/types';

/**
 * Kho và phiếu vật tư (F-04): danh mục hàng kho (Admin), tồn & giao dịch, phiếu vật tư theo đơn.
 * Tên trường lấy theo DTO backend modules/inventory/dto.
 */

export type InventoryItemKind = 'CONSUMABLE' | 'TOOL';
export type InventoryTxnKind = 'IN' | 'OUT' | 'RETURN' | 'ADJUST';
export type MaterialSlipApiStatus = 'PREPARED' | 'RECEIVED' | 'RETURN_PENDING' | 'RETURNED' | 'CANCELLED';

/** MaterialResponse */
export interface Material {
  id: number;
  name: string;
  unit: string;
  kind: InventoryItemKind;
  serviceId: number | null;
  serviceName: string | null;
  unitPrice: number | null;
  stock: number;
  minStock: number;
  /** stock < minStock */
  lowStock: boolean;
  isActive: boolean;
  createdAt: string;
}

/** InventoryTransactionResponse */
export interface InventoryTransaction {
  id: number;
  itemId: number;
  itemName: string;
  kind: InventoryItemKind;
  txnType: InventoryTxnKind;
  /** Có dấu: IN / RETURN dương, OUT âm, ADJUST = tồn kiểm − tồn cũ. */
  delta: number;
  stockAfter: number;
  bookingId: number | null;
  bookingCode: string | null;
  slipId: number | null;
  note: string | null;
  createdBy: string | null;
  createdAt: string;
}

/** MaterialHistoryResponse */
export interface MaterialHistory {
  material: Material;
  totals: Record<InventoryTxnKind, number>;
  transactions: PageResponse<InventoryTransaction>;
}

/** MaterialSlipLineResponse */
export interface MaterialSlipLineDetail {
  id: number;
  inventoryItemId: number;
  /** Dịch vụ bán cho khách của vật tư; null = dụng cụ. */
  serviceId: number | null;
  itemName: string;
  unit: string;
  kind: InventoryItemKind;
  issued: number;
  /** null = chưa trả */
  returned: number | null;
  /** issued − returned: vật tư là số đã dùng, dụng cụ là số hư / mất. */
  shortfall: number | null;
  currentStock: number;
}

/** MaterialSlipResponse */
export interface MaterialSlipDetail {
  id: number;
  bookingId: number;
  bookingCode: string;
  status: MaterialSlipApiStatus;
  note: string | null;
  createdById: number | null;
  createdAt: string;
  receivedById: number | null;
  receivedAt: string | null;
  returnedById: number | null;
  returnedAt: string | null;
  lines: MaterialSlipLineDetail[];
}

/** MaterialSlipSummaryResponse */
export interface MaterialSlipSummary {
  id: number;
  bookingId: number;
  bookingCode: string;
  status: MaterialSlipApiStatus;
  createdAt: string;
  receivedAt: string | null;
  returnedAt: string | null;
}

/** MaterialSlipSuggestionResponse */
export interface MaterialSlipSuggestion {
  bookingId: number;
  quotationId: number;
  lines: { inventoryItemId: number; itemName: string; unit: string; kind: InventoryItemKind; quantity: number; currentStock: number; active: boolean }[];
  unmatched: { serviceId: number; itemName: string; quantity: number }[];
}

/** PendingSlipBookingResponse */
export interface PendingSlipBooking {
  bookingId: number;
  bookingCode: string;
  status: BookingStatus;
  desiredStartAt: string;
  contactName: string;
}

/** MaterialSlipLineRequest */
export interface MaterialSlipLineInput {
  inventoryItemId: number;
  quantity: number;
}

/** MaterialSlipReturnLineRequest */
export interface MaterialSlipReturnLine {
  lineId: number;
  returned: number;
}

/** CreateMaterialRequest — CONSUMABLE bắt buộc serviceId (dịch vụ PACKING), TOOL để trống. */
export interface CreateMaterialBody {
  name: string;
  unit: string;
  kind: InventoryItemKind;
  serviceId?: number;
  minStock?: number;
}

/** UpdateMaterialRequest */
export interface UpdateMaterialBody {
  name: string;
  unit: string;
  minStock: number;
  serviceId?: number;
}

const A = '/api/v1/admin/materials';
const M = '/api/v1/management';

/** Danh mục hàng kho — chỉ Admin. */
export const adminMaterialApi = {
  list: (f: { kind?: InventoryItemKind; isActive?: boolean; keyword?: string; lowStock?: boolean; page?: number; size?: number } = {}, signal?: AbortSignal) =>
    http.get<PageResponse<Material>>(A, { params: { ...f, page: f.page ?? 0, size: f.size ?? 100 }, signal }),
  get: (id: number, signal?: AbortSignal) => http.get<Material>(`${A}/${id}`, { signal }),
  create: (body: CreateMaterialBody) => http.post<Material>(A, body),
  update: (id: number, body: UpdateMaterialBody) => http.put<Material>(`${A}/${id}`, body),
  setActive: (id: number, isActive: boolean) => http.patch<Material>(`${A}/${id}/status`, { isActive }),
};

/** Tồn kho & giao dịch — Admin, Điều phối xem; nhập / hủy / kiểm kê. */
export const inventoryApi = {
  materials: (f: { kind?: InventoryItemKind; isActive?: boolean; keyword?: string; lowStock?: boolean; page?: number; size?: number } = {}, signal?: AbortSignal) =>
    http.get<PageResponse<Material>>(`${M}/materials`, { params: { ...f, page: f.page ?? 0, size: f.size ?? 100 }, signal }),
  history: (id: number, f: { txnType?: InventoryTxnKind; from?: string; to?: string; page?: number; size?: number } = {}, signal?: AbortSignal) =>
    http.get<MaterialHistory>(`${M}/materials/${id}/transactions`, { params: { ...f, page: f.page ?? 0, size: f.size ?? 50 }, signal }),
  transactions: (
    f: { itemId?: number; txnType?: InventoryTxnKind; bookingId?: number; slipId?: number; from?: string; to?: string; page?: number; size?: number } = {},
    signal?: AbortSignal,
  ) => http.get<PageResponse<InventoryTransaction>>(`${M}/inventory/transactions`, { params: { ...f, page: f.page ?? 0, size: f.size ?? 100 }, signal }),
  lowStock: (signal?: AbortSignal) => http.get<Material[]>(`${M}/inventory/low-stock`, { signal }),
  /** Nhập kho nhiều món một phiếu; một món lỗi thì không món nào được nhập. */
  importStock: (items: MaterialSlipLineInput[], note?: string) =>
    http.post<InventoryTransaction[]>(`${M}/inventory/imports`, { items, note: note?.trim() || undefined }),
  /** Hủy hàng hư trong kho, bắt buộc lý do. */
  damage: (inventoryItemId: number, quantity: number, note: string) =>
    http.post<InventoryTransaction>(`${M}/inventory/damages`, { inventoryItemId, quantity, note: note.trim() }),
  /** Kiểm kê: tồn thành actualQuantity, bắt buộc lý do; không lệch → 400. */
  adjust: (inventoryItemId: number, actualQuantity: number, note: string) =>
    http.post<InventoryTransaction>(`${M}/inventory/adjustments`, { inventoryItemId, actualQuantity, note: note.trim() }),
};

/** Phiếu vật tư theo đơn — xem: Admin & Điều phối; lập / sửa / xuất thêm / kiểm nhận: chỉ Admin. */
export const materialSlipApi = {
  pendingBookings: (page = 0, size = 100, signal?: AbortSignal) =>
    http.get<PageResponse<PendingSlipBooking>>(`${M}/material-slips/pending-bookings`, { params: { page, size }, signal }),
  suggestion: (bookingId: number, signal?: AbortSignal) => http.get<MaterialSlipSuggestion>(`${M}/bookings/${bookingId}/material-slip/suggestion`, { signal }),
  ofBooking: (bookingId: number, signal?: AbortSignal) => http.get<MaterialSlipDetail>(`${M}/bookings/${bookingId}/material-slip`, { signal }),
  list: (f: { status?: MaterialSlipApiStatus; bookingId?: number; page?: number; size?: number } = {}, signal?: AbortSignal) =>
    http.get<PageResponse<MaterialSlipSummary>>(`${M}/material-slips`, { params: { ...f, page: f.page ?? 0, size: f.size ?? 100 }, signal }),
  get: (id: number, signal?: AbortSignal) => http.get<MaterialSlipDetail>(`${M}/material-slips/${id}`, { signal }),
  /** Lập phiếu PREPARED, trừ tồn ngay. Không gửi lines thì lấy theo báo giá ACCEPTED. */
  create: (bookingId: number, lines?: MaterialSlipLineInput[], note?: string) =>
    http.post<MaterialSlipDetail>(`${M}/bookings/${bookingId}/material-slip`, { lines, note: note?.trim() || undefined }),
  /** Thay toàn bộ dòng (chỉ khi PREPARED). */
  replaceLines: (id: number, lines: MaterialSlipLineInput[], note?: string) =>
    http.put<MaterialSlipDetail>(`${M}/material-slips/${id}/lines`, { lines, note: note?.trim() || undefined }),
  /** Xuất thêm khi RECEIVED / RETURN_PENDING. */
  issueAdditional: (id: number, lines: MaterialSlipLineInput[], note?: string) =>
    http.post<MaterialSlipDetail>(`${M}/material-slips/${id}/additional-issues`, { lines, note: note?.trim() || undefined }),
  /** RETURN_PENDING → RETURNED; không gửi lines = nhận đúng số Leader khai. */
  confirmReturn: (id: number, lines?: MaterialSlipReturnLine[], note?: string) =>
    http.patch<MaterialSlipDetail>(`${M}/material-slips/${id}/confirm-return`, { lines, note: note?.trim() || undefined }),
};
