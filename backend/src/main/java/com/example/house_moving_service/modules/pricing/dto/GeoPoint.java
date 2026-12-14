package com.example.house_moving_service.modules.pricing.dto;

import java.math.BigDecimal;

/** Một điểm trên bản đồ (vĩ độ, kinh độ). */
public record GeoPoint(BigDecimal lat, BigDecimal lng) {
}
