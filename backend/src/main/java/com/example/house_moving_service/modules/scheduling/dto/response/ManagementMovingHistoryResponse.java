package com.example.house_moving_service.modules.scheduling.dto.response;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.util.List;

/** Vận chuyển của đơn cho điều phối: chuyến đầy đủ (null = chưa xếp lịch) và mọi sự cố xe. */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ManagementMovingHistoryResponse(
        Integer bookingId,
        String bookingCode,
        BookingStatus bookingStatus,
        ManagementMovingTripResponse trip,
        List<VehicleIncidentResponse> vehicleIncidents
) {
}
