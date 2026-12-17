package com.example.house_moving_service.modules.booking.dto.response;

import lombok.Builder;

/** Đơn thuê xe: một loại xe khách chọn (booking_vehicles). */
@Builder
public record BookingVehicleResponse(
        Integer id,
        Integer vehicleTypeId,
        String vehicleTypeName,
        Integer quantity
) {
}
