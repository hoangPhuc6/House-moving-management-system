package com.example.house_moving_service.modules.booking.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Một dịch vụ khách yêu cầu lúc đặt (không có giá, giá nằm ở báo giá). */
@Getter
@Setter
@NoArgsConstructor
// private: chỉ cho @Builder. Để public thì Jackson tạo object bằng constructor này, trường bị thiếu mất giá trị mặc định
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class RequestedServiceRequest {

    @NotNull(message = "Mã dịch vụ không được để trống")
    private Integer serviceId;

    @Min(value = 1, message = "Số lượng dịch vụ tối thiểu là 1")
    @Max(value = 1000, message = "Số lượng dịch vụ không được vượt quá 1000")
    @Builder.Default
    private int quantity = 1;

    @Size(max = 1000, message = "Ghi chú dịch vụ không được vượt quá 1000 ký tự")
    private String note;
}
