package com.example.house_moving_service.modules.booking.enums;

/** Vai trò của người thao tác trên đơn (booking_audit_logs.actor_role). */
public enum ActorRole {
    CUSTOMER,
    STAFF,
    COORDINATOR,
    ADMIN,
    /** Hệ thống tự làm (job hết hạn...); actor_user_id để trống. */
    SYSTEM
}
