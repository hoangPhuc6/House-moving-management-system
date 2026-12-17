package com.example.house_moving_service.modules.booking.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Tọa độ một điểm (vĩ độ, kinh độ). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CoordinateRequest {

    @NotNull(message = "Vĩ độ không được để trống")
    @DecimalMin(value = "-90", message = "Vĩ độ phải từ -90 đến 90")
    @DecimalMax(value = "90", message = "Vĩ độ phải từ -90 đến 90")
    private BigDecimal lat;

    @NotNull(message = "Kinh độ không được để trống")
    @DecimalMin(value = "-180", message = "Kinh độ phải từ -180 đến 180")
    @DecimalMax(value = "180", message = "Kinh độ phải từ -180 đến 180")
    private BigDecimal lng;
}
