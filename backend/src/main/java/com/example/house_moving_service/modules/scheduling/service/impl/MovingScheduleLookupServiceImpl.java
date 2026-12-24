package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import com.example.house_moving_service.modules.scheduling.dto.response.MovingScheduleSnapshot;
import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleStaffAssignment;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.service.MovingScheduleLookupService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class MovingScheduleLookupServiceImpl implements MovingScheduleLookupService {

    private final MovingScheduleRepository movingScheduleRepository;
    private final ScheduleStaffAssignmentRepository staffAssignmentRepository;
    private final PricingSettingsProvider pricingSettingsProvider;
    private final Clock clock;

    @Override
    public MovingSchedule getReference(Integer scheduleId) {
        if (scheduleId == null || !movingScheduleRepository.existsById(scheduleId)) {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId);
        }
        return movingScheduleRepository.getReferenceById(scheduleId);
    }

    @Override
    @Transactional(readOnly = true)
    public MovingScheduleSnapshot getSnapshot(Integer scheduleId) {
        if (scheduleId == null) {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, (Object) null);
        }
        return toSnapshot(movingScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MovingScheduleSnapshot lockForUpdate(Integer scheduleId) {
        if (scheduleId == null) {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, (Object) null);
        }
        return toSnapshot(movingScheduleRepository.findByIdForUpdate(scheduleId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId)));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isAssigned(Integer scheduleId, Long userId) {
        if (scheduleId == null || userId == null) {
            return false;
        }
        // Tra theo staff.user_id (users.id); dòng phân công unique theo chuyến + nhân viên
        return staffAssignmentRepository.findByMovingScheduleIdAndStaffUserId(scheduleId, userId)
                .map(ScheduleStaffAssignment::isActive)
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal findWaitFee(Integer bookingId) {
        if (bookingId == null) {
            return BigDecimal.ZERO;
        }
        return movingScheduleRepository.findWaitFeeByBookingId(bookingId).orElse(BigDecimal.ZERO);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isHandoverConfirmed(Integer bookingId) {
        return bookingId != null && movingScheduleRepository.isHandoverConfirmed(bookingId).orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<LocalDateTime> findScheduledStart(Integer bookingId) {
        return bookingId == null ? Optional.empty()
                : movingScheduleRepository.findScheduledStartAtByBookingId(bookingId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isWithinClaimWindow(Integer bookingId) {
        if (bookingId == null) {
            return false;
        }
        int hours = pricingSettingsProvider.get().claimWindowHours();
        return movingScheduleRepository.isWithinClaimWindow(bookingId, LocalDateTime.now(clock), hours).orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<LocalDateTime> findClaimDeadline(Integer bookingId) {
        if (bookingId == null) {
            return Optional.empty();
        }
        int hours = pricingSettingsProvider.get().claimWindowHours();
        return movingScheduleRepository.findHandoverConfirmedAt(bookingId).map(at -> at.plusHours(hours));
    }

    private static MovingScheduleSnapshot toSnapshot(MovingSchedule schedule) {
        return MovingScheduleSnapshot.builder()
                .id(schedule.getId())
                .bookingId(schedule.getBooking() != null ? schedule.getBooking().getId() : null)
                .fieldStage(schedule.currentFieldStage())
                .build();
    }
}
