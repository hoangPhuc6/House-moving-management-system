package com.example.house_moving_service.modules.quotation.dto.response;

import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

/**
 * Báo giá đang có hiệu lực của đơn (bản ACCEPTED mới nhất), trả cho module khác qua QuotationLookupService:
 * giữ xe, người theo estimatedHours (M6), dòng MATERIAL để xuất kho (M8), số cọc và tiền cuối (M9).
 *
 * @param lines các dòng theo đúng thứ tự trên báo giá; {@link Line#lineIndex()} dùng làm
 *              QuoteChanges.QuantityChange.lineIndex khi lập bản phát sinh / quyết toán
 */
@Builder
public record EffectiveQuotation(
        Integer id,
        Integer bookingId,
        Integer version,
        BigDecimal amount,
        BigDecimal discountAmount,
        BigDecimal finalAmount,
        BigDecimal depositRequired,
        BigDecimal estimatedHours,
        Integer workers,
        List<Line> lines
) {

    public EffectiveQuotation {
        lines = lines == null ? List.of() : List.copyOf(lines);
    }

    @Builder
    public record Line(
            Integer id,
            int lineIndex,
            QuoteItemCategory category,
            Integer vehicleTypeId,
            Integer serviceId,
            String itemName,
            String unit,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal lineAmount,
            boolean offCatalog,
            String note
    ) {
    }
}
