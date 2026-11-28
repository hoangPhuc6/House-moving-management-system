package com.example.house_moving_service.modules.scheduling.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Một bậc giá trong bộ bậc giá gửi lên. Quy tắc nối liền giữa các bậc do service kiểm tra. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VehiclePriceTierItemRequest {

    @NotNull(message = "Km bắt đầu của bậc không được để trống")
    @DecimalMin(value = "0", message = "Km bắt đầu của bậc không được âm")
    @Digits(integer = 8, fraction = 2, message = "Km bắt đầu không hợp lệ (tối đa 8 chữ số phần nguyên, 2 chữ số thập phân)")
    private BigDecimal fromKm;

    // Để trống = bậc cuối (từ fromKm trở lên)
    @Digits(integer = 8, fraction = 2, message = "Km kết thúc không hợp lệ (tối đa 8 chữ số phần nguyên, 2 chữ số thập phân)")
    private BigDecimal toKm;

    @NotNull(message = "Đơn giá mỗi km không được để trống")
    @DecimalMin(value = "0", inclusive = false, message = "Đơn giá mỗi km phải lớn hơn 0")
    @Digits(integer = 10, fraction = 2, message = "Đơn giá mỗi km không hợp lệ (tối đa 10 chữ số phần nguyên, 2 chữ số thập phân)")
    private BigDecimal pricePerKm;
}
