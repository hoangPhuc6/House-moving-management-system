import type { VehicleIncident, VehicleIncidentKind } from '@/features/coordinator/services/types';
import { http } from '@/services/httpClient';
import type { BookingRouteResponse, BookingStatus, Quotation } from '@/features/customer/services/types';
import type { FieldStage } from '@/types';
import type { MaterialSlipDetail, MaterialSlipReturnLine } from '@/features/admin/services/inventoryApi';

/**
 * API hiện trường của đội vận chuyển (F-04): chuyến được phân, bước hiện trường, phiếu vật tư phía Leader,
 * đồng hồ chờ, đồ / tình trạng / bản phát sinh, ảnh lúc bốc – lúc giao, gửi quyết toán.
 * Tên trường lấy theo DTO backend (modules/scheduling, modules/inventory, modules/survey).
 */

const F = '/api/v1/field';
const S = `${F}/moving-schedules`;

/** scheduling/dto/response/MovingStaffResponse */
export interface FieldStaff {
  assignmentId: number;
  staffId: number;
  userId: number;
  staffCode: string;
  fullName: string;
  phoneNumber?: string | null;
  role: 'DRIVER' | 'LOADER';
  vehicleId?: number | null;
  licensePlate?: string | null;
  leader: boolean;
  status: 'ASSIGNED' | 'REPLACED' | 'CANCELLED' | string;
}

/** scheduling/dto/response/MovingVehicleResponse */
export interface FieldVehicle {
  assignmentId: number;
  vehicleId: number;
  licensePlate: string;
  vehicleTypeId?: number | null;
  vehicleTypeName?: string | null;
  capacityTons: number;
  status: 'ASSIGNED' | 'REPLACED' | 'CANCELLED' | string;
}

/** scheduling/dto/response/MovingLogEntry */
export interface FieldLogEntry {
  at?: string;
  tag?: string;
  actorUserId?: number;
  content?: string;
}

/** scheduling/dto/response/FieldMovingScheduleResponse (JSON bỏ trường null). */
export interface FieldSchedule {
  id: number;
  bookingId: number;
  bookingCode: string;
  bookingStatus: BookingStatus;
  serviceMode: 'FULL_PACKAGE' | 'TRUCK_ONLY';
  fieldStage: FieldStage;
  scheduledStartAt: string;
  scheduledEndAt?: string;
  actualStartAt?: string;
  actualEndAt?: string;
  delayMinutes?: number;
  myRole?: 'DRIVER' | 'LOADER';
  iAmLeader: boolean;
  myLicensePlate?: string;
  contactName?: string;
  contactPhone?: string;
  route?: BookingRouteResponse;
  staff?: FieldStaff[];
  vehicles?: FieldVehicle[];
  logs?: FieldLogEntry[];
  /** Bản phát sinh đã báo tại điểm đi, mới nhất trước; chỉ Leader có. */
  revisions?: FieldRevision[];
  /** false = đơn không lấy gì ở kho, bỏ bước nhận vật tư. */
  materialsRequired?: boolean;
}

/** quotation/dto/response/RevisionSummary */
export interface FieldRevision {
  version: number;
  status: 'SENT' | 'ACCEPTED' | 'REJECTED' | 'SUPERSEDED' | 'EXPIRED' | string;
  finalAmount: number;
  note?: string;
  createdAt: string;
}

/** scheduling/dto/response/FieldStageResponse */
export interface FieldStageResult {
  scheduleId: number;
  bookingId: number;
  fieldStage: FieldStage;
  bookingStatus: BookingStatus;
}

/** scheduling/dto/response/WaitStatusResponse — phí do backend tính theo phút miễn phí; FE chỉ hiển thị. */
export interface WaitStatus {
  running: boolean;
  runningMinutes: number;
  waitingMinutes: number;
  waitFee: number;
  /** Phí tính cả lần đang chạy. */
  estimatedFee: number;
  freeMinutes: number;
}

/** survey/dto/response/SurveyItemResponse */
export interface FieldItem {
  id: number;
  itemName: string;
  quantity: number;
  isFragile: boolean | null;
  disassemblyRequired: boolean | null;
  note: string | null;
  pickupCondition: string | null;
  dropoffCondition: string | null;
}

export type AttachmentStage = 'PICKUP' | 'DROPOFF';
export type PhotoCategory = 'ROOMS' | 'BIG' | 'ACCESS' | 'PARKING' | 'OTHER';
export type QuoteItemCategory = 'VEHICLE' | 'OUT_OF_AREA' | 'LABOR' | 'MATERIAL' | 'SERVICE' | 'SURCHARGE';

/** CreateRevisionRequest.ServiceLine */
export interface RevisionServiceLine {
  serviceId: number;
  quantity: number;
  note?: string;
}

/** CreateRevisionRequest.OffCatalogLine — backend bắt buộc ghi chú. */
export interface RevisionOffCatalogLine {
  name: string;
  category: QuoteItemCategory;
  unit: string;
  quantity: number;
  unitPrice: number;
  note: string;
}

/** CreateRevisionRequest.NewItem — đồ phát sinh, bắt buộc tình trạng lúc bốc. */
export interface RevisionNewItem {
  itemName: string;
  quantity: number;
  isFragile?: boolean;
  disassemblyRequired?: boolean;
  note?: string;
  pickupCondition: string;
}

/** scheduling/dto/request/CreateRevisionRequest */
export interface CreateRevisionBody {
  note: string;
  newItems?: RevisionNewItem[];
  workers?: number;
  estimatedHours?: number;
  hoursReason?: string;
  quantityChanges?: { lineIndex: number; quantity: number }[];
  materials?: RevisionServiceLine[];
  extras?: RevisionServiceLine[];
  offCatalog?: RevisionOffCatalogLine[];
}

/**
 * scheduling/dto/request/CreateSettlementRequest — gửi rỗng = giữ số đang hiệu lực.
 * hours: giờ làm thực tế (tính = max(giờ này, giờ bản trước)); khác giờ hệ thống ghi thì bắt buộc hoursReason.
 * materialUsage: số vật tư đã dùng theo dịch vụ, ít hơn báo giá thì khách chỉ trả phần đã dùng.
 * quantityChanges cần vị trí dòng báo giá — Leader không đọc được báo giá nên FE không dùng.
 */
export interface SettlementBody {
  note?: string;
  hours?: number;
  hoursReason?: string;
  materialUsage?: { serviceId: number; quantity: number }[];
  quantityChanges?: { lineIndex: number; quantity: number }[];
  materials?: RevisionServiceLine[];
  extras?: RevisionServiceLine[];
  offCatalog?: RevisionOffCatalogLine[];
}

/** survey/dto/response/SurveyAttachmentResponse (các trường FE dùng). */
export interface FieldPhoto {
  id: number;
  fileUrl?: string;
  stage?: string;
  category?: string;
  subject?: string | null;
}

export const fieldApi = {
  mySchedules: (signal?: AbortSignal) => http.get<FieldSchedule[]>(S, { signal }),
  schedule: (id: number, signal?: AbortSignal) => http.get<FieldSchedule>(`${S}/${id}`, { signal }),

  /** Leader chuyển bước: MATERIALS_PICKED → WORKING (NOT_STARTED → WORKING khi đơn không có phiếu), WORKING → MOVING, MOVING → ARRIVED. */
  advance: (scheduleId: number, to: FieldStage) => http.patch<FieldStageResult>(`${S}/${scheduleId}/stage`, { to }),
  /** Gửi quyết toán khi ARRIVED; HANDED_OVER do khách xác nhận quyết toán. */
  sendSettlement: (scheduleId: number, body?: SettlementBody) => http.post<Quotation>(`${S}/${scheduleId}/settlement`, body ?? {}),

  // ---- Phiếu vật tư (Leader) ----
  materialSlip: (scheduleId: number, signal?: AbortSignal) => http.get<MaterialSlipDetail>(`${S}/${scheduleId}/material-slip`, { signal }),
  /** PREPARED → RECEIVED, chuyến sang MATERIALS_PICKED. Không có số nhận từng dòng: nhận đúng số đã xuất. */
  receiveSlip: (slipId: number) => http.patch<MaterialSlipDetail>(`${F}/material-slips/${slipId}/receive`),
  /** RECEIVED → RETURN_PENDING; dụng cụ thiếu thì bắt buộc biên bản trong note. */
  returnSlip: (slipId: number, lines: MaterialSlipReturnLine[], note?: string) =>
    http.patch<MaterialSlipDetail>(`${F}/material-slips/${slipId}/return`, { lines, note: note?.trim() || undefined }),

  // ---- Sự cố xe (ai trên chuyến cũng báo được) ----
  incidents: (scheduleId: number, signal?: AbortSignal) => http.get<VehicleIncident[]>(`${S}/${scheduleId}/vehicle-incidents`, { signal }),
  reportIncident: (scheduleId: number, body: { vehicleId: number; kind: VehicleIncidentKind; description: string }) =>
    http.post<VehicleIncident>(`${S}/${scheduleId}/vehicle-incidents`, body),

  // ---- Đồng hồ chờ ----
  wait: (scheduleId: number, signal?: AbortSignal) => http.get<WaitStatus>(`${S}/${scheduleId}/wait`, { signal }),
  startWait: (scheduleId: number) => http.post<WaitStatus>(`${S}/${scheduleId}/wait/start`),
  stopWait: (scheduleId: number) => http.post<WaitStatus>(`${S}/${scheduleId}/wait/stop`),

  // ---- Đồ, tình trạng, bản phát sinh, ảnh ----
  items: (scheduleId: number, signal?: AbortSignal) => http.get<FieldItem[]>(`${S}/${scheduleId}/items`, { signal }),
  /** Ghi đè tình trạng lúc bốc (PICKUP) / sau khi giao (DROPOFF); rỗng = xóa. */
  recordCondition: (scheduleId: number, itemId: number, stage: AttachmentStage, condition: string) =>
    http.patch<FieldItem>(`${S}/${scheduleId}/items/${itemId}/condition`, { stage, condition: condition.trim() }),
  /** Tạo version báo giá mới SENT chờ khách chấp nhận (chỉ khi NOT_STARTED / MATERIALS_PICKED). */
  createRevision: (scheduleId: number, body: CreateRevisionBody) => http.post<Quotation>(`${S}/${scheduleId}/revisions`, body),
  uploadPhoto: (scheduleId: number, file: File, info: { stage: AttachmentStage; category?: PhotoCategory; subject?: string; surveyItemId?: number }) => {
    const form = new FormData();
    form.append('file', file);
    form.append('stage', info.stage);
    if (info.category) form.append('category', info.category);
    if (info.subject?.trim()) form.append('subject', info.subject.trim().slice(0, 255));
    if (info.surveyItemId != null) form.append('surveyItemId', String(info.surveyItemId));
    return http.post<FieldPhoto>(`${S}/${scheduleId}/photos`, form);
  },
};
