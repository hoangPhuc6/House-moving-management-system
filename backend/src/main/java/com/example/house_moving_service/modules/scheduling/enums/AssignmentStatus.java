package com.example.house_moving_service.modules.scheduling.enums;

/**
 * Trạng thái dòng phân công xe / người (schema v4). CANCELLED = bị thay (đổi người, xe hỏng, đơn hủy);
 * xong việc suy từ bookings.status và field_stage, không lưu ở đây.
 */
public enum AssignmentStatus {
    ASSIGNED,
    CANCELLED
}
