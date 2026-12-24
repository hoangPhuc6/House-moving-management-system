package com.example.house_moving_service.modules.pricing.dto.response;

import java.math.BigDecimal;
import java.util.List;

/** Bảng giá cho trang chủ, đọc từ cấu hình đang áp dụng. */
public record PublicPriceTableResponse(
        List<Vehicle> vehicles,
        // Giá một người bốc xếp cho laborIncludedHours giờ đầu; null khi bảng giá chưa có
        BigDecimal laborPrice,
        BigDecimal laborIncludedHours
) {

    public record Vehicle(Integer id, String name, BigDecimal minFare, Integer maxWorkers, List<Tier> tiers) {
    }

    /** toKm null = từ fromKm trở lên. */
    public record Tier(BigDecimal fromKm, BigDecimal toKm, BigDecimal pricePerKm) {
    }
}
