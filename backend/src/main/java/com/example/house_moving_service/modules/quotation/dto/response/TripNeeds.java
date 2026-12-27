package com.example.house_moving_service.modules.quotation.dto.response;

import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Xe và người một chuyến cần.
 *
 * @param vehicles số xe theo id loại xe
 * @param workers  số người đi, gồm tài xế; mỗi xe luôn cần một tài xế nên số người thật là {@link #people()}
 * @param hours    số giờ xe và người bị giữ
 */
public record TripNeeds(Map<Integer, Integer> vehicles, int workers, BigDecimal hours) {

    public static TripNeeds of(EffectiveQuotation quotation) {
        Map<Integer, Integer> vehicles = new LinkedHashMap<>();
        quotation.lines().stream()
                .filter(l -> l.category() == QuoteItemCategory.VEHICLE && l.vehicleTypeId() != null && l.quantity() != null)
                .forEach(l -> vehicles.merge(l.vehicleTypeId(), l.quantity().intValue(), Integer::sum));
        return new TripNeeds(vehicles, quotation.workers() != null ? quotation.workers() : 0, quotation.estimatedHours());
    }

    public int trucks() {
        return vehicles.values().stream().mapToInt(Integer::intValue).sum();
    }

    public int people() {
        return Math.max(workers, trucks());
    }

    public LocalDateTime endFrom(LocalDateTime start) {
        return start.plusMinutes(hours == null ? 0 : hours.multiply(BigDecimal.valueOf(60)).longValue());
    }
}
