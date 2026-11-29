package com.example.house_moving_service.modules.pricing.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * @deprecated Engine tính giá cũ (cộng theo nhóm phí, có voucher), thay bằng {@link com.example.house_moving_service.modules.pricing.service.QuotePricingService} (báo giá) và {@link com.example.house_moving_service.modules.pricing.service.TruckOnlyEstimateService} (đơn thuê xe). Còn giữ vì phần đặt đơn (BookingServiceImpl) và phần báo giá (QuoteServiceImpl) chưa chuyển sang schema mới; xóa khi hai chỗ đó chuyển xong.
 */
@Deprecated(forRemoval = true)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AppliedVoucherDto {

    private Integer voucherId;
    private String code;
    private String title;
    private String discountType;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal discountValue;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal discountAmount;
}

