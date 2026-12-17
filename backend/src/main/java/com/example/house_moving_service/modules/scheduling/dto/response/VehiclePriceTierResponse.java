package com.example.house_moving_service.modules.scheduling.dto.response;

import lombok.Builder;

import java.math.BigDecimal;

@Builder
public record VehiclePriceTierResponse(
        Integer id,
        BigDecimal fromKm,
        // null = bậc cuối (từ fromKm trở lên)
        BigDecimal toKm,
        BigDecimal pricePerKm
) {
}
