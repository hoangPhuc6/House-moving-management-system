package com.example.house_moving_service.modules.scheduling.enums;

public enum RescheduleRequestStatus {
    PENDING,
    APPROVED,
    REJECTED,
    /** Khách rút lại, hoặc đơn bị hủy. */
    CANCELLED
}
