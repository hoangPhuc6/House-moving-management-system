package com.example.house_moving_service.modules.booking.dto.response;

import lombok.Builder;

import java.math.BigDecimal;

/**
 * Kết quả kiểm lộ trình trước khi đặt đơn, để giao diện khóa "Khảo sát trực tiếp" và báo trước phí ngoài vùng.
 *
 * @param distanceKm          km điểm đi → điểm đến
 * @param depotToPickupKm     km bãi xe → điểm đi
 * @param depotToDropoffKm    km bãi xe → điểm đến
 * @param outOfServiceArea    có đầu nào vượt bán kính phục vụ (báo giá sẽ có phí ngoài vùng)
 * @param serviceRadiusKm     bán kính phục vụ
 * @param onSiteSurveyAllowed được chọn khảo sát tận nơi không (điểm đi trong bán kính khảo sát tận nơi)
 * @param freeSurveyRadiusKm  bán kính khảo sát tận nơi
 */
@Builder
public record RouteCheckResponse(
        BigDecimal distanceKm,
        BigDecimal depotToPickupKm,
        BigDecimal depotToDropoffKm,
        boolean outOfServiceArea,
        BigDecimal serviceRadiusKm,
        boolean onSiteSurveyAllowed,
        BigDecimal freeSurveyRadiusKm
) {
}
