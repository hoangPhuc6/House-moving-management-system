package com.example.house_moving_service.modules.quotation.dto.response;

import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Một bản báo giá lập sau khi khách đã cọc (phát sinh tại điểm đi hoặc quyết toán), để đội vận chuyển theo dõi khách đã
 * phản hồi chưa.
 */
@Builder
public record RevisionSummary(
        Integer version,
        QuotationStatus status,
        BigDecimal finalAmount,
        String note,
        LocalDateTime createdAt
) {
}
