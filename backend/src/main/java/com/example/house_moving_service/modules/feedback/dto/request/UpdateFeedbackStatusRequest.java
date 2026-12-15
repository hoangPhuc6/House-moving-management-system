package com.example.house_moving_service.modules.feedback.dto.request;

import com.example.house_moving_service.modules.feedback.enums.FeedbackStatus;
import jakarta.validation.constraints.NotNull;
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
public class UpdateFeedbackStatusRequest {

    @NotNull(message = "Trạng thái không được để trống (VISIBLE / HIDDEN)")
    private FeedbackStatus status;
}
