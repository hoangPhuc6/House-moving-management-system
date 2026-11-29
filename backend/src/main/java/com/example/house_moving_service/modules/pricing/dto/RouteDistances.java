package com.example.house_moving_service.modules.pricing.dto;

import lombok.Builder;

import java.math.BigDecimal;

/**
 * Khoảng cách của một đơn tính từ tọa độ, để ghi vào booking_routes và làm đầu vào tính giá.
 * Các số km là số thật (2 chữ số thập phân), chưa làm tròn; engine tính giá tự làm tròn.
 *
 * @param distanceKm        km điểm đi → điểm đến (booking_routes.estimated_distance_km)
 * @param depotToPickupKm   km bãi xe → điểm đi
 * @param depotToDropoffKm  km bãi xe → điểm đến
 * @param serviceRadiusKm   bán kính phục vụ lúc tính
 * @param outOfServiceArea  có đầu nào vượt bán kính (sẽ có phí ngoài vùng), ghi vào booking_routes.out_of_service_area
 */
@Builder
public record RouteDistances(
        BigDecimal distanceKm,
        BigDecimal depotToPickupKm,
        BigDecimal depotToDropoffKm,
        BigDecimal serviceRadiusKm,
        boolean outOfServiceArea
) {
}
