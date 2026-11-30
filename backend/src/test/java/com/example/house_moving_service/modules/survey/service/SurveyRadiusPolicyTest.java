package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SurveyRadiusPolicyTest {

    private SurveyRadiusPolicy policy;

    @BeforeEach
    void setUp() {
        PricingSettingsProvider provider = mock(PricingSettingsProvider.class);
        when(provider.get()).thenReturn(PricingSettingsSnapshot.builder().freeSurveyRadiusKm(new BigDecimal("10")).build());
        policy = new SurveyRadiusPolicy(provider);
    }

    @ParameterizedTest(name = "bãi → điểm đi {0} km → tận nơi: {1}")
    @CsvSource({
            "3.0, true",
            "10, true",
            // Làm tròn như engine trước khi so: 10,4 → 10 vẫn trong bán kính, 10,5 → 11 thì ngoài
            "10.4, true",
            "10.5, false",
            "14.2, false"
    })
    @DisplayName("Khảo sát tận nơi khi km bãi → điểm đi (làm tròn) không vượt bán kính")
    void onSiteAllowedByRadius(BigDecimal km, boolean expected) {
        assertThat(policy.isOnSiteAllowed(km)).isEqualTo(expected);
    }

    @Test
    @DisplayName("Không có km (thiếu tọa độ) → không cho khảo sát tận nơi")
    void nullKmNotAllowed() {
        assertThat(policy.isOnSiteAllowed(null)).isFalse();
    }

    @Test
    @DisplayName("Trả bán kính đang cấu hình")
    void exposesRadius() {
        assertThat(policy.freeSurveyRadiusKm()).isEqualByComparingTo("10");
    }
}
