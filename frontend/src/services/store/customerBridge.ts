/**
 * Cầu nối API cho khu Khách hàng: nạp đơn của khách đang đăng nhập (đơn, khảo sát, báo giá, thanh toán, quyết toán)
 * thành Order của giao diện cũ, để các trang Đơn hàng / Chi tiết / Lịch sử bản cũ hiển thị dữ liệu thật.
 * Thao tác của khách có API thì gọi thật; thao tác chưa nối thì báo rõ thay vì sửa dữ liệu giả.
 */
import { bookingApi } from '@/features/customer/services/bookingApi';
import { paymentApi } from '@/features/customer/services/paymentApi';
import { quotationApi } from '@/features/customer/services/quotationApi';
import { settlementApi } from '@/features/customer/services/settlementApi';
import { surveyApi } from '@/features/customer/services/surveyApi';
import type { BookingDetailResponse, BookingStatus, CustomerPayment, CustomerSurvey, CustomerTrip, Quotation, Settlement } from '@/features/customer/services/types';
import type { BookingCollection } from '@/features/coordinator/services/coordinatorApi';
import type { SurveySummary } from '@/features/coordinator/services/types';
import type { PageResponse } from '@/services/httpClient';
import { rescheduleRequestApi } from '@/services/rescheduleRequestApi';
import type { AppAction, Order, StaffMember, Vehicle } from '@/types';
import { bridgeRole, orderRefs, toOrder, type Snapshot } from '@/services/store/apiBridge';

/** Thông tin đơn thật mà các khối giao diện cũ cần để gọi API (chỉ có khi khách đã đăng nhập). */
export interface LiveOrderRefs {
  bookingId: number;
  apiStatus: BookingStatus;
  serviceMode: BookingDetailResponse['serviceMode'];
  desiredStartAt: string;
  /** Báo giá trước cọc đang chờ khách (cọc = chấp nhận); null khi không có. */
  depositQuotationId: number | null;
  /** Có báo giá phát sinh (sau cọc, chưa bàn giao) đang chờ khách chấp nhận / từ chối. */
  pendingRevision: boolean;
}
const liveRefs = new Map<string, LiveOrderRefs>();

/** null = chế độ demo (chưa đăng nhập khách) hoặc đơn không có trên hệ thống → khối giao diện chạy như bản cũ. */
export const liveRefsOf = (orderId: string): LiveOrderRefs | null => (bridgeRole() === 'CUSTOMER' ? (liveRefs.get(orderId) ?? null) : null);

const REVISION_STATUSES: BookingStatus[] = ['QUOTED_PENDING_SCHEDULE', 'ASSIGNED', 'IN_TRANSIT'];

const safe = <T>(p: Promise<T>, fallback: T): Promise<T> => p.catch(() => fallback);

const pageAll = async <T>(fetch: (page: number) => Promise<PageResponse<T>>, max = 5): Promise<T[]> => {
  const out: T[] = [];
  for (let p = 0; p < max; p += 1) {
    const res = await fetch(p);
    out.push(...res.items);
    if (res.last || res.items.length === 0) break;
  }
  return out;
};

const hasQuote = (s: BookingStatus) => !['NEW_PENDING_SURVEY', 'PENDING_REVIEW'].includes(s);
const hasSettlement = (s: BookingStatus) => ['IN_TRANSIT', 'PENDING_PAYMENT_OR_CLAIM', 'COMPLETED'].includes(s);

const hasTrip = (s: BookingStatus) => ['ASSIGNED', 'IN_TRANSIT', 'PENDING_PAYMENT_OR_CLAIM', 'COMPLETED'].includes(s);

/** Khách không xem được id người khảo sát: dùng id âm theo phiếu khảo sát làm khóa hiển thị tên. */
const surveyorKey = (surveyId: number) => -surveyId;

/** Phiếu khảo sát phía khách → dạng SurveySummary mà toOrder đọc. */
const toSurveySummary = (b: BookingDetailResponse, s: CustomerSurvey): SurveySummary => ({
  id: s.id,
  bookingId: b.id,
  bookingCode: b.bookingCode,
  contactName: b.contactName,
  contactPhone: b.contactPhone,
  pickupAddress: b.route?.pickupAddress ?? '',
  surveyMethod: s.surveyMethod,
  surveyDate: s.surveyDate,
  timeSlot: s.timeSlotLabel ? { id: 0, label: s.timeSlotLabel, startTime: '', endTime: '', isActive: true } : null,
  staff: s.staffName ? { userId: surveyorKey(s.id), staffCode: '', fullName: s.staffName } : null,
  status: s.status,
  createdAt: s.createdAt,
  assignedAt: s.staffName ? s.createdAt : null,
  desiredStartAt: b.desiredStartAt,
  bookingCreatedAt: b.createdAt,
  attachmentCount: s.attachmentCount,
  departureSoon: false,
});

/** Phiếu khảo sát hiện hành: bản mới nhất chưa hủy. */
const currentSurvey = (list: CustomerSurvey[]): CustomerSurvey | null =>
  [...list].sort((a, b) => b.id - a.id).find((s) => s.status !== 'CANCELLED') ?? null;

const collectedOf = (b: BookingDetailResponse, payments: CustomerPayment[]): BookingCollection => {
  const sum = (type: CustomerPayment['paymentType']) =>
    payments.filter((p) => p.paymentType === type && p.status === 'SUCCESS').reduce((t, p) => t + Number(p.amount), 0);
  const depositPaid = sum('DEPOSIT');
  const finalPaid = sum('FINAL');
  const compensated = payments
    .filter((p) => p.refundReason === 'CLAIM' && p.status === 'SUCCESS')
    .reduce((t, p) => t + Number(p.amount), 0);
  const refunded = sum('REFUND') - compensated;
  return {
    bookingId: b.id,
    bookingCode: b.bookingCode,
    depositPaid,
    finalPaid,
    totalPaid: depositPaid + finalPaid,
    refunded,
    compensated,
    netCollected: depositPaid + finalPaid - refunded - compensated,
  };
};

export const loadCustomerSnapshot = async (): Promise<Snapshot> => {
  const summaries = await pageAll((page) => bookingApi.list({ page, size: 100 }));

  const loaded = await Promise.all(
    summaries.map(async (s) => {
      const [booking, surveys, quotations, payments, settlement, trip] = await Promise.all([
        bookingApi.get(s.id),
        safe(surveyApi.list(s.id), [] as CustomerSurvey[]),
        hasQuote(s.status) ? safe(quotationApi.list(s.id), [] as Quotation[]) : Promise.resolve([] as Quotation[]),
        hasQuote(s.status) ? safe(paymentApi.listByBooking(s.id), [] as CustomerPayment[]) : Promise.resolve([] as CustomerPayment[]),
        hasSettlement(s.status) ? safe(settlementApi.get(s.id), null as Settlement | null) : Promise.resolve(null),
        hasTrip(s.status) ? safe(bookingApi.movingHistory(s.id).then((h) => h.trip ?? null), null as CustomerTrip | null) : Promise.resolve(null),
      ]);
      return { booking, survey: currentSurvey(surveys), quotations, payments, settlement, trip };
    }),
  );

  orderRefs.clear();
  liveRefs.clear();
  const staff = new Map<string, StaffMember>();
  const vehicles = new Map<string, Vehicle>();
  const orders: Order[] = loaded.map(({ booking, survey, quotations, payments, settlement, trip }) => {
    const summary = survey ? toSurveySummary(booking, survey) : null;
    if (summary?.staff) {
      const key = `u${summary.staff.userId}`;
      staff.set(key, {
        id: key,
        code: '',
        name: summary.staff.fullName,
        phone: '',
        userId: key,
        skills: [],
        license: null,
        status: 'ACTIVE',
      });
    }
    const sorted = [...quotations].sort((a, b) => b.version - a.version);
    const latest = sorted[0] ?? null;
    // Bản SENT không hạn khi Leader đã gửi quyết toán là bản quyết toán (xác nhận ở khối Quyết toán), không phải phát sinh.
    const settling = !!settlement?.sent && !settlement.confirmed;
    const pendingRevision =
      !!latest && latest.status === 'SENT' && latest.validUntil == null && !settling && REVISION_STATUSES.includes(booking.status);
    const depositQuote =
      booking.status === 'SURVEYED_PENDING_CONFIRM' && latest?.status === 'SENT' && latest.validUntil != null ? latest : null;
    // Khách đã từ chối báo giá trước cọc: bản cũ hiện "đang chờ báo giá mới", vẫn cho xem lại các dòng đã từ chối.
    const rejected = booking.status === 'SURVEYED_PENDING_CONFIRM' && latest?.status === 'REJECTED';
    // Bản phát sinh chưa được khách chấp nhận thì chưa thay báo giá đang áp dụng.
    const shown = pendingRevision
      ? sorted.filter((q) => q.id !== latest!.id)
      : rejected
        ? [{ ...latest, status: 'SENT' as const }]
        : sorted;

    const base = toOrder({ booking, survey: summary, quotations: shown, schedule: null, incident: null, collected: collectedOf(booking, payments) });
    liveRefs.set(base.id, {
      bookingId: booking.id,
      apiStatus: booking.status,
      serviceMode: booking.serviceMode,
      desiredStartAt: booking.desiredStartAt,
      depositQuotationId: depositQuote?.id ?? null,
      pendingRevision,
    });
    // Khách chỉ xem được biển số và Leader của chuyến (không có tải trọng xe, số người, id): khóa hiển thị tự đặt.
    const vehicleIds = (trip?.licensePlates ?? []).map((plate) => {
      const id = `plate-${plate}`;
      vehicles.set(id, { id, plateNumber: plate, capacityTons: 0, status: 'BUSY', currentShiftTime: null, busyOrderId: base.id });
      return id;
    });
    const leaderId = trip?.leader ? `leader-${booking.id}` : null;
    if (trip?.leader && leaderId) {
      staff.set(leaderId, {
        id: leaderId,
        code: '',
        name: trip.leader.fullName,
        phone: trip.leader.phoneNumber ?? '',
        userId: leaderId,
        skills: [],
        license: null,
        status: 'ACTIVE',
      });
    }
    const waitFee = Number(trip?.waitFee ?? 0);
    return {
      ...base,
      fieldStage: settlement?.fieldStage ?? trip?.fieldStage ?? base.fieldStage,
      usesMaterials: trip?.materialsRequired,
      flags: { ...base.flags, waitingMinutes: trip?.waitingMinutes ?? 0, waitFee },
      finalRevenue: base.finalRevenue !== null ? base.finalRevenue + waitFee : null,
      vehicleId: vehicleIds[0] ?? null,
      vehicleIds,
      crewIds: leaderId ? [leaderId] : [],
      leaderId,
      autoCancelDeadline: depositQuote?.validUntil ? new Date(depositQuote.validUntil).getTime() : null,
      negotiation: rejected ? { requestedAt: new Date(latest.createdAt).getTime(), message: 'Bạn đã từ chối báo giá này' } : null,
    };
  });

  return { orders, claims: [], resources: { vehicles: [...vehicles.values()], staff: [...staff.values()], downtimes: [] } };
};

// ---------- Thao tác của khách → API ----------

const bookingIdOf = (orderId: string): number => {
  const r = orderRefs.get(orderId);
  if (!r) throw new Error(`Không tìm thấy đơn ${orderId} trên hệ thống.`);
  return r.bookingId;
};

/** Thao tác của khách làm thay đổi đơn nhưng chưa nối API: chặn lại, không sửa dữ liệu giả trên trình duyệt. */
// Ở chế độ dữ liệu thật, các khối giao diện tự gọi API (báo giá, khảo sát, quyết toán, khiếu nại, đánh giá);
// những thao tác bản cũ còn sót lại dưới đây không có API tương ứng nên bị chặn.
const NOT_WIRED: AppAction['type'][] = [
  'CUSTOMER_ACCEPT_SURCHARGE',
  'CUSTOMER_REJECT_SURCHARGE',
  'CUSTOMER_ADD_SURVEY_MEDIA',
  'CUSTOMER_SUBMIT_SURVEY_MEDIA',
  'CREATE_CLAIM',
  'PAY_BALANCE',
  'PAY_DEPOSIT',
  'CUSTOMER_UPDATE_SURVEY',
];

const notWired = async (): Promise<string> => {
  throw new Error('Thao tác này chưa có trên hệ thống. Vui lòng gọi 1900 xxxx để được hỗ trợ.');
};

export const CUSTOMER_ACTIONS: Partial<Record<AppAction['type'], (a: never, orders: Order[]) => Promise<string>>> = {
  ...Object.fromEntries(NOT_WIRED.map((t) => [t, notWired])),
  /** Thương lượng = từ chối báo giá kèm lý do; nhân viên lập báo giá mới. */
  CUSTOMER_REQUEST_NEGOTIATION: async (a: Extract<AppAction, { type: 'CUSTOMER_REQUEST_NEGOTIATION' }>) => {
    const r = liveRefs.get(a.orderId);
    if (!r?.depositQuotationId) throw new Error('Báo giá không còn chờ bạn phản hồi.');
    await quotationApi.reject(r.bookingId, r.depositQuotationId, a.message.trim());
    return 'Đã gửi yêu cầu điều chỉnh, nhân viên sẽ liên hệ và gửi báo giá mới.';
  },
  CANCEL_ORDER: async (a: Extract<AppAction, { type: 'CANCEL_ORDER' }>) => {
    const hold = a.mode === 'RESERVE_3_MONTHS';
    const bookingId = bookingIdOf(a.orderId);
    await bookingApi.cancel(bookingId, a.reason, hold);
    if (hold) return `Đã hủy đơn ${a.orderId}, cọc được bảo lưu 3 tháng cho lần đặt sau.`;
    if (!a.payee) return `Đã hủy đơn ${a.orderId}.`;
    // Đơn đã hủy rồi nên lỗi ở bước lưu tài khoản không được báo thành "hủy thất bại".
    try {
      const refunds = (await paymentApi.listByBooking(bookingId)).filter((p) => p.paymentType === 'REFUND' && p.status === 'PENDING');
      for (const r of refunds) await paymentApi.updatePayee(r.id, a.payee);
      return `Đã hủy đơn ${a.orderId}, tiền hoàn sẽ chuyển vào tài khoản bạn vừa nhập.`;
    } catch {
      return `Đã hủy đơn ${a.orderId}. Chưa lưu được tài khoản nhận tiền, mở lại đơn để nhập.`;
    }
  },
  RESCHEDULE: async (a: Extract<AppAction, { type: 'RESCHEDULE' }>) => {
    await rescheduleRequestApi.requestMoving(bookingIdOf(a.orderId), `${a.newDate}T${a.newSlot}:00`, a.reason);
    const when = `${a.newSlot} ngày ${a.newDate.split('-').reverse().join('/')}`;
    return `Đã gửi yêu cầu dời lịch sang ${when}. Lịch cũ giữ nguyên tới khi điều phối duyệt.`;
  },
};
