package com.example.house_moving_service.modules.scheduling.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/** Toàn bộ bậc giá mới của một loại xe, ghi đè bộ bậc cũ (PUT). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReplaceVehiclePriceTiersRequest {

    @NotEmpty(message = "Loại xe phải có ít nhất một bậc giá")
    private List<@NotNull(message = "Bậc giá không được để trống") @Valid VehiclePriceTierItemRequest> tiers;
}
