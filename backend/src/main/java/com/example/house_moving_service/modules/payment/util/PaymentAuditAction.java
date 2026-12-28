package com.example.house_moving_service.modules.payment.util;

/** Mã thao tác của phần thanh toán ghi vào booking_audit_logs.action (cùng kiểu BookingAuditAction). */
public final class PaymentAuditAction {

    /** Đã nhận cọc (SePay tự xác nhận hoặc Admin xác nhận tay), đơn chuyển QUOTED_PENDING_SCHEDULE. */
    public static final String DEPOSIT_CONFIRMED = "DEPOSIT_CONFIRMED";

    /** SePay báo tiền cọc về nhưng chưa đủ, chờ khách chuyển nốt. */
    public static final String DEPOSIT_PARTIAL = "DEPOSIT_PARTIAL";

    /** Đã nhận một khoản thanh toán cuối (SePay tự xác nhận, Admin ghi thu hoặc xác nhận phiếu FINAL). */
    public static final String FINAL_PAYMENT_CONFIRMED = "FINAL_PAYMENT_CONFIRMED";

    /** Đã thu đủ và phiếu vật tư đã trả kho (TRUCK_ONLY không cần phiếu), đơn chuyển COMPLETED. */
    public static final String BOOKING_COMPLETED = "BOOKING_COMPLETED";

    /** Hủy đơn đã cọc: tạo phiếu hoàn cọc (REFUND, PENDING) chờ Admin chuyển tiền cho khách. */
    public static final String DEPOSIT_REFUND_CREATED = "DEPOSIT_REFUND_CREATED";

    /** Hủy đơn đã cọc mà mất cọc (FORFEIT), không hoàn. */
    public static final String DEPOSIT_FORFEITED = "DEPOSIT_FORFEITED";

    /** Cọc được bảo lưu cho đơn sau (khách hủy sát giờ chọn bảo lưu, hoặc hủy đơn đã cọc bằng khoản bảo lưu). */
    public static final String DEPOSIT_HELD = "DEPOSIT_HELD";

    /** Tạo phiếu trả khách ngoài hoàn cọc: bồi thường, trả dư, trả lại tiền chuyển nhầm, bảo lưu. */
    public static final String REFUND_CREATED = "REFUND_CREATED";

    /** Khách hoặc nhân viên nhập tài khoản nhận tiền hoàn (không ghi số tài khoản). */
    public static final String REFUND_PAYEE_UPDATED = "REFUND_PAYEE_UPDATED";

    /** Đã chuyển tiền hoàn / bồi thường cho khách. */
    public static final String REFUND_PAID = "REFUND_PAID";

    /** Hủy phiếu hoàn, không trả khoản này. */
    public static final String REFUND_REJECTED = "REFUND_REJECTED";

    private PaymentAuditAction() {
    }
}
