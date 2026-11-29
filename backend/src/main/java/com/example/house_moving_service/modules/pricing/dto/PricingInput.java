package com.example.house_moving_service.modules.pricing.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Đầu vào thuần của PricingEngine: đã có sẵn khoảng cách, không còn lịch / tọa độ.
 * Giá tham khảo (PricingService) và báo giá chính thức (Quotation) cùng dựng đầu vào này.
 *
 * @deprecated Engine tính giá cũ (cộng theo nhóm phí, có voucher), thay bằng {@link com.example.house_moving_service.modules.pricing.service.QuotePricingService} (báo giá) và {@link com.example.house_moving_service.modules.pricing.service.TruckOnlyEstimateService} (đơn thuê xe). Còn giữ vì phần đặt đơn (BookingServiceImpl) và phần báo giá (QuoteServiceImpl) chưa chuyển sang schema mới; xóa khi hai chỗ đó chuyển xong.
 */
@Deprecated(forRemoval = true)
public record PricingInput(
        BigDecimal distanceKm,
        AccessInfo pickup,
        AccessInfo dropoff,
        List<ServiceLine> services,
        String voucherCode
) {

    // Điều kiện tiếp cận một điểm (dùng cho phụ phí tự động ở task 2.3)
    public record AccessInfo(int floorNumber, boolean hasElevator, int walkingDistanceMeters) {
    }

    public record ServiceLine(Integer serviceId, int quantity) {
    }
}
