package com.example.house_moving_service.modules.scheduling.util;

/**
 * Mã thao tác của phần vận chuyển ghi vào booking_audit_logs.action (cùng kiểu BookingAuditAction của phần đặt đơn).
 */
public final class MovingAuditAction {

    /** Leader bắt đầu đồng hồ chờ khách. */
    public static final String WAIT_STARTED = "WAIT_STARTED";
    /** Leader dừng đồng hồ chờ khách, phí chờ được tính lại theo tổng số phút. */
    public static final String WAIT_STOPPED = "WAIT_STOPPED";
    /** Leader gửi quyết toán sau khi giao (dấu vết để khách xác nhận được). */
    public static final String SETTLEMENT_SENT = "SETTLEMENT_SENT";
    /** Khách xác nhận quyết toán: bàn giao xong, bắt đầu tính hạn khiếu nại. */
    public static final String SETTLEMENT_CONFIRMED = "SETTLEMENT_CONFIRMED";
    /** Tiền tố nhật ký Leader chuyển bước hiện trường, ví dụ FIELD_STAGE:MOVING. */
    public static final String FIELD_STAGE_PREFIX = "FIELD_STAGE:";

    private MovingAuditAction() {
    }
}
