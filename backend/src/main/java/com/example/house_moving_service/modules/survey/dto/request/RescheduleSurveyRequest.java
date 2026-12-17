package com.example.house_moving_service.modules.survey.dto.request;

import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/** Điều phối đổi lịch hẹn, hình thức hoặc người khảo sát khi khảo sát còn PENDING / ASSIGNED. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RescheduleSurveyRequest {

    // Bắt buộc khi hình thức (sau khi đổi) là VIDEO_CALL / ON_SITE; PHOTO bỏ qua
    private LocalDate surveyDate;

    private Integer timeSlotId;

    // null = giữ người khảo sát hiện tại
    private Long staffId;

    // Ghi chú phân công khi đổi người; null = để trống
    @Size(max = 1000, message = "Ghi chú phân công tối đa 1000 ký tự")
    private String assignNote;

    // null = giữ phương thức hiện tại
    private SurveyMethod surveyMethod;

    @NotBlank(message = "Lý do đổi lịch không được để trống")
    @Size(max = 500, message = "Lý do tối đa 500 ký tự")
    private String reason;
}
