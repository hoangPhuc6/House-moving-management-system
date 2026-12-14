package com.example.house_moving_service.modules.pricing.helper;

import com.example.house_moving_service.modules.pricing.config.PricingProperties;
import com.example.house_moving_service.modules.pricing.dto.GeoPoint;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class HaversineDistanceTest {

    private static HaversineDistance withFactor(double factor) {
        PricingProperties properties = new PricingProperties();
        properties.setHaversineWindingFactor(factor);
        return new HaversineDistance(properties);
    }

    private static final GeoPoint BEN_THANH = new GeoPoint(new BigDecimal("10.7725"), new BigDecimal("106.6980"));
    private static final GeoPoint TAN_SON_NHAT = new GeoPoint(new BigDecimal("10.8185"), new BigDecimal("106.6588"));

    @Test
    @DisplayName("Bến Thành → Tân Sơn Nhất: đường chim bay × 1,3 = 8,67 km; hệ số 1 = 6,67 km")
    void benThanhToTanSonNhat() {
        assertThat(withFactor(1.3).km(BEN_THANH, TAN_SON_NHAT)).isEqualByComparingTo("8.67");
        assertThat(withFactor(1.0).km(BEN_THANH, TAN_SON_NHAT)).isEqualByComparingTo("6.67");
    }

    @Test
    @DisplayName("Cùng một điểm → tối thiểu 0,1 km")
    void samePoint() {
        assertThat(withFactor(1.3).km(BEN_THANH, BEN_THANH)).isEqualByComparingTo("0.1");
    }
}
