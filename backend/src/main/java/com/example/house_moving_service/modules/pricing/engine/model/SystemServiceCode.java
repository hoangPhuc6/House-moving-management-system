package com.example.house_moving_service.modules.pricing.engine.model;

/**
 * Mã các dịch vụ hệ thống engine tự cộng (services.code). Gán bằng migration, không đổi qua API.
 */
public enum SystemServiceCode {
    /** Nhân viên bốc xếp, giá 1 người cho cả chuyến. */
    LABOR,
    /** Ngoài giờ bốc xếp, giá 1 người·giờ. */
    LABOR_OVERTIME,
    /** Phí chờ khách, giá 1 giờ. */
    WAIT_FEE,
    /** Phụ phí lầu khiêng bộ, giá 1 lầu. Đã tắt, engine không tính nữa (nhân công tính theo giờ); giữ mã cho dữ liệu cũ. */
    SURCHARGE_STAIRS,
    /** Phụ phí hẻm khiêng bộ, giá 1 đoạn 50 m. Đã tắt, engine không tính nữa (nhân công tính theo giờ); giữ mã cho dữ liệu cũ. */
    SURCHARGE_DEEP_ALLEY
}
