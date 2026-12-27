package com.example.house_moving_service.modules.payroll.dto.response;

import com.example.house_moving_service.modules.identity.enums.RoleCode;

import java.util.List;

/** Mức lương của một nhân viên; current = mức đang áp dụng tháng này (null = chưa có), history mới nhất trước. */
public record StaffSalaryResponse(
        Long staffId,
        String staffCode,
        String fullName,
        boolean active,
        RoleCode role,
        SalaryConfigResponse current,
        List<SalaryConfigResponse> history
) {
}
