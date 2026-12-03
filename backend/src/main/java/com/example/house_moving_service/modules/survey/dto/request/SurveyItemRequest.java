package com.example.house_moving_service.modules.survey.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Một món đồ người khảo sát ghi vào danh sách đồ (survey_items). Không có giá: giá do phần báo giá lập. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SurveyItemRequest {

    @NotBlank(message = "Tên đồ đạc không được để trống")
    @Size(max = 255, message = "Tên đồ đạc tối đa 255 ký tự")
    private String itemName;

    @NotNull(message = "Số lượng không được để trống")
    @Min(value = 1, message = "Số lượng phải từ 1 trở lên")
    private Integer quantity;

    // null → false
    private Boolean isFragile;
    private Boolean disassemblyRequired;

    @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
    private String note;
}
