package com.example.house_moving_service.modules.survey.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/** Khách đổi ngày và khung giờ hẹn khảo sát (chỉ khi chưa phân người, hình thức có lịch hẹn). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CustomerRescheduleSurveyRequest {

    @NotNull(message = "Ngày khảo sát không được để trống")
    private LocalDate surveyDate;

    @NotNull(message = "Khung giờ khảo sát không được để trống")
    private Integer timeSlotId;

    // Không bắt buộc
    @Size(max = 500, message = "Lý do tối đa 500 ký tự")
    private String reason;
}
