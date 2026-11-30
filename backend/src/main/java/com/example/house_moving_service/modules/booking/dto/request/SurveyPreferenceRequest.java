package com.example.house_moving_service.modules.booking.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * Hình thức và lịch khảo sát khách chọn lúc đặt đơn trọn gói; phần khảo sát tạo hồ sơ khảo sát từ thông tin này.
 * Hình thức để dạng chuỗi vì enum hình thức khảo sát của phần khảo sát chưa theo schema mới.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SurveyPreferenceRequest {

    public static final String PHOTO = "PHOTO";
    public static final String VIDEO_CALL = "VIDEO_CALL";
    public static final String ON_SITE = "ON_SITE";

    // TODO(M4): đổi sang enum hình thức khảo sát khi phần khảo sát cập nhật SurveyMethod (PHOTO, VIDEO_CALL, ON_SITE)
    @NotBlank(message = "Hình thức khảo sát không được để trống")
    @Pattern(regexp = "PHOTO|VIDEO_CALL|ON_SITE", message = "Hình thức khảo sát phải là PHOTO, VIDEO_CALL hoặc ON_SITE")
    private String method;

    // Ngày và khung giờ hẹn (video call, khảo sát tận nơi); phần khảo sát kiểm hợp lệ
    private LocalDate date;

    private Integer timeSlotId;
}
