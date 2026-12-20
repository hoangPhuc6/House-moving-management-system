package com.example.house_moving_service.modules.pricing.dto;

import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

/**
 * Số liệu của một đơn chỉ thuê xe (TRUCK_ONLY) mà khách chọn lúc đặt, chưa có km và chưa có giá.
 * Km của chuyến truyền riêng bằng {@link RouteDistances}.
 *
 * @param vehicles    loại xe và số xe mỗi loại (booking_vehicles)
 * @param workers     số người bốc vác khách chọn, chưa tính tài xế (dòng LABOR trong booking_services); 0 hoặc null = không thuê
 * @param rentalHours số giờ khách thuê (bookings.rental_hours)
 * @param floorsFrom  số lầu ở điểm đi nếu khách có ghi; chỉ để ghi căn cứ báo giá, không tính tiền
 * @param floorsTo    số lầu ở điểm đến nếu khách có ghi; chỉ để ghi căn cứ báo giá, không tính tiền
 * @param materials   vật tư đóng gói khách mua kèm (bán đứt, chỉ nhóm PACKING); trống = không mua
 */
@Builder
public record TruckOnlyOrder(
        List<VehicleItem> vehicles,
        Integer workers,
        BigDecimal rentalHours,
        Integer floorsFrom,
        Integer floorsTo,
        List<ServiceItem> materials
) {
}
