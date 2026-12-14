package com.example.house_moving_service.modules.scheduling.enums;

/**
 * Trạng thái xe theo schema v4: chỉ còn đang dùng / ngừng dùng. Xe bận (đang chạy chuyến) suy từ lịch gán;
 * xe bảo dưỡng / sửa chữa suy từ resource_downtimes.
 */
public enum VehicleStatus {
    ACTIVE,
    INACTIVE
}
