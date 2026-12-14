package com.example.house_moving_service.modules.scheduling.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

/**
 * Nhân viên hiện trường (role STAFF) và tình trạng rảnh trong khung giờ; busyReason = MOVING (chuyến khác),
 * LEAVE (lịch nghỉ) hoặc SURVEY (lịch khảo sát) khi bận. licenseClass null = không lái được xe tải.
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MovingStaffAvailabilityResponse(
        Long userId,
        Long staffId,
        String staffCode,
        String fullName,
        String licenseClass,
        boolean available,
        String busyReason
) {
    public static final String BUSY_MOVING = "MOVING";
    public static final String BUSY_LEAVE = "LEAVE";
    public static final String BUSY_SURVEY = "SURVEY";
}
