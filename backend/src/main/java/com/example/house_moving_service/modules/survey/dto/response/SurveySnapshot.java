package com.example.house_moving_service.modules.survey.dto.response;

import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Bản sao chỉ đọc của một lần khảo sát, trả cho module khác (báo giá, vận chuyển) qua SurveyLookupService.
 *
 * @param surveyorUserId users.id người khảo sát; null khi chưa phân người
 * @param itemCount      số món đồ trong danh sách đồ của lần này
 */
@Builder
public record SurveySnapshot(
        Integer id,
        Integer bookingId,
        SurveyMethod surveyMethod,
        SurveyStatus status,
        LocalDate surveyDate,
        String timeSlotLabel,
        Long surveyorUserId,
        String surveyorName,
        long itemCount,
        LocalDateTime createdAt
) {
}
