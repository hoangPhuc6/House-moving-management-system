package com.example.house_moving_service.modules.payroll.dto.response;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.YearMonth;

@Builder
public record SalaryConfigResponse(
        Integer id,
        YearMonth effectiveMonth,
        BigDecimal baseSalary,
        BigDecimal includedTripPay,
        BigDecimal hourlyRate,
        BigDecimal driverTripAllowance
) {
}
