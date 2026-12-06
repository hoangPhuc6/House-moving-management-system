package com.example.house_moving_service.modules.identity.enums;

/**
 * Mã vai trò theo bảng roles của schema v4 (V2__seed.sql).
 * COORDINATOR thay cho DISPATCHER cũ, STAFF (khảo sát, vận chuyển, trưởng nhóm) thay cho MOVER cũ.
 */
public enum RoleCode {
    ADMIN,
    COORDINATOR,
    STAFF,
    CUSTOMER
}
