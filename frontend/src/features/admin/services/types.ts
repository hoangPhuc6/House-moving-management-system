import type { DiscountType, ServiceMode } from '@/features/customer/services/types';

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
