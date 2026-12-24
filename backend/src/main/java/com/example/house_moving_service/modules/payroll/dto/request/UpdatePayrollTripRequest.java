package com.example.house_moving_service.modules.payroll.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Admin nhập giờ tính công một chuyến, ví dụ người bị thay giữa chuyến. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdatePayrollTripRequest {

    @NotNull(message = "Nhập số giờ tính công")
    @DecimalMin(value = "0", message = "Số giờ không được âm")
    @DecimalMax(value = "72", message = "Số giờ một chuyến tối đa 72")
    @Digits(integer = 2, fraction = 1, message = "Số giờ tối đa 1 số lẻ")
    private BigDecimal hours;

    @NotNull(message = "Phụ cấp lái xe không được để trống")
    @DecimalMin(value = "0", message = "Phụ cấp lái xe không được âm")
    @Digits(integer = 9, fraction = 0, message = "Phụ cấp lái xe là số nguyên, tối đa 9 chữ số")
    private BigDecimal driverAllowance;

    @NotBlank(message = "Ghi lý do sửa giờ công")
    @Size(max = 500, message = "Lý do tối đa 500 ký tự")
    private String note;
}
