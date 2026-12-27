package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.inventory.service.MaterialSlipLookupService;
import com.example.house_moving_service.modules.quotation.dto.response.RevisionSummary;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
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

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class FieldMovingScheduleServiceImpl implements FieldMovingScheduleService {

    private final MovingScheduleRepository movingScheduleRepository;
    private final ScheduleStaffAssignmentRepository staffAssignmentRepository;
    private final ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final MovingScheduleMapper movingScheduleMapper;
    private final QuotationLookupService quotationLookupService;
    private final MaterialSlipLookupService materialSlipLookupService;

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
                vehicleAssignmentRepository.findAllWithVehicleByScheduleIds(ids),
                mine.isLeader() ? fieldRevisions(schedule, bookingId) : null,
                materialSlipLookupService.needsPickup(bookingId));
    }

    // Phát sinh chỉ lập được trước khi bắt đầu làm; bản không hạn lập sau đó là quyết toán, không hiện ở đây
    private List<RevisionSummary> fieldRevisions(MovingSchedule schedule, Integer bookingId) {
        LocalDateTime startedAt = schedule.getActualStartAt();
        return quotationLookupService.findRevisions(bookingId).stream()
                .filter(r -> startedAt == null || r.createdAt() == null || r.createdAt().isBefore(startedAt))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<FieldMovingScheduleResponse> getMySchedules(Long userId) {
        return staffAssignmentRepository.findAllActiveOfUser(userId, AssignmentStatus.ASSIGNED).stream()
                .map(movingScheduleMapper::toFieldSummary)
                .toList();
    }
}
