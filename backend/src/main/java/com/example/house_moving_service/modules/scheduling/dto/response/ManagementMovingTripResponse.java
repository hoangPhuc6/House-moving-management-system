package com.example.house_moving_service.modules.scheduling.dto.response;

import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Chuyến cho điều phối: nhật ký gốc và đã tách, mọi phân công xe / người kể cả dòng đã hủy. */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ManagementMovingTripResponse(
        Integer id,
        FieldStage fieldStage,
        LocalDateTime scheduledStartAt,
        LocalDateTime scheduledEndAt,
        LocalDateTime actualStartAt,
        LocalDateTime actualEndAt,
        Long delayMinutes,
        Integer waitingMinutes,
        BigDecimal waitFee,
        LocalDateTime handoverConfirmedAt,
        String note,
        List<MovingLogEntry> logs,
        List<MovingStaffResponse> staff,
        List<MovingVehicleResponse> vehicles,
        Long createdBy,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
