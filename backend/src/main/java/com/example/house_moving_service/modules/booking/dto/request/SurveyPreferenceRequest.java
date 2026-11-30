package com.example.house_moving_service.modules.booking.dto.request;

import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * Hình thức và lịch khảo sát khách chọn lúc đặt đơn trọn gói; phần khảo sát tạo hồ sơ khảo sát từ thông tin này.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SurveyPreferenceRequest {

    @NotNull(message = "Hình thức khảo sát không được để trống")
    private SurveyMethod method;

    // Ngày và khung giờ hẹn (video call, khảo sát tận nơi); phần khảo sát kiểm hợp lệ
    private LocalDate date;

    private Integer timeSlotId;
}
