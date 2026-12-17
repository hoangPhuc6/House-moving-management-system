package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.scheduling.dto.response.FieldMovingScheduleResponse;
import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleStaffAssignment;
import com.example.house_moving_service.modules.scheduling.enums.AssignmentStatus;
import com.example.house_moving_service.modules.scheduling.mapper.MovingScheduleMapper;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.service.FieldMovingScheduleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class FieldMovingScheduleServiceImpl implements FieldMovingScheduleService {

    private final MovingScheduleRepository movingScheduleRepository;
    private final ScheduleStaffAssignmentRepository staffAssignmentRepository;
    private final ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final MovingScheduleMapper movingScheduleMapper;

    @Override
    @Transactional(readOnly = true)
    public FieldMovingScheduleResponse getDetail(Integer id, Long userId) {
        MovingSchedule schedule = movingScheduleRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, id));
        ScheduleStaffAssignment mine = staffAssignmentRepository.findByMovingScheduleIdAndStaffUserId(id, userId)
                .filter(ScheduleStaffAssignment::isActive)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_FORBIDDEN));
        Integer bookingId = schedule.getBooking().getId();
        List<Integer> ids = List.of(id);
        return movingScheduleMapper.toFieldResponse(schedule,
                bookingWorkflowService.getSnapshot(bookingId),
                bookingWorkflowService.getRoute(bookingId),
                mine,
                staffAssignmentRepository.findAllWithStaffByScheduleIds(ids),
                vehicleAssignmentRepository.findAllWithVehicleByScheduleIds(ids));
    }

    @Override
    @Transactional(readOnly = true)
    public List<FieldMovingScheduleResponse> getMySchedules(Long userId) {
        return staffAssignmentRepository.findAllActiveOfUser(userId, AssignmentStatus.ASSIGNED).stream()
                .map(movingScheduleMapper::toFieldSummary)
                .toList();
    }
}
