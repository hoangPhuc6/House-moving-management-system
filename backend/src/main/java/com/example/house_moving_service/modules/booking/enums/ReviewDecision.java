package com.example.house_moving_service.modules.booking.enums;

/** Quyết định của Điều phối với đơn chỉ thuê xe đang chờ duyệt. */
public enum ReviewDecision {
    /** Khung giờ đó còn xe và người: duyệt, hệ thống lập báo giá gửi khách. */
    APPROVE,
    /** Không đáp ứng được (hết xe, hết người...): từ chối kèm lý do, đơn bị hủy. */
    REJECT
}
