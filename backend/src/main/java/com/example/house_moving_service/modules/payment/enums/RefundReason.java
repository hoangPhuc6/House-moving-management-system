package com.example.house_moving_service.modules.payment.enums;

/** Vì sao trả tiền lại cho khách (payments.refund_reason, chỉ phiếu REFUND). */
public enum RefundReason {
    /** Hủy đơn đã cọc. */
    DEPOSIT_CANCEL,
    /** Bồi thường khiếu nại đã duyệt. */
    CLAIM,
    /** Khách trả nhiều hơn số phải trả của đơn. */
    OVERPAID,
    /** Tiền khách chuyển vào nhưng công ty không nhận (chuyển trùng, sai đơn, đơn đã hết hạn...). */
    TRANSFER_RETURNED,
    /** Nhân viên tự lập phiếu. */
    OTHER
}
