package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.modules.scheduling.helper.TripActivity;
import com.example.house_moving_service.modules.scheduling.repository.ResourceDowntimeRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.survey.service.StaffExternalScheduleChecker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Cài đặt interface của module survey: khi điều phối xếp lịch khảo sát, survey hỏi nhân viên (users.id) có đang bận
 * chuyến vận chuyển còn giữ người trùng giờ, hoặc có lịch nghỉ (resource_downtimes) trong các ngày đó không.
 * Theo yêu cầu của survey, bean này không phụ thuộc SurveyStaffScheduleService.
 */
@Component
@RequiredArgsConstructor
public class MovingStaffScheduleChecker implements StaffExternalScheduleChecker {

    private final ScheduleStaffAssignmentRepository staffAssignmentRepository;
    private final ResourceDowntimeRepository downtimeRepository;

    @Override
    @Transactional(readOnly = true)
    public boolean isBusy(Long staffId, LocalDateTime start, LocalDateTime end) {
        if (staffId == null || start == null || end == null || !end.isAfter(start)) {
            return false;
        }
        return staffAssignmentRepository.hasActiveTripOfUser(staffId, start, end)
                || downtimeRepository.existsForStaffUser(staffId, TripActivity.firstDay(start), TripActivity.lastDay(end));
    }
}
