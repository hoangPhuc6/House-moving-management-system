package com.example.house_moving_service.modules.scheduling.dto.response;

import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

/**
 * Loại xe trong bảng giá cho khách: chỉ thông tin để chọn xe và xem giá.
 * Không có isActive, số xe, thời điểm tạo/sửa như response của Admin.
 */
@Builder
public record VehicleTypeCatalogResponse(
        Integer id,
        String name,
        String description,
        BigDecimal capacityTons,
        // Tiền 1 xe = max(tổng tiền theo bậc km, minFare)
        BigDecimal minFare,
        // Giá mỗi km vượt bán kính phục vụ
        BigDecimal outOfAreaPricePerKm,
        Integer maxWorkers,
        // Sắp theo fromKm tăng dần; bậc cuối có toKm = null
        List<VehiclePriceTierResponse> priceTiers
) {
}
