package com.example.house_moving_service.modules.scheduling.dto.request;

import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Leader chuyển bước hiện trường: WORKING, MOVING hoặc ARRIVED. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AdvanceFieldStageRequest {

    @NotNull(message = "Bước chuyển tới không được để trống")
    private FieldStage to;
}
