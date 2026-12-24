package com.example.house_moving_service.modules.payroll.dto.response;

import com.example.house_moving_service.modules.identity.dto.response.StaffRosterEntry;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/**
 * Bảng lương cả tháng.
 *
 * @param ended              tháng đã kết thúc: mới duyệt được
 * @param staffWithoutConfig nhân viên đang làm nhưng chưa có mức lương, không lập được bảng lương
 */
public record PayrollMonthResponse(
        YearMonth month,
        boolean ended,
        BigDecimal totalGross,
        BigDecimal totalNet,
        BigDecimal totalPaid,
        List<PayrollSummaryResponse> items,
        List<StaffRosterEntry> staffWithoutConfig
) {
}
