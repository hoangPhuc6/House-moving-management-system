package com.example.house_moving_service.modules.payroll.dto.response;

import java.util.List;

/** Mức lương của một nhân viên; current = mức đang áp dụng tháng này (null = chưa có), history mới nhất trước. */
public record StaffSalaryResponse(
        Long staffId,
        String staffCode,
        String fullName,
        boolean active,
        SalaryConfigResponse current,
        List<SalaryConfigResponse> history
) {
}
