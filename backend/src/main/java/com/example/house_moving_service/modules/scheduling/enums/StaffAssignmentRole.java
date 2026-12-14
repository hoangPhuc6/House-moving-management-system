package com.example.house_moving_service.modules.scheduling.enums;

/**
 * Vai trò trong chuyến (trip_role của schema v4). Leader không phải vai trò riêng mà là cờ is_leader trên một dòng
 * phân công (mặc định tài xế xe lớn nhất).
 */
public enum StaffAssignmentRole {
    DRIVER,
    LOADER
}
