package com.example.house_moving_service.modules.pricing.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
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
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PricingCalculationResponse {

    @Builder.Default
    private Boolean isEstimated = true;

    private BigDecimal calculatedDistanceKm;

    // Số km đã gồm trong giá xe và số km vượt bị tính phụ phí (làm tròn lên)
    private BigDecimal includedKm;
    private Integer chargeableExtraKm;

    @Builder.Default
    private String currency = "VND";

    @Builder.Default
    private String disclaimer = "Bảng giá mang tính chất tham khảo dự kiến. Báo giá chính thức sẽ được xác nhận sau khi hoàn tất khảo sát.";

    private FinancialSummaryDto financialSummary;
    private CategoryFeesDto categoryFees;
    private List<BreakdownItemDto> breakdownItems;
    private AppliedVoucherDto appliedVoucher;
}

