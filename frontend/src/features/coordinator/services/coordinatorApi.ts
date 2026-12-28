import { currentSurveyOf, type SurveyFindingsData } from '@/features/order/components/SurveyFindings';
import type { SurveyItem as ApiSurveyItem } from '@/features/staff/services/types';
import { http, type PageResponse } from '@/services/httpClient';
import type {
  BookingDetailResponse,
  BookingSummaryResponse,
  Claim,
  ClaimStatus,
  CustomerPayment,
  FinalPaymentInfo,
  PaymentMethod,
  PaymentStatus,
  RefundInfo,
  RefundPayee,
  SurveyAttachment,
  PaymentType,
  Quotation,
  SurveyTimeSlot,
} from '@/features/customer/services/types';
import type { FieldQuoteRequest } from '@/features/staff/services/types';
import type {
  AssignStaffItem,
  AvailableStaff,
  AvailableVehicle,
  BookingListFilter,
  CancelCause,
  DowntimeRequest,
  DowntimeTarget,
  ResourceDowntime,
  ScheduleSummary,
  IncidentStatus,
  ResolveIncidentRequest,
  ScheduleDetail,
  StaffAvailability,
  SurveyFilter,
  SurveyorOption,
  SurveySummary,
  VehicleIncident,
  TripCapacity,
} from './types';

export type CoordinatorQuoteRequest = FieldQuoteRequest & { discountAmount?: number };

const M = '/api/v1/management';

/** Đơn hàng phía Điều phối: danh sách, chi tiết, duyệt đơn thuê xe, báo giá của đơn. */
export const managementBookingApi = {
  list: (f: BookingListFilter, signal?: AbortSignal) =>
    http.get<PageResponse<BookingSummaryResponse>>(`${M}/bookings`, {
      params: {
        page: f.page ?? 0,
        size: f.size ?? 20,
        sort: f.sort ?? 'desiredStartAt,asc',
        status: f.status,
        serviceMode: f.serviceMode,
        bookingCode: f.bookingCode?.trim() || undefined,
        customerName: f.customerName?.trim() || undefined,
        customerPhone: f.customerPhone?.trim() || undefined,
        startFrom: f.startFrom,
        startTo: f.startTo,
      },
      signal,
    }),

  get: (id: number, signal?: AbortSignal) => http.get<BookingDetailResponse>(`${M}/bookings/${id}`, { signal }),

  /** Đơn thuê xe PENDING_REVIEW: APPROVE → hệ thống lập báo giá; REJECT bắt buộc lý do. */
  review: (id: number, decision: 'APPROVE' | 'REJECT', reason?: string) =>
    http.patch<BookingDetailResponse>(`${M}/bookings/${id}/review`, { decision, reason: reason?.trim() || undefined }),

  quotations: (bookingId: number, signal?: AbortSignal) => http.get<Quotation[]>(`${M}/bookings/${bookingId}/quotations`, { signal }),

  /** Lập lại báo giá trọn gói trước khi khách cọc; Điều phối được nhập giảm giá (đơn có voucher thì không). */
  createQuote: (bookingId: number, body: CoordinatorQuoteRequest) => http.post<Quotation>(`${M}/bookings/${bookingId}/quotations`, body),

  /** Đổi giờ đi (đã có chuyến hay chưa đều được), bắt buộc lý do. teamReleased: đội cũ bận ở giờ mới nên phải xếp lại. */
  reschedule: (id: number, startAt: string, reason: string) =>
    http.patch<{ bookingId: number; startAt: string; teamReleased: boolean }>(`${M}/bookings/${id}/reschedule`, { startAt, reason: reason.trim() }),

  /** Hủy được tới hết IN_TRANSIT; cause quyết định hoàn cọc. */
  cancel: (id: number, reason: string, cause: CancelCause) =>
    http.patch<BookingDetailResponse>(`${M}/bookings/${id}/cancel`, { reason: reason.trim(), cause }),
};

/** Sự cố xe do Leader báo; Điều phối đổi xe / tài xế hoặc cho sửa tại chỗ. */
export const incidentApi = {
  list: (f: { status?: IncidentStatus; scheduleId?: number; page?: number; size?: number }, signal?: AbortSignal) =>
    http.get<PageResponse<VehicleIncident>>(`${M}/vehicle-incidents`, {
      params: { page: f.page ?? 0, size: f.size ?? 20, sort: 'reportedAt,desc', status: f.status, scheduleId: f.scheduleId },
      signal,
    }),

  get: (id: number, signal?: AbortSignal) => http.get<VehicleIncident>(`${M}/vehicle-incidents/${id}`, { signal }),

  resolve: (id: number, body: ResolveIncidentRequest) => http.patch<VehicleIncident>(`${M}/vehicle-incidents/${id}/resolve`, body),
};

/** Phân người khảo sát. */
export const managementSurveyApi = {
  list: (f: SurveyFilter, signal?: AbortSignal) =>
    http.get<PageResponse<SurveySummary>>(`${M}/surveys`, {
      params: { page: f.page ?? 0, size: f.size ?? 20, status: f.status, queue: f.queue, bookingCode: f.bookingCode?.trim() || undefined },
      signal,
    }),

  movers: (signal?: AbortSignal) => http.get<SurveyorOption[]>(`${M}/surveys/movers`, { signal }),

  moverAvailability: (staffId: number, date: string, signal?: AbortSignal) =>
    http.get<StaffAvailability>(`${M}/surveys/movers/${staffId}/availability`, { params: { date }, signal }),

  assign: (surveyId: number, staffId: number, note?: string) =>
    http.patch<SurveySummary>(`${M}/surveys/${surveyId}/assign`, { staffId, note: note?.trim() || undefined }),

  /** Gỡ người khảo sát, ngày và khung giờ giữ nguyên. */
  unassign: (surveyId: number) => http.patch<SurveySummary>(`${M}/surveys/${surveyId}/unassign`),

  timeSlots: (signal?: AbortSignal) => http.get<SurveyTimeSlot[]>(`${M}/survey-time-slots`, { signal }),

  detail: (surveyId: number, signal?: AbortSignal) => http.get<{ id: number; items: ApiSurveyItem[] }>(`${M}/surveys/${surveyId}`, { signal }),

  /** Danh sách đồ và ảnh của lần khảo sát đang dùng cho báo giá. */
  findings: async (bookingId: number, signal?: AbortSignal): Promise<SurveyFindingsData | null> => {
    const s = currentSurveyOf(await http.get<SurveySummary[]>(`${M}/bookings/${bookingId}/surveys`, { signal }));
    if (!s) return null;
    const [detail, files] = await Promise.all([
      managementSurveyApi.detail(s.id, signal),
      http.get<SurveyAttachment[]>(`${M}/surveys/${s.id}/attachments`, { signal }),
    ]);
    return { items: detail.items ?? [], files };
  },

  /**
   * Ảnh / video đội chụp lúc bốc (PICKUP) và lúc giao (DROPOFF) của một đơn. Backend lưu chung với tệp khảo sát,
   * gắn vào lần khảo sát đã nộp gần nhất lúc chụp nên phải gom từ mọi lần đã nộp.
   */
  crewPhotos: async (bookingId: number, signal?: AbortSignal): Promise<SurveyAttachment[]> => {
    const surveys = await http.get<SurveySummary[]>(`${M}/bookings/${bookingId}/surveys`, { signal });
    const lists = await Promise.all(
      surveys
        .filter((s) => s.status === 'SUBMITTED')
        .map((s) => http.get<SurveyAttachment[]>(`${M}/surveys/${s.id}/attachments`, { signal })),
    );
    return lists
      .flat()
      .filter((a) => a.source === 'CREW' && a.stage !== 'SURVEY')
      .sort((a, b) => a.createdAt.localeCompare(b.createdAt));
  },
};

/** Lập chuyến, xếp xe và người. */
export const scheduleApi = {
  /** Đơn chưa có chuyến → null (backend trả 200, không có data). */
  ofBooking: (bookingId: number, signal?: AbortSignal) =>
    http.get<ScheduleDetail | undefined>(`${M}/bookings/${bookingId}/moving-schedule`, { signal }).then((d) => d ?? null),

  create: (bookingId: number, body: { scheduledStartAt: string; scheduledEndAt: string; note?: string }) =>
    http.post<ScheduleDetail>(`${M}/bookings/${bookingId}/moving-schedules`, body),

  availableVehicles: (start: string, end: string, signal?: AbortSignal, excludeScheduleId?: number | null) =>
    http.get<AvailableVehicle[]>(`${M}/moving-schedules/available-vehicles`, { params: { start, end, excludeScheduleId: excludeScheduleId ?? undefined }, signal }),

  availableStaff: (start: string, end: string, signal?: AbortSignal, excludeScheduleId?: number | null) =>
    http.get<AvailableStaff[]>(`${M}/moving-schedules/available-staff`, { params: { start, end, excludeScheduleId: excludeScheduleId ?? undefined }, signal }),

  /** Xe và người còn nhận thêm được trong khung giờ, đã chừa phần của đơn đã cọc chưa xếp đội. */
  capacity: (start: string, end: string, excludeBookingId?: number, signal?: AbortSignal) =>
    http.get<TripCapacity>(`${M}/moving-schedules/capacity`, { params: { start, end, excludeBookingId }, signal }),

  /** Xe và người còn thiếu nếu đơn đi lúc startAt (theo báo giá đã chấp nhận), rỗng = đủ. */
  shortagesAt: (bookingId: number, startAt: string, signal?: AbortSignal) =>
    http.get<string[]>(`${M}/bookings/${bookingId}/shortages`, { params: { startAt }, signal }),

  assignVehicles: (scheduleId: number, vehicleIds: number[]) =>
    http.put<ScheduleDetail>(`${M}/moving-schedules/${scheduleId}/vehicles`, { vehicleIds }),

  assignStaff: (scheduleId: number, assignments: AssignStaffItem[]) =>
    http.put<ScheduleDetail>(`${M}/moving-schedules/${scheduleId}/staff`, { assignments }),

  /** Chuyến giao với khoảng ngày (yyyy-MM-dd), sắp theo giờ bắt đầu. */
  list: (f: { from: string; to: string; size?: number }, signal?: AbortSignal) =>
    http.get<PageResponse<ScheduleSummary>>(`${M}/moving-schedules`, { params: { from: f.from, to: f.to, size: f.size ?? 100 }, signal }),

  get: (scheduleId: number, signal?: AbortSignal) => http.get<ScheduleDetail>(`${M}/moving-schedules/${scheduleId}`, { signal }),
};

/** Lịch nghỉ xe (bảo dưỡng, sửa, đăng kiểm) và nhân viên (nghỉ phép, ốm): xếp xe / khảo sát tự chặn những ngày này. */
export const downtimeApi = {
  list: (f: { from?: string; to?: string; target?: DowntimeTarget; size?: number }, signal?: AbortSignal) =>
    http.get<PageResponse<ResourceDowntime>>(`${M}/resource-downtimes`, { params: { from: f.from, to: f.to, target: f.target, size: f.size ?? 100 }, signal }),

  create: (body: DowntimeRequest) => http.post<ResourceDowntime>(`${M}/resource-downtimes`, body),

  update: (id: number, body: Pick<DowntimeRequest, 'reason' | 'fromDate' | 'toDate' | 'note'>) => http.put<ResourceDowntime>(`${M}/resource-downtimes/${id}`, body),

  remove: (id: number) => http.delete<void>(`${M}/resource-downtimes/${id}`),
};

/** Khiếu nại phía Điều phối: nhận xử lý, đề xuất tiền đền (chờ Admin duyệt), từ chối khiếu nại không hợp lệ. */
export const managementClaimApi = {
  /** from / to (yyyy-MM-dd) lọc theo ngày khách gửi khiếu nại. */
  list: (f: { status?: ClaimStatus; keyword?: string; bookingId?: number; from?: string; to?: string; page?: number; size?: number }, signal?: AbortSignal) =>
    http.get<PageResponse<Claim>>(`${M}/claims`, {
      params: { page: f.page ?? 0, size: f.size ?? 20, status: f.status, keyword: f.keyword?.trim() || undefined, bookingId: f.bookingId, from: f.from || undefined, to: f.to || undefined },
      signal,
    }),

  get: (id: number, signal?: AbortSignal) => http.get<Claim>(`${M}/claims/${id}`, { signal }),

  investigate: (id: number) => http.patch<Claim>(`${M}/claims/${id}/investigate`),

  /** agreedAmount ≥ 0 (0 = công nhận nhưng không đền tiền); handlingNote là căn cứ, bắt buộc. */
  propose: (id: number, agreedAmount: number, handlingNote: string) => http.patch<Claim>(`${M}/claims/${id}/propose`, { agreedAmount, handlingNote: handlingNote.trim() }),

  /** Lý do bắt buộc, khách xem được. */
  reject: (id: number, note: string) => http.patch<Claim>(`${M}/claims/${id}/reject`, { note: note.trim() }),
};

/** Tổng đã thu của một đơn (chỉ phiếu SUCCESS) — payment/dto/response/BookingCollectionResponse. */
export interface BookingCollection {
  bookingId: number;
  bookingCode: string;
  depositPaid: number;
  finalPaid: number;
  totalPaid: number;
  refunded: number;
  /** Bồi thường khiếu nại đã chuyển, tính riêng với tiền hoàn. */
  compensated: number;
  netCollected: number;
}

/** Một đơn còn nợ — payment/dto/response/ReceivableResponse (chỉ đơn PENDING_PAYMENT_OR_CLAIM đã có giá chốt). */
export interface Receivable {
  bookingId: number;
  bookingCode: string;
  contactName: string;
  contactPhone: string;
  finalAmount: number;
  waitFee: number;
  depositPaid: number;
  amountDue: number;
  finalPaid: number;
  remaining: number;
  handoverConfirmed: boolean;
  handoverConfirmedAt: string | null;
}

/** Thanh toán phía quản lý (Admin & Điều phối): lịch sử phiếu và tổng đã thu theo đơn. */
export const managementPaymentApi = {
  byBooking: (bookingId: number, signal?: AbortSignal) => http.get<CustomerPayment[]>(`${M}/payments/bookings/${bookingId}`, { signal }),
  /** Công nợ: nợ lâu nhất lên trước; keyword khớp mã đơn, tên hoặc SĐT liên hệ. */
  receivables: (f: { keyword?: string; page?: number; size?: number }, signal?: AbortSignal) =>
    http.get<PageResponse<Receivable>>(`${M}/payments/receivables`, {
      params: { page: f.page ?? 0, size: f.size ?? 20, keyword: f.keyword?.trim() || undefined },
      signal,
    }),
  collected: (bookingId: number, signal?: AbortSignal) => http.get<BookingCollection>(`${M}/payments/bookings/${bookingId}/collected`, { signal }),

  /** Sổ giao dịch, mới nhất trước. */
  search: (f: { status?: PaymentStatus; paymentType?: PaymentType; bookingCode?: string; page?: number; size?: number }, signal?: AbortSignal) =>
    http.get<PageResponse<ManagedPayment>>(`${M}/payments`, {
      params: { page: f.page ?? 0, size: f.size ?? 100, sort: 'createdAt,desc', status: f.status, paymentType: f.paymentType, bookingCode: f.bookingCode?.trim() || undefined },
      signal,
    }),
  detail: (id: number, signal?: AbortSignal) => http.get<CustomerPayment>(`${M}/payments/${id}`, { signal }),
  finalInfo: (bookingId: number, signal?: AbortSignal) => http.get<FinalPaymentInfo>(`${M}/payments/bookings/${bookingId}/final-info`, { signal }),

  /** Ghi nhận tiền đã nhận (chuyển khoản SePay chưa báo, hoặc tiền mặt). DEPOSIT: báo giá ACCEPTED, đơn → QUOTED_PENDING_SCHEDULE ngay. */
  recordManual: (body: { bookingId: number; paymentMethod: PaymentMethod; paymentType: 'DEPOSIT' | 'FINAL'; amount: number; note?: string }) =>
    http.post<CustomerPayment>(`${M}/payments/manual`, { ...body, note: body.note?.trim() || undefined }),

  /** Nhận phiếu PENDING (ví dụ khách chuyển thiếu); phiếu cọc thì chốt báo giá luôn. */
  confirm: (id: number, note?: string, transactionCode?: string) =>
    http.post<CustomerPayment>(`${M}/payments/${id}/confirm`, { note: note?.trim() || undefined, transactionCode: transactionCode?.trim() || undefined }),

  /** Nhập tài khoản nhận tiền giúp khách. */
  updatePayee: (id: number, payee: RefundPayee) => http.put<CustomerPayment>(`${M}/payments/${id}/payee`, payee),

  /** Ghi nhận khoản đã trả lại khách ngoài các phiếu hệ thống tự lập. Phiếu là đã chuyển (SUCCESS) ngay, không qua chờ chuyển. */
  createRefund: (body: { bookingId: number; paymentMethod: PaymentMethod; amount: number; note: string }) =>
    http.post<CustomerPayment>(`${M}/payments/refund`, { ...body, paymentType: 'REFUND', note: body.note.trim() }),

  /** Hủy đơn bây giờ thì cọc xử lý thế nào, theo từng nguyên nhân. */
  cancelPreview: (bookingId: number, signal?: AbortSignal) => http.get<CancelPreview>(`${M}/payments/bookings/${bookingId}/cancel-preview`, { signal }),

  reject: (id: number, reason?: string) => http.post<CustomerPayment>(`${M}/payments/${id}/reject`, undefined, { params: { reason: reason?.trim() || undefined } }),
};

export interface CancelPreview {
  cancellable: boolean;
  depositPaid: number;
  startAt: string;
  lockHours: number;
  /** cancelMode null = chưa cọc, hủy miễn phí. */
  options: { cause: CancelCause; cancelMode: 'REFUND_FULL' | 'REFUND_PARTIAL' | 'FORFEIT' | 'HOLD' | null; refund: number; kept: number }[];
}

/** Một dòng sổ giao dịch — payment/dto/response/PaymentSummaryResponse. */
export interface ManagedPayment extends RefundInfo {
  contactName?: string;
  contactPhone?: string;
  note?: string;
  id: number;
  bookingId: number;
  bookingCode: string;
  paymentMethod: PaymentMethod;
  paymentType: PaymentType;
  amount: number;
  status: PaymentStatus;
  transactionCode: string | null;
  confirmedBy: number | null;
  confirmedAt: string | null;
  createdAt: string;
}
