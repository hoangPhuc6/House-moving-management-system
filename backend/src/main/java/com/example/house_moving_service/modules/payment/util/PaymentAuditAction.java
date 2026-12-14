package com.example.house_moving_service.modules.payment.util;

/** Mã thao tác của phần thanh toán ghi vào booking_audit_logs.action (cùng kiểu BookingAuditAction). */
public final class PaymentAuditAction {

    /** Đã nhận cọc (SePay tự xác nhận hoặc Admin xác nhận tay), đơn chuyển QUOTED_PENDING_SCHEDULE. */
    public static final String DEPOSIT_CONFIRMED = "DEPOSIT_CONFIRMED";

    private PaymentAuditAction() {
    }
}
