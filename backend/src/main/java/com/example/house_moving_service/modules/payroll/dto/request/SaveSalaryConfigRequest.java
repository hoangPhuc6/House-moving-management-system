package com.example.house_moving_service.modules.payroll.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.YearMonth;

/** Mức lương áp dụng từ đầu tháng effectiveMonth. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SaveSalaryConfigRequest {

    @NotNull(message = "Chọn tháng bắt đầu áp dụng")
    private YearMonth effectiveMonth;

    @NotNull(message = "Lương cơ bản không được để trống")
    @DecimalMin(value = "0", message = "Lương cơ bản không được âm")
    @Digits(integer = 9, fraction = 0, message = "Lương cơ bản là số nguyên, tối đa 9 chữ số")
    private BigDecimal baseSalary;

    @NotNull(message = "Mức công đã gồm không được để trống")
    @DecimalMin(value = "0", message = "Mức công đã gồm không được âm")
    @Digits(integer = 9, fraction = 0, message = "Mức công đã gồm là số nguyên, tối đa 9 chữ số")
    private BigDecimal includedTripPay;

    @NotNull(message = "Tiền công mỗi giờ không được để trống")
    @DecimalMin(value = "0", message = "Tiền công mỗi giờ không được âm")
    @Digits(integer = 9, fraction = 0, message = "Tiền công mỗi giờ là số nguyên, tối đa 9 chữ số")
    private BigDecimal hourlyRate;

    @NotNull(message = "Phụ cấp lái xe mỗi chuyến không được để trống")
    @DecimalMin(value = "0", message = "Phụ cấp lái xe mỗi chuyến không được âm")
    @Digits(integer = 9, fraction = 0, message = "Phụ cấp lái xe mỗi chuyến là số nguyên, tối đa 9 chữ số")
    private BigDecimal driverTripAllowance;
}
