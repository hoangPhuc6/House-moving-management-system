package com.example.house_moving_service.modules.booking.util;

/**
 * Mã thao tác cố định ghi vào booking_audit_logs.action. Code chỉ so theo mã, không so câu chữ hiển thị (detail).
 *
 * <p>Đây là các mã của phần đặt đơn. Module khác khai báo mã của mình theo cùng kiểu, ví dụ trong tài liệu mô tả DB:
 * SURVEYOR_ASSIGNED, SURVEY_SUBMITTED, QUOTE_SENT, QUOTE_ACCEPTED, DEPOSIT_CONFIRMED, FIELD_STAGE:&lt;bước&gt;.
 */
public final class BookingAuditAction {

    /** Khách đặt đơn. */
    public static final String CREATE = "CREATE";
    /** Khách, Điều phối hoặc Admin hủy đơn. */
    public static final String CANCELLED = "CANCELLED";
    /** Điều phối duyệt đơn chỉ thuê xe (còn xe và người). */
    public static final String REVIEW_APPROVED = "REVIEW_APPROVED";
    /** Điều phối từ chối đơn chỉ thuê xe. */
    public static final String REVIEW_REJECTED = "REVIEW_REJECTED";
    /** Báo giá quá hạn mà khách chưa chấp nhận, đơn chuyển EXPIRED (hệ thống làm). */
    public static final String QUOTE_EXPIRED = "QUOTE_EXPIRED";
    /** Giá đã chốt của đơn (final_amount) được ghi khi một báo giá chuyển ACCEPTED (phần báo giá gọi). */
    public static final String FINAL_AMOUNT_SET = "FINAL_AMOUNT_SET";
    /** Người lập báo giá chốt lại quãng đường điểm đi → điểm đến. */
    public static final String ROUTE_DISTANCE_CONFIRMED = "ROUTE_DISTANCE_CONFIRMED";
    /**
     * Mã chung khi module khác đổi trạng thái đơn qua changeStatus mà chưa có mã riêng.
     * Chủ module nên đổi sang mã của mình.
     */
    public static final String STATUS_CHANGED = "STATUS_CHANGED";

    private BookingAuditAction() {
    }
}
