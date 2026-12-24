package com.example.house_moving_service.modules.survey.dto.request;

import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/** Khách đổi hình thức, ngày và khung giờ khảo sát (chỉ khi chưa phân người). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CustomerRescheduleSurveyRequest {

    // Trống = giữ hình thức đang chọn
    private SurveyMethod surveyMethod;

    // Ngày và khung giờ bắt buộc khi hình thức (sau khi đổi) là VIDEO_CALL / ON_SITE; PHOTO thì bỏ qua
    private LocalDate surveyDate;

    private Integer timeSlotId;

    // Không bắt buộc
    @Size(max = 500, message = "Lý do tối đa 500 ký tự")
    private String reason;
}
