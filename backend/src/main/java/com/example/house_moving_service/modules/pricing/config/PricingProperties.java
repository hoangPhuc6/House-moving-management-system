package com.example.house_moving_service.modules.pricing.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "app.pricing")
@Getter
@Setter
public class PricingProperties {

    /**
     * Thời gian đặt trước tối thiểu (tiếng). Mặc định là 2 giờ.
     */
    private int minLeadHours = 2;

    /**
     * Hệ số uốn lượn đường bộ khi tính dự phòng Haversine. Mặc định là 1.3.
     */
    private double haversineWindingFactor = 1.3;
}

