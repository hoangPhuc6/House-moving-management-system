import type { Tone } from '@/components/ui';
import type { BookingStatus, CancelMode, SurveyMethod, SurveyStatus } from '@/features/customer/services/types';

/** Nhãn trạng thái đơn theo góc nhìn khách (bookings.status của schema v4). */
export const BOOKING_STATUS: Record<BookingStatus, { label: string; tone: Tone; hint: string }> = {
  NEW_PENDING_SURVEY: { label: 'Chờ khảo sát', tone: 'info', hint: 'Điều phối viên sẽ phân chuyên viên khảo sát theo lịch bạn chọn.' },
  PENDING_REVIEW: { label: 'Chờ duyệt xe', tone: 'info', hint: 'Điều phối viên đang kiểm tra còn xe & người cho khung giờ bạn chọn.' },
  SURVEYED_PENDING_CONFIRM: { label: 'Đã có báo giá', tone: 'brand', hint: 'Báo giá đã gửi. Chuyển cọc qua QR là chấp nhận báo giá.' },
  QUOTED_PENDING_SCHEDULE: { label: 'Đã cọc, chờ xếp xe', tone: 'info', hint: 'Đã nhận cọc. Điều phối viên đang xếp xe và người.' },
  ASSIGNED: { label: 'Đã xếp xe', tone: 'success', hint: 'Xe và đội ngũ đã sẵn sàng cho ngày chuyển.' },
  IN_TRANSIT: { label: 'Đang vận chuyển', tone: 'brand', hint: 'Đội ngũ đang thực hiện chuyến chuyển nhà.' },
  PENDING_PAYMENT_OR_CLAIM: { label: 'Chờ thanh toán', tone: 'warning', hint: 'Đã bàn giao. Vui lòng xác nhận quyết toán và thanh toán phần còn lại.' },
  COMPLETED: { label: 'Hoàn tất', tone: 'success', hint: 'Đơn đã hoàn tất. Cảm ơn bạn đã sử dụng MoveFlow.' },
  CANCELLED: { label: 'Đã hủy', tone: 'danger', hint: 'Đơn đã hủy.' },
  EXPIRED: { label: 'Hết hạn', tone: 'neutral', hint: 'Báo giá quá hạn mà chưa đặt cọc nên đơn đã hết hạn.' },
};

export const CLOSED_STATUSES: BookingStatus[] = ['COMPLETED', 'CANCELLED', 'EXPIRED'];

export const isOpenBooking = (s: BookingStatus): boolean => !CLOSED_STATUSES.includes(s);

/** Khách hủy được từ lúc đặt tới trước khi xe chạy (CancelModePolicy.CUSTOMER_CANCELLABLE). */
export const CUSTOMER_CANCELLABLE: BookingStatus[] = [
  'NEW_PENDING_SURVEY',
  'PENDING_REVIEW',
  'SURVEYED_PENDING_CONFIRM',
  'QUOTED_PENDING_SCHEDULE',
  'ASSIGNED',
];

/** Đã cọc: hủy có thể mất cọc nếu sát giờ chuyển. */
export const DEPOSITED_STATUSES: BookingStatus[] = ['QUOTED_PENDING_SCHEDULE', 'ASSIGNED'];

export const CANCEL_MODE_LABEL: Record<CancelMode, string> = {
  REFUND_FULL: 'Hoàn đủ tiền cọc',
  REFUND_PARTIAL: 'Hoàn một phần tiền cọc',
  FORFEIT: 'Không hoàn tiền cọc',
  HOLD: 'Bảo lưu cọc 3 tháng',
};

export const SURVEY_METHOD_LABEL: Record<SurveyMethod, string> = {
  PHOTO: 'Gửi ảnh / video',
  VIDEO_CALL: 'Video Call',
  ON_SITE: 'Trực tiếp tận nơi',
};

export const SURVEY_STATUS: Record<SurveyStatus, { label: string; tone: Tone }> = {
  PENDING: { label: 'Chờ phân chuyên viên', tone: 'info' },
  ASSIGNED: { label: 'Đã phân chuyên viên', tone: 'brand' },
  SUBMITTED: { label: 'Đã khảo sát', tone: 'success' },
  CANCELLED: { label: 'Đã hủy', tone: 'neutral' },
};

/** "2026-12-10T07:00:00" → "10/12/2026 07:00" */
export const formatDateTime = (iso: string | null | undefined): string => {
  if (!iso) return '—';
  const [date = '', time = ''] = iso.split('T');
  const dmy = date.split('-').reverse().join('/');
  return time ? `${dmy} ${time.slice(0, 5)}` : dmy;
};

export const formatDate = (iso: string | null | undefined): string => (iso ? iso.slice(0, 10).split('-').reverse().join('/') : '—');
