package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.modules.identity.service.AccountWorkloadGateway;
import com.example.house_moving_service.modules.scheduling.enums.AssignmentStatus;
import com.example.house_moving_service.modules.scheduling.helper.TripActivity;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/** Chuyến còn giữ nhân viên (xem {@link TripActivity}). */
@Component
@RequiredArgsConstructor
public class MovingAccountWorkload implements AccountWorkloadGateway {

    private final ScheduleStaffAssignmentRepository staffAssignmentRepository;

    @Override
    public List<String> findOpenWork(Long userId) {
        return staffAssignmentRepository.findOpenBookingCodesOfUser(userId, AssignmentStatus.ASSIGNED,
                        TripActivity.ACTIVE_BOOKING_STATUSES, TripActivity.RELEASED_STAGE).stream()
                .map(code -> "chuyến của đơn " + code)
                .toList();
    }
}
