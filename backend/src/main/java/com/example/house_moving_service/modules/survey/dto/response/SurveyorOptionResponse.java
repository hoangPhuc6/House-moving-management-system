package com.example.house_moving_service.modules.survey.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Một người để Điều phối chọn đi khảo sát (staff đang làm, vai trò STAFF), kèm số khảo sát qua ảnh đang giữ. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SurveyorOptionResponse {

    // users.id: dùng làm staffId khi phân người
    private Long userId;
    private String staffCode;
    private String fullName;

    // Số khảo sát qua ảnh đang được phân cho người này mà chưa nộp
    private long photoSurveysHeld;
}
