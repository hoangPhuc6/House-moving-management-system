package com.example.house_moving_service.modules.payroll.dto.response;

import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.payroll.enums.PayrollStatus;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;

/** Một dòng bảng lương. needsReview = còn chuyến chờ Admin nhập giờ; role = STAFF hoặc COORDINATOR. */
@Builder
public record PayrollSummaryResponse(
        Integer id,
        YearMonth month,
        Long staffId,
        String staffCode,
        String fullName,
        RoleCode role,
        PayrollStatus status,
        BigDecimal baseSalary,
        int standardDays,
        int preHireDays,
        BigDecimal unpaidDays,
        BigDecimal basePay,
        BigDecimal includedPay,
        int tripCount,
        BigDecimal totalHours,
        BigDecimal hourlyRate,
        BigDecimal tripPayTotal,
        BigDecimal tripExtraPay,
        BigDecimal driverPay,
        BigDecimal bonusTotal,
        BigDecimal deductionTotal,
        BigDecimal grossPay,
        BigDecimal netPay,
        boolean needsReview,
        LocalDateTime approvedAt,
        LocalDateTime paidAt
) {
}
