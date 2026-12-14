package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.modules.pricing.engine.KmRounding;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Quy tắc bán kính khảo sát tận nơi (pricing_settings.free_survey_radius_km): điểm đi cách bãi xe xa hơn bán kính
 * thì chỉ được khảo sát qua ảnh hoặc video call. Chỉ viết ở đây; kiểm lộ trình trước khi đặt và tạo đơn cùng gọi.
 */
@Component
@RequiredArgsConstructor
public class SurveyRadiusPolicy {

    private final PricingSettingsProvider pricingSettingsProvider;

    /** Bán kính khảo sát tận nơi hiện hành (km). */
    public BigDecimal freeSurveyRadiusKm() {
        return pricingSettingsProvider.get().freeSurveyRadiusKm();
    }

    /**
     * Có được khảo sát tận nơi không, theo km bãi xe → điểm đi. Km làm tròn như engine tính giá trước khi so,
     * đúng bằng bán kính vẫn được. Không có km (thiếu tọa độ) thì không cho, để không hứa khảo sát tận nơi.
     */
    public boolean isOnSiteAllowed(BigDecimal depotToPickupKm) {
        if (depotToPickupKm == null) {
            return false;
        }
        return KmRounding.round(depotToPickupKm).compareTo(freeSurveyRadiusKm()) <= 0;
    }
}
