package com.example.house_moving_service.modules.booking.enums;

/** Loại nhà ở điểm đi / điểm đến (booking_routes.pickup_house_type, dropoff_house_type). */
public enum HouseType {
    /** Nhà mặt tiền, xe đỗ sát cửa. */
    GROUND_FLOOR,
    /** Chung cư, thang máy hoặc thang bộ. */
    APARTMENT,
    /** Hẻm sâu, phải trung chuyển bằng xe đẩy. */
    DEEP_ALLEY
}
