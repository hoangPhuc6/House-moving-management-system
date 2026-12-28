import type { BookingStatus, DiscountType, ServiceMode } from '@/features/customer/services/types';

export type { DiscountType, ServiceMode };

/** So với thời điểm hiện tại: chưa bắt đầu / đang chạy / đã kết thúc. */
export type VoucherPeriod = 'UPCOMING' | 'RUNNING' | 'ENDED';

/** voucher/dto/response/VoucherResponse. Ngày giờ là LocalDateTime dạng ISO không múi giờ. */
export interface VoucherResponse {
  id: number;
  code: string;
  name: string;
  description: string | null;
  discountType: DiscountType;
  discountValue: number;
  maxDiscountAmount: number | null;
  minOrderValue: number;
  /** null = áp cả hai gói. */
  serviceMode: ServiceMode | null;
  startsAt: string;
  endsAt: string;
  /** null = không giới hạn. */
  usageLimitTotal: number | null;
  usageLimitPerCustomer: number;
  isActive: boolean;
  /** Số đơn đang giữ voucher, không tính đơn CANCELLED / EXPIRED. */
  usedCount: number;
  /** Đã có lượt dùng: chỉ sửa được tên, mô tả, ngày kết thúc, giới hạn lượt. */
  locked: boolean;
  createdById: number | null;
  createdAt: string;
  updatedAt: string;
}

/** voucher/dto/request/SaveVoucherRequest (tạo và sửa dùng chung, sửa là ghi đè toàn bộ). */
export interface SaveVoucherRequest {
  code: string;
  name: string;
  description?: string;
  discountType: DiscountType;
  discountValue: number;
  maxDiscountAmount?: number;
  minOrderValue?: number;
  serviceMode?: ServiceMode;
  startsAt: string;
  endsAt: string;
  usageLimitTotal?: number;
  usageLimitPerCustomer?: number;
}

export interface VoucherFilter {
  keyword?: string;
  isActive?: boolean;
  period?: VoucherPeriod;
  /** Bắt đầu từ 0. */
  page?: number;
  size?: number;
}

// ---------- Dashboard (GET /api/v1/admin/dashboard, report/dto/response/DashboardResponse) ----------

export interface DashboardResponse {
  from: string;
  to: string;
  bookings: {
    /** Mọi đơn theo trạng thái hiện tại. */
    currentByStatus: Partial<Record<BookingStatus, number>>;
    createdInRange: number;
    /** Đơn tạo trong khoảng, theo trạng thái hiện tại của đơn đó. */
    createdByStatus: Partial<Record<BookingStatus, number>>;
  };
  revenue: {
    depositCollected: number;
    finalCollected: number;
    collected: number;
    /** Tiền hoàn đã chuyển, không gồm bồi thường. */
    refunded: number;
    compensated: number;
    net: number;
    daily: { date: string; collected: number; refunded: number; net: number }[];
  };
  receivables: {
    bookingCount: number;
    totalOutstanding: number;
    /** Đơn đã tới nơi, chờ khách xác nhận quyết toán. */
    awaitingHandoverConfirm: number;
  };
  topServices: { serviceId: number; serviceCode: string | null; serviceName: string; bookingCount: number; totalQuantity: number }[];
  feedback: {
    total: number;
    /** null khi chưa có đánh giá. */
    averageRating: number | null;
    byRating: Record<string, number>;
    hidden: number;
  };
  claims: {
    total: number;
    byStatus: Record<string, number>;
    unresolved: number;
    approvedAmount: number;
  };
}

export type FeedbackStatus = 'VISIBLE' | 'HIDDEN';

export interface FeedbackFilter {
  status?: FeedbackStatus;
  rating?: number;
  /** Bắt đầu từ 0. */
  page: number;
  size: number;
}

export interface AdminFeedback {
  id: number;
  bookingId: number;
  bookingCode: string;
  rating: number;
  comment: string | null;
  status: FeedbackStatus;
  customerId: number | null;
  customerName: string | null;
  customerDisplayName: string | null;
  createdAt: string;
}
