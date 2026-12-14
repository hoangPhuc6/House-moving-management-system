package com.example.house_moving_service.modules.scheduling.dto.response;

import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import lombok.Builder;

/* Bản sao chỉ-đọc thông tin chung của chuyến, trả cho module khác qua MovingScheduleLookupService.
 * Schema v4 không có trạng thái chuyến: tình trạng = bookings.status + fieldStage. */
@Builder
public record MovingScheduleSnapshot(
        Integer id,
        Integer bookingId,
        FieldStage fieldStage
) {
}
