package com.example.house_moving_service.modules.booking.enums;

/**
 * Trạng thái đơn (bookings.status). Chỉ đổi ở các bước ngoặt của đơn; bước nhỏ bên trong lấy từ bảng con
 * (booking_surveys.status, quotations.status, payments.status, material_slips.status, moving_schedules.field_stage),
 * không thêm giá trị vào enum này.
 *
 * <p>Đơn trọn gói bắt đầu ở {@link #NEW_PENDING_SURVEY}, đơn chỉ thuê xe bắt đầu ở {@link #PENDING_REVIEW}.
 */
public enum BookingStatus {
    /** Đơn trọn gói mới, chờ khảo sát. Khách đặt đơn. Bước con: booking_surveys.status. */
    NEW_PENDING_SURVEY,
    /** Đơn chỉ thuê xe mới, chờ Điều phối xác nhận còn xe và người. Khách đặt đơn. */
    PENDING_REVIEW,
    /** Đã gửi báo giá, chờ khách chốt và cọc. Gửi báo giá đầu tiên. Bước con: báo giá mới nhất, cọc PENDING. */
    SURVEYED_PENDING_CONFIRM,
    /** Đã cọc, chờ điều phối xếp xe và người. Dòng cọc chuyển SUCCESS. */
    QUOTED_PENDING_SCHEDULE,
    /** Đã gán xe và đội. Điều phối gán nguồn lực. Bước con: field_stage NOT_STARTED / MATERIALS_PICKED. */
    ASSIGNED,
    /** Đang vận chuyển. field_stage chuyển WORKING. */
    IN_TRANSIT,
    /** Đã bàn giao, chờ quyết toán hoặc đang khiếu nại. field_stage chuyển HANDED_OVER. */
    PENDING_PAYMENT_OR_CLAIM,
    /** Hoàn tất: đã thu đủ tiền và phiếu vật tư đã trả kho. */
    COMPLETED,
    /** Khách hoặc công ty hủy; tiền cọc xử lý theo bookings.cancel_mode. */
    CANCELLED,
    /** Báo giá quá hạn mà khách chưa chấp nhận. */
    EXPIRED
}
