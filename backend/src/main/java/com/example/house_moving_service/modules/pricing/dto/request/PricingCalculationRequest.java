package com.example.house_moving_service.modules.pricing.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * @deprecated Engine tính giá cũ (cộng theo nhóm phí, có voucher), thay bằng {@link com.example.house_moving_service.modules.pricing.service.QuotePricingService} (báo giá) và {@link com.example.house_moving_service.modules.pricing.service.TruckOnlyEstimateService} (đơn thuê xe). Còn giữ vì phần đặt đơn (BookingServiceImpl) và phần báo giá (QuoteServiceImpl) chưa chuyển sang schema mới; xóa khi hai chỗ đó chuyển xong.
 */
@Deprecated(forRemoval = true)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PricingCalculationRequest {

    @NotNull(message = "Thông tin lịch trình không được để trống")
    @Valid
    private ScheduleDto schedule;

    @NotNull(message = "Thông tin lộ trình không được để trống")
    @Valid
    private RouteDto route;

    @NotEmpty(message = "Danh sách dịch vụ không được để trống")
    @Valid
    private List<ServiceItemDto> serviceItems;

    private String voucherCode;
}

