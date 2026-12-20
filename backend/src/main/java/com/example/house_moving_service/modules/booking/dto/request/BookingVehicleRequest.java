package com.example.house_moving_service.modules.booking.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Đơn thuê xe: một loại xe khách chọn và số xe loại đó. */
@Getter
@Setter
@NoArgsConstructor
// private: chỉ cho @Builder. Để public thì Jackson tạo object bằng constructor này, trường bị thiếu mất giá trị mặc định
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class BookingVehicleRequest {

    @NotNull(message = "Loại xe không được để trống")
    private Integer vehicleTypeId;

    @Min(value = 1, message = "Số xe tối thiểu là 1")
    @Max(value = 20, message = "Số xe mỗi loại không được vượt quá 20")
    @Builder.Default
    private int quantity = 1;
}
