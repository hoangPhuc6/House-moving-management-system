package com.example.house_moving_service.modules.pricing.dto.response;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Cấu hình giá trả cho màn Admin, kèm ai sửa lần cuối và lúc nào. */
@Builder
public record PricingSettingsResponse(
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
        BigDecimal freeSurveyRadiusKm,
        // Id người sửa lần cuối; null = chưa ai sửa qua API (giá trị từ migration)
        Integer updatedBy,
        LocalDateTime updatedAt
) {
}
