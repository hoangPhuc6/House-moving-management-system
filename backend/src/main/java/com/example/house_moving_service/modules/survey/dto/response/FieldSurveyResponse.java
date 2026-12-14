package com.example.house_moving_service.modules.survey.dto.response;

import com.example.house_moving_service.modules.booking.dto.response.BookingRouteResponse;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Chi tiết một lịch khảo sát cho người khảo sát được phân: liên hệ, lộ trình, ghi chú phân công và danh sách đồ
 * của lần khảo sát này.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FieldSurveyResponse {

    private Integer id;
    private SurveyStatus status;
    private SurveyMethod surveyMethod;
    private LocalDate surveyDate;
    private SurveyTimeSlotResponse timeSlot;
    // Ghi chú Điều phối gửi người khảo sát lúc phân
    private LocalDateTime assignedAt;
    private String assignNote;

    private FieldBookingInfo booking;
    private BookingRouteResponse route;

    // Danh sách đồ của lần khảo sát này (survey_items), theo thứ tự ghi
    private List<SurveyItemResponse> items;
}
