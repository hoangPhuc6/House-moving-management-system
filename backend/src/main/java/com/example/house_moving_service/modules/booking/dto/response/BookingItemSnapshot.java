package com.example.house_moving_service.modules.booking.dto.response;

import lombok.Builder;

import java.math.BigDecimal;

/**
 * Bản sao chỉ-đọc một món đồ khách đã khai báo, trả cho module khác qua BookingWorkflowService.
 *
 * @deprecated Bảng booking_items không còn trong schema mới, đồ đạc nằm ở survey_items; xóa cùng BookingItem.
 */
@Deprecated
@Builder
public record BookingItemSnapshot(
        Integer id,
        String itemName,
        Integer quantity,
        BigDecimal estimatedVolumeM3,
        Boolean isFragile,
        Boolean packingRequired,
        Boolean disassemblyRequired,
        String note
) {
}
