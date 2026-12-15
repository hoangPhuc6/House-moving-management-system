package com.example.house_moving_service.modules.booking.dto.response;

import lombok.Builder;

/** Một dịch vụ và số đơn đã chọn nó (dashboard M11). totalQuantity = tổng quantity trên các đơn đó. */
@Builder
public record ServiceUsage(
        Integer serviceId,
        String serviceCode,
        String serviceName,
        long bookingCount,
        long totalQuantity
) {
}
