package com.example.house_moving_service.modules.quotation.dto.response;

import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Báo giá đang chờ cọc của đơn, cho phần thanh toán đọc số cọc: bản mới nhất, là bản lập trước khi cọc (có
 * valid_until), đang SENT (khách chưa phản hồi) hoặc ACCEPTED (khách đã bấm chấp nhận nhưng chưa cọc).
 */
public record DepositQuote(
        Integer quotationId,
        Integer version,
        QuotationStatus status,
        BigDecimal finalAmount,
        // quotations.deposit_required = final_amount × deposit_percent, đã chốt khi gửi báo giá
        BigDecimal depositRequired,
        LocalDateTime validUntil
) {
}
