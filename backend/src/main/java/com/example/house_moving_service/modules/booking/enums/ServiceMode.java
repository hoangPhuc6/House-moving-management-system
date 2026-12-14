package com.example.house_moving_service.modules.booking.enums;

/** Gói dịch vụ của đơn (bookings.service_mode). */
public enum ServiceMode {
    /** Trọn gói: khảo sát, báo giá sau khảo sát, đội bốc xếp, vật tư. Đơn bắt đầu ở NEW_PENDING_SURVEY. */
    FULL_PACKAGE,
    /** Chỉ thuê xe: khách tự chọn xe, số người, số giờ thuê; Điều phối duyệt. Đơn bắt đầu ở PENDING_REVIEW. */
    TRUCK_ONLY
}
