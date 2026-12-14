package com.example.house_moving_service.modules.scheduling.dto.response;

import com.example.house_moving_service.modules.scheduling.enums.DowntimeReason;
import com.example.house_moving_service.modules.scheduling.enums.DowntimeTarget;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResourceDowntimeResponse(
        Integer id,
        DowntimeTarget target,
        Integer vehicleId,
        String licensePlate,
        // staff.id và users.id của nhân viên (API nhận staffUserId)
        Long staffId,
        Long staffUserId,
        String staffName,
        DowntimeReason reason,
        LocalDate fromDate,
        LocalDate toDate,
        String note,
        Long createdBy,
        LocalDateTime createdAt
) {
}
