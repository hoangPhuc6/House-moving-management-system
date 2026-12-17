package com.example.house_moving_service.modules.scheduling.dto.response;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.util.List;

/** Vận chuyển của đơn cho khách: chuyến (null = chưa xếp lịch) và sự cố xe (chỉ loại, trạng thái, thời điểm). */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CustomerMovingHistoryResponse(
        Integer bookingId,
        String bookingCode,
        BookingStatus bookingStatus,
        CustomerMovingTripResponse trip,
        List<VehicleIncidentResponse> vehicleIncidents
) {
}
