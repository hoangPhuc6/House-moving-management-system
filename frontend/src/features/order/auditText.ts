import { FIELD_STAGE_LABEL, FIELD_STAGE_LOG_LABEL } from '@/constants/order';
import type { FieldStage, StaffMember } from '@/types';

/**
 * Câu hiển thị cho nhật ký đơn / thông báo. Backend ghi action bằng mã cố định (SURVEYOR_ASSIGNED...); mọi chỗ
 * hiện nhật ký phải đi qua đây. Dữ liệu gốc giữ nguyên mã vì code khác so theo mã.
 */
const ACTION_LABEL: Record<string, string> = {
  // Đặt đơn
  CREATE: 'Đã tạo đơn',
  CANCELLED: 'Đơn đã hủy',
  REVIEW_APPROVED: 'Đơn thuê xe đã được duyệt',
  REVIEW_REJECTED: 'Đơn thuê xe bị từ chối',
  STATUS_CHANGED: 'Đơn đổi trạng thái',
  // Khảo sát
  SURVEY_CREATED: 'Đã tạo lịch khảo sát',
  SURVEYOR_ASSIGNED: 'Đã phân người khảo sát',
  SURVEYOR_UNASSIGNED: 'Đang phân lại người khảo sát',
  SURVEY_RESCHEDULED: 'Đã đổi lịch khảo sát',
  SURVEY_CANCELLED: 'Đã hủy lịch khảo sát',
  SURVEY_FAILED: 'Khảo sát chưa thực hiện được, cần hẹn lại',
  SURVEY_RESURVEY: 'Đơn cần khảo sát lại',
  SURVEY_SUBMITTED: 'Đã có kết quả khảo sát',
  // Báo giá
  QUOTE_SENT: 'Đã gửi báo giá',
  QUOTE_REVISED: 'Có báo giá điều chỉnh',
  QUOTE_ACCEPTED: 'Báo giá đã được chấp nhận',
  QUOTE_REJECTED: 'Báo giá bị từ chối',
  SLOT_FULL: 'Khung giờ đã kín, cần đổi giờ đi',
  QUOTE_EXPIRED: 'Báo giá đã hết hạn',
  FINAL_AMOUNT_SET: 'Đã chốt giá',
  // Thanh toán
  DEPOSIT_CONFIRMED: 'Đã nhận tiền cọc',
  DEPOSIT_PARTIAL: 'Đã nhận một phần tiền cọc',
  FINAL_PAYMENT_CONFIRMED: 'Đã nhận thanh toán',
  BOOKING_COMPLETED: 'Đơn đã hoàn tất',
  DEPOSIT_REFUND_CREATED: 'Đã lập phiếu hoàn cọc',
  REFUND_CREATED: 'Đã lập phiếu trả tiền khách',
  REFUND_PAYEE_UPDATED: 'Đã cập nhật tài khoản nhận tiền',
  REFUND_PAID: 'Đã chuyển tiền cho khách',
  REFUND_REJECTED: 'Đã hủy phiếu trả tiền',
  DEPOSIT_FORFEITED: 'Không hoàn cọc',
  DEPOSIT_HELD: 'Đã bảo lưu cọc cho lần đặt sau',
  // Vận chuyển
  SCHEDULE_CREATED: 'Đã lập lịch vận chuyển',
  SCHEDULE_RESCHEDULED: 'Đã dời lịch vận chuyển',
  RESCHEDULE_REQUESTED: 'Khách xin đổi lịch, chờ duyệt',
  RESCHEDULE_WITHDRAWN: 'Khách đã rút yêu cầu đổi lịch',
  RESCHEDULE_REJECTED: 'Yêu cầu đổi lịch không được duyệt',
  ROUTE_DISTANCE_CONFIRMED: 'Đã chốt lại quãng đường',
  TEAM_CHANGED: 'Đã thay đổi xe hoặc đội',
  TEAM_ASSIGNED: 'Đã xếp đủ xe và đội',
  TEAM_INCOMPLETE: 'Đội chưa đủ, cần xếp lại',
  WAIT_STARTED: 'Đội xe đang chờ, bắt đầu tính giờ chờ',
  WAIT_STOPPED: 'Đã dừng tính giờ chờ',
  SETTLEMENT_SENT: 'Đã gửi quyết toán, chờ xác nhận',
  SETTLEMENT_CONFIRMED: 'Quyết toán đã được xác nhận',
  VEHICLE_INCIDENT_REPORTED: 'Xe gặp sự cố',
  VEHICLE_INCIDENT_RESOLVED: 'Đã xử lý sự cố xe',
  // Khiếu nại
  CLAIM_CREATED: 'Đã gửi khiếu nại',
  CLAIM_EVIDENCE_ADDED: 'Đã bổ sung bằng chứng khiếu nại',
  CLAIM_INVESTIGATING: 'Đang xử lý khiếu nại',
  CLAIM_PROPOSED: 'Đã đề xuất mức bồi thường',
  CLAIM_RETURNED: 'Admin trả lại đề xuất bồi thường',
  CLAIM_APPROVED: 'Đã duyệt bồi thường',
  CLAIM_REJECTED: 'Khiếu nại bị từ chối',
  // Đánh giá
  FEEDBACK_CREATED: 'Khách đã đánh giá đơn',
  FEEDBACK_HIDDEN: 'Đánh giá đã được ẩn khỏi trang chủ',
  FEEDBACK_SHOWN: 'Đánh giá đã hiện lại trên trang chủ',
};

/** Nhật ký riêng của chuyến (API của đội xe) dùng bộ tag khác, CREATE ở đây là lập chuyến chứ không phải tạo đơn. */
const TRIP_TAG_LABEL: Record<string, string> = {
  CREATE: 'Đã lập lịch chuyến',
  ASSIGN_VEHICLE: 'Đã xếp xe cho chuyến',
  ASSIGN_STAFF: 'Đã xếp người cho chuyến',
  RESCHEDULE: 'Chuyến đổi giờ',
  CANCEL: 'Chuyến đã hủy',
  START: 'Chuyến đã bắt đầu',
  COMPLETE: 'Chuyến đã hoàn tất',
  VEHICLE_INCIDENT: 'Xe gặp sự cố',
  VEHICLE_INCIDENT_RESOLVED: 'Đã xử lý sự cố xe',
};

const STAGE_PREFIX = 'FIELD_STAGE:';
const isCode = (s: string) => /^[A-Z][A-Z0-9_:]+$/.test(s);

/** Mã lạ (backend thêm mà chưa khai ở đây) hiện "Đơn có cập nhật mới", không để lộ mã. Câu tiếng Việt giữ nguyên. */
export const auditTitle = (action: string): string => {
  if (action.startsWith(STAGE_PREFIX)) return FIELD_STAGE_LOG_LABEL[action.slice(STAGE_PREFIX.length) as FieldStage] ?? 'Cập nhật tiến độ chuyến';
  return ACTION_LABEL[action] ?? (action && !isCode(action) ? action : 'Đơn có cập nhật mới');
};

export const tripLogTitle = (tag: string | null | undefined): string => TRIP_TAG_LABEL[tag ?? ''] ?? 'Chuyến có cập nhật mới';

const WORDS: Record<string, string> = { ...FIELD_STAGE_LABEL, DRIVER: 'tài xế', LOADER: 'bốc xếp', PHOTO: 'qua ảnh', VIDEO_CALL: 'video call', ON_SITE: 'tận nơi', VISIBLE: 'đang hiện', HIDDEN: 'đang ẩn' };
const WORDS_RE = new RegExp(`\\b(${Object.keys(WORDS).join('|')})\\b`, 'g');

/** Phần chi tiết: thay mã còn sót (bước chuyến, vai trò, hình thức khảo sát) và "user#7" bằng tên nhân viên. */
export const auditDetail = (detail: string, staff: StaffMember[] = []): string =>
  detail
    .replace(WORDS_RE, (w) => WORDS[w] ?? w)
    .replace(/user#(\d+)/g, (_, id: string) => staff.find((s) => s.userId === `u${id}`)?.name ?? `nhân viên #${id}`);
