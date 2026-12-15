package com.example.house_moving_service.modules.feedback.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateFeedbackRequest {

    @NotNull(message = "Điểm đánh giá không được để trống")
    @Min(value = 1, message = "Điểm đánh giá từ 1 đến 5")
    @Max(value = 5, message = "Điểm đánh giá từ 1 đến 5")
    private Integer rating;

    @Size(max = 2000, message = "Nhận xét tối đa 2000 ký tự")
    private String comment;
}
