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

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateUnpaidDaysRequest {

    @NotNull(message = "Nhập số ngày nghỉ không lương")
    @DecimalMin(value = "0", message = "Số ngày nghỉ không được âm")
    @Digits(integer = 2, fraction = 1, message = "Số ngày nghỉ tối đa 1 số lẻ")
    private BigDecimal unpaidDays;
}
