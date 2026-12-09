package com.example.house_moving_service.modules.scheduling.util;

/**
 * Mã thao tác của phần vận chuyển ghi vào booking_audit_logs.action (cùng kiểu BookingAuditAction của phần đặt đơn).
 */
public final class MovingAuditAction {

    /** Leader bắt đầu đồng hồ chờ khách. */
    public static final String WAIT_STARTED = "WAIT_STARTED";
    /** Leader dừng đồng hồ chờ khách, phí chờ được tính lại theo tổng số phút. */
    public static final String WAIT_STOPPED = "WAIT_STOPPED";

    private MovingAuditAction() {
    }
}
