package com.example.house_moving_service.modules.identity.dto.response;

import java.time.LocalDate;

/** Hồ sơ nhân viên rút gọn cho module tính lương; active = work_status ACTIVE. */
public record StaffRosterEntry(Long staffId, String staffCode, String fullName, LocalDate hireDate, boolean active) {
}
