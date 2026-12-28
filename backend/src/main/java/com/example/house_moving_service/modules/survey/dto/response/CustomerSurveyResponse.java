package com.example.house_moving_service.modules.survey.dto.response;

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
 * Lần khảo sát khách hàng được xem. Không có ghi chú nội bộ (ghi chú phân công), số điện thoại nhân viên; ảnh xem qua
 * API ảnh khảo sát của khách.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CustomerSurveyResponse {

    private Integer id;
    private SurveyMethod surveyMethod;
    private SurveyStatus status;

    // null khi lịch chưa xếp ngày / khung giờ
    private LocalDate surveyDate;
    private String timeSlotLabel;

    // null khi chưa phân công nhân viên
    private String staffName;

    // Số ảnh, video của lần khảo sát (khách gửi và người khảo sát chụp)
    private long attachmentCount;

    // Khách xin đổi ngày và khung giờ được không (chưa nộp kết quả, hình thức có lịch hẹn)
    private boolean canReschedule;

    // Khách xin đổi hình thức khảo sát được không (chưa nộp kết quả)
    private boolean canChangeMethod;

    // Khách tự gửi ảnh được không (qua ảnh / gọi video, khảo sát còn mở)
    private boolean canUploadPhotos;

    // Danh sách đồ là căn cứ của báo giá; chỉ có khi người khảo sát đã nộp kết quả
    private List<SurveyItemResponse> items;

    private LocalDateTime createdAt;
}
