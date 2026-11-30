package com.example.house_moving_service.modules.survey.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Một món đồ trong danh sách đồ của lần khảo sát (survey_items). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SurveyItemResponse {

    private Integer id;
    private String itemName;
    private Integer quantity;
    private Boolean isFragile;
    private Boolean disassemblyRequired;
    private String note;

    // Đội vận chuyển ghi lúc bốc / sau khi giao; null = chưa kiểm
    private String pickupCondition;
    private String dropoffCondition;
}
