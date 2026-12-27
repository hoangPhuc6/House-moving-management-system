package com.example.house_moving_service.modules.identity.dto.response;

import com.example.house_moving_service.modules.identity.enums.StaffSkill;
import lombok.Builder;

import java.time.LocalDate;
import java.util.List;

/**
 * Thông tin tóm tắt một nhân viên, trả cho module khác qua StaffLookupService.
 * userId = users.id (khóa các API đang dùng), staffId = staff.id (khóa các bảng phân công, khảo sát, lịch nghỉ).
 */
@Builder
public record StaffSummary(
        Long userId,
        Long staffId,
        String staffCode,
        String fullName,
        String email,
        String workStatus,
        // Hạng bằng lái (null = không lái xe tải) và ngày hết hạn, dùng khi phân công tài xế
        String licenseClass,
        LocalDate licenseExpiresAt,
        // Kỹ năng đã khai trong hồ sơ, theo thứ tự của StaffSkill
        List<StaffSkill> skills
) {
}
