package com.example.house_moving_service.modules.scheduling.dto;

import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Công của một nhân viên trên một chuyến đã bàn giao.
 *
 * @param staffId         staff.id
 * @param replacedMidTrip bị thay sau khi chuyến đã bắt đầu làm (phân công CANCELLED nhưng có làm một phần)
 * @param hours           giờ làm theo báo giá đang có hiệu lực: Leader khai giờ khi quyết toán thì là giờ đó, không thì
 *                        giờ dự kiến; null nếu đơn không có báo giá
 */
public record TripWork(Integer scheduleId, String bookingCode, Long staffId, StaffAssignmentRole role,
                       boolean replacedMidTrip, LocalDateTime handedOverAt, BigDecimal hours) {
}
