package com.example.house_moving_service.modules.pricing.helper;

import com.example.house_moving_service.modules.pricing.config.PricingProperties;
import com.example.house_moving_service.modules.pricing.dto.GeoPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Ước lượng km đường bộ khi không có bản đồ: đường chim bay (công thức Haversine) × hệ số uốn lượn
 * (app.pricing.haversine-winding-factor, mặc định 1,3). Kết quả tối thiểu 0,1 km.
 */
@Component
@RequiredArgsConstructor
public class HaversineDistance {

    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final double MIN_KM = 0.1;

    private final PricingProperties pricingProperties;

    public BigDecimal km(GeoPoint from, GeoPoint to) {
        double lat1 = Math.toRadians(from.lat().doubleValue());
        double lon1 = Math.toRadians(from.lng().doubleValue());
        double lat2 = Math.toRadians(to.lat().doubleValue());
        double lon2 = Math.toRadians(to.lng().doubleValue());

        double a = Math.pow(Math.sin((lat2 - lat1) / 2), 2)
                + Math.cos(lat1) * Math.cos(lat2) * Math.pow(Math.sin((lon2 - lon1) / 2), 2);
        double straightKm = EARTH_RADIUS_KM * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));

        double roadKm = Math.max(straightKm * pricingProperties.getHaversineWindingFactor(), MIN_KM);
        return BigDecimal.valueOf(roadKm).setScale(2, RoundingMode.HALF_UP);
    }
}
