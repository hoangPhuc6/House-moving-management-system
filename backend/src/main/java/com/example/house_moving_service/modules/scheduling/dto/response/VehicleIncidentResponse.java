package com.example.house_moving_service.modules.scheduling.dto.response;

import com.example.house_moving_service.modules.scheduling.enums.IncidentStatus;
import com.example.house_moving_service.modules.scheduling.enums.VehicleIncidentKind;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Sự cố xe. Bản cho khách chỉ có kind, status, các mốc thời gian và biển số. */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record VehicleIncidentResponse(
        Integer id,
        Integer scheduleId,
        Integer bookingId,
        Integer vehicleId,
        String licensePlate,
        VehicleIncidentKind kind,
        String description,
        IncidentStatus status,
        Long reportedBy,
        LocalDateTime reportedAt,
        Integer replacementVehicleId,
        String replacementLicensePlate,
        Long replacementDriverUserId,
        String replacementDriverName,
        LocalDate repairUntil,
        Long resolvedBy,
        LocalDateTime resolvedAt
) {
}
