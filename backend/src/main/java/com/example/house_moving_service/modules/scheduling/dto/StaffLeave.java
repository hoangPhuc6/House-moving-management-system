package com.example.house_moving_service.modules.scheduling.dto;

import com.example.house_moving_service.modules.scheduling.enums.DowntimeReason;

import java.time.LocalDate;

/** Lịch nghỉ của nhân viên (staff.id), tính cả hai đầu. */
public record StaffLeave(Long staffId, DowntimeReason reason, LocalDate fromDate, LocalDate toDate, String note) {
}
