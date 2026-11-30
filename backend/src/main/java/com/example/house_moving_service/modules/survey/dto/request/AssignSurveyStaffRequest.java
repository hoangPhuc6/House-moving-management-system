package com.example.house_moving_service.modules.survey.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Phân công / đổi người khảo sát; ngày và khung giờ giữ nguyên. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AssignSurveyStaffRequest {

    @NotNull(message = "Nhân viên khảo sát không được để trống")
    private Long staffId;

    // Ghi chú gửi người khảo sát (assign_note), ví dụ "Khách dặn gọi trước 30 phút"
    @Size(max = 1000, message = "Ghi chú phân công tối đa 1000 ký tự")
    private String note;
}
