package com.example.house_moving_service.modules.payment.util;

/** Mã thao tác của phần thanh toán ghi vào booking_audit_logs.action (cùng kiểu BookingAuditAction). */
public final class PaymentAuditAction {

    /** Đã nhận cọc (SePay tự xác nhận hoặc Admin xác nhận tay), đơn chuyển QUOTED_PENDING_SCHEDULE. */
    public static final String DEPOSIT_CONFIRMED = "DEPOSIT_CONFIRMED";

    /** Đã nhận một khoản thanh toán cuối (Admin ghi thu hoặc xác nhận phiếu FINAL). */
    public static final String FINAL_PAYMENT_CONFIRMED = "FINAL_PAYMENT_CONFIRMED";

    /** Đã thu đủ và phiếu vật tư đã trả kho (TRUCK_ONLY không cần phiếu), đơn chuyển COMPLETED. */
    public static final String BOOKING_COMPLETED = "BOOKING_COMPLETED";

    /** Hủy đơn đã cọc: tạo phiếu hoàn cọc (REFUND, PENDING) chờ Admin chuyển tiền cho khách. */
    public static final String DEPOSIT_REFUND_CREATED = "DEPOSIT_REFUND_CREATED";

    /** Hủy đơn đã cọc mà mất cọc (FORFEIT), không hoàn. */
    public static final String DEPOSIT_FORFEITED = "DEPOSIT_FORFEITED";

    private PaymentAuditAction() {
    }
}
