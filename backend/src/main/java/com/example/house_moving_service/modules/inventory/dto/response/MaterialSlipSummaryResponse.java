package com.example.house_moving_service.modules.inventory.dto.response;

import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;
import lombok.Builder;

import java.time.LocalDateTime;

/** Một dòng trong danh sách phiếu (không kèm dòng hàng). */
@Builder
public record MaterialSlipSummaryResponse(
        Integer id,
        Integer bookingId,
        String bookingCode,
        MaterialSlipStatus status,
        LocalDateTime createdAt,
        LocalDateTime receivedAt,
        LocalDateTime returnedAt
) {
}
