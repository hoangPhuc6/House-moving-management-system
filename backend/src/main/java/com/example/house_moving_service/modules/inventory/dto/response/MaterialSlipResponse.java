package com.example.house_moving_service.modules.inventory.dto.response;

import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;
import lombok.Builder;

import java.time.LocalDateTime;
import java.util.List;

@Builder
public record MaterialSlipResponse(
        Integer id,
        Integer bookingId,
        String bookingCode,
        MaterialSlipStatus status,
        // Biên bản khi hư / mất dụng cụ
        String note,
        Long createdById,
        LocalDateTime createdAt,
        Long receivedById,
        LocalDateTime receivedAt,
        Long returnedById,
        LocalDateTime returnedAt,
        List<MaterialSlipLineResponse> lines
) {
}
