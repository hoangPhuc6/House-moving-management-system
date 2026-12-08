package com.example.house_moving_service.modules.payment.enums;

public enum PaymentType {
    DEPOSIT,
    /**
     * Không có trong schema v4 (payment_type chỉ còn DEPOSIT / FINAL / REFUND).
     * Còn giữ vì FieldSurchargeServiceImpl (bảng booking_surcharges cũ) vẫn dùng;
     * xóa cùng lúc D-04 bỏ BookingSurcharge.
     */
    @Deprecated
    PARTIAL,
    FINAL,
    REFUND
}
