package com.example.house_moving_service.modules.booking.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Kiểm lộ trình trước khi đặt đơn: tọa độ điểm đi và điểm đến. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RouteCheckRequest {

    @NotNull(message = "Điểm đi không được để trống")
    @Valid
    private CoordinateRequest pickup;

    @NotNull(message = "Điểm đến không được để trống")
    @Valid
    private CoordinateRequest dropoff;
}
