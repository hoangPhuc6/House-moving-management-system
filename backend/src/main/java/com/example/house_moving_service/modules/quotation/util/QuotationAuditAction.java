package com.example.house_moving_service.modules.quotation.util;

/**
 * Mã thao tác của phần báo giá ghi vào booking_audit_logs.action (cùng kiểu BookingAuditAction của phần đặt đơn).
 * QUOTE_EXPIRED và FINAL_AMOUNT_SET do phần đặt đơn ghi.
 */
public final class QuotationAuditAction {

    /** Gửi báo giá (trọn gói: người khảo sát / Điều phối; thuê xe: hệ thống khi Điều phối duyệt). */
    public static final String QUOTE_SENT = "QUOTE_SENT";
    /** Trưởng nhóm lập bản phát sinh tại điểm đi hoặc bản quyết toán. */
    public static final String QUOTE_REVISED = "QUOTE_REVISED";
    /** Khách chấp nhận báo giá. */
    public static final String QUOTE_ACCEPTED = "QUOTE_ACCEPTED";
    /** Khách từ chối báo giá. */
    public static final String QUOTE_REJECTED = "QUOTE_REJECTED";

    /** Nhận cọc khi khung giờ đã bị đơn khác lấy trước: Điều phối phải gọi khách đổi giờ. */
    public static final String SLOT_FULL = "SLOT_FULL";

    private QuotationAuditAction() {
    }
}
