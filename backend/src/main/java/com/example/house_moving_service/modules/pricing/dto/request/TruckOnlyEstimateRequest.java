package com.example.house_moving_service.modules.pricing.dto.request;

import com.example.house_moving_service.modules.pricing.dto.GeoPoint;
import com.example.house_moving_service.modules.pricing.dto.TruckOnlyOrder;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

/**
 * Khách đặt đơn thuê xe xem giá ngay: 2 điểm trên bản đồ, xe, số người, số giờ thuê.
 * Km do backend tự tính từ tọa độ; kiểm tra dữ liệu do hàm dựng đầu vào và engine làm.
 *
 * @param pickup      tọa độ điểm đi
 * @param dropoff     tọa độ điểm đến
 * @param vehicles    loại xe và số xe mỗi loại
 * @param workers     số người bốc vác, chưa tính tài xế (mỗi xe 1 tài xế, tiền lái nằm trong tiền xe); 0 hoặc trống = không thuê
 * @param rentalHours số giờ thuê (tối thiểu 2, bước 0,5, tối đa 24)
 * @param floorsFrom  số lầu ở điểm đi (không bắt buộc, không tính tiền)
 * @param floorsTo    số lầu ở điểm đến (không bắt buộc, không tính tiền)
 * @param materials   vật tư đóng gói mua kèm ({@code serviceId}, {@code quantity}), chỉ nhóm PACKING; không bắt buộc
 */
@Builder
public record TruckOnlyEstimateRequest(
        GeoPoint pickup,
        GeoPoint dropoff,
        List<VehicleItem> vehicles,
        Integer workers,
        BigDecimal rentalHours,
        Integer floorsFrom,
        Integer floorsTo,
        List<ServiceItem> materials
) {

    public TruckOnlyOrder toOrder() {
        return TruckOnlyOrder.builder()
                .vehicles(vehicles)
                .workers(workers)
                .rentalHours(rentalHours)
                .floorsFrom(floorsFrom)
                .floorsTo(floorsTo)
                .materials(materials)
                .build();
    }
}
