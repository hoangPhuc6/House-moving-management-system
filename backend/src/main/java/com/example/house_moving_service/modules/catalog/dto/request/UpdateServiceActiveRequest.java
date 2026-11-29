package com.example.house_moving_service.modules.catalog.dto.request;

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
public class UpdateServiceActiveRequest {

    @NotNull(message = "Trạng thái hoạt động (isActive) không được để trống")
    private Boolean isActive;
}
