package com.example.house_moving_service.modules.identity.dto.response;

import com.example.house_moving_service.modules.identity.enums.StaffSkill;
import com.example.house_moving_service.modules.identity.enums.StaffWorkStatus;
import lombok.Builder;

import java.time.LocalDate;
import java.util.List;

@Builder
public record StaffProfileResponse(
        Long staffId,
        String staffCode,
        List<StaffSkill> skills,
        String licenseClass,
        LocalDate licenseExpiresAt,
        StaffWorkStatus workStatus,
        LocalDate hireDate,
        String note
) {
}
