package com.example.house_moving_service.modules.scheduling.dto.response;

import com.example.house_moving_service.modules.scheduling.enums.RescheduleRequestStatus;
import com.example.house_moving_service.modules.scheduling.enums.RescheduleTarget;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Yêu cầu đổi lịch của khách. target = MOVING thì đọc newStartAt; SURVEY thì đọc newSurveyMethod và lịch hẹn
 * (trống khi đổi sang khảo sát qua ảnh).
 */
@Builder
public record RescheduleRequestResponse(
        Integer id,
        Integer bookingId,
        String bookingCode,
        String contactName,
        String contactPhone,
        RescheduleTarget target,
        LocalDateTime newStartAt,
        Integer surveyId,
        SurveyMethod newSurveyMethod,
        LocalDate newSurveyDate,
        Integer newTimeSlotId,
        String newTimeSlotLabel,
        String reason,
        RescheduleRequestStatus status,
        LocalDateTime createdAt,
        LocalDateTime resolvedAt,
        String rejectReason
) {
}
