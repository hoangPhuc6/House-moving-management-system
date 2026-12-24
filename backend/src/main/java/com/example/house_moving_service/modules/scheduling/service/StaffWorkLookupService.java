package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.scheduling.dto.StaffLeave;
import com.example.house_moving_service.modules.scheduling.dto.TripWork;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Công việc và lịch nghỉ của nhân viên theo khoảng thời gian, dành cho module tính lương. Chỉ đọc. */
public interface StaffWorkLookupService {

    /** Công trên các chuyến khách xác nhận bàn giao trong [from, to), sớm nhất trước. */
    List<TripWork> findTripWork(LocalDateTime from, LocalDateTime to);

    /** Lịch nghỉ của một nhân viên (staff.id) giao với [fromDate, toDate]. */
    List<StaffLeave> findLeaves(Long staffId, LocalDate fromDate, LocalDate toDate);
}
