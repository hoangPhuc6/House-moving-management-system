package com.example.house_moving_service.modules.pricing.dto;

import lombok.Builder;

import java.math.BigDecimal;

/**
 * Bản chụp cấu hình giá cho module khác đọc qua {@code PricingSettingsProvider.get()}.
 * Là record nên không sửa được; muốn đổi cấu hình phải qua API Admin.
 */
@Builder(toBuilder = true)
public record PricingSettingsSnapshot(
        String depotAddress,
        BigDecimal depotLat,
        BigDecimal depotLng,
        BigDecimal serviceRadiusKm,
        BigDecimal depositPercent,
        BigDecimal laborIncludedHours,
        Integer overtimeBlockMinutes,
        Integer waitFreeMinutes,
        Integer rescheduleLockHours,
        BigDecimal customerFaultForfeitPercent,
        Integer quoteValidHours,
        Integer claimWindowHours,
        BigDecimal freeSurveyRadiusKm
) {
}
