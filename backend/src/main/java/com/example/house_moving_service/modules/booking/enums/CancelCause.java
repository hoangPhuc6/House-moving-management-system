package com.example.house_moving_service.modules.booking.enums;

/** Nguyên nhân Điều phối / Admin hủy đơn; hệ thống suy ra loại hủy (cancel_mode) từ nguyên nhân và việc đã cọc. */
public enum CancelCause {
    /** Hủy theo yêu cầu khách (khách gọi hotline...): tính như khách tự hủy. */
    CUSTOMER_REQUEST,
    /**
     * Khách khai sai thông tin, không đồng ý báo giá mới: đã cọc thì hoàn một phần (REFUND_PARTIAL). Chỉ khi khách tự
     * khai (khảo sát PHOTO / VIDEO_CALL); khảo sát ON_SITE đo sai thì công ty chịu, đơn thuê xe không có căn cứ → 4009.
     */
    CUSTOMER_FAULT,
    /** Công ty hủy (xe hỏng, thiếu người, thời tiết...): đã cọc thì hoàn đủ (REFUND_FULL). */
    COMPANY
}
