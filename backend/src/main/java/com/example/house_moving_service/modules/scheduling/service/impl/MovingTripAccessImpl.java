package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.inventory.service.MovingTripAccess;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Cài đặt điểm mở rộng của inventory (phiếu vật tư): tra đơn của chuyến, kiểm Leader, chuyển field_stage khi nhận
 * vật tư. Chỉ phụ thuộc repository để không tạo vòng bean với inventory.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class MovingTripAccessImpl implements MovingTripAccess {

    private final MovingScheduleRepository movingScheduleRepository;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public Optional<Integer> findBookingIdOfSchedule(Integer scheduleId) {
        return scheduleId == null ? Optional.empty() : movingScheduleRepository.findBookingIdById(scheduleId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isLeader(Integer bookingId, Long userId) {
        return bookingId != null && userId != null && movingScheduleRepository.isLeaderOfBooking(bookingId, userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void lockTrip(Integer bookingId) {
        movingScheduleRepository.lockScheduledStartByBookingId(bookingId);
    }

    /** Bước hiện trường của chuyến thuộc đơn. Đơn chưa có chuyến → ERR_MOVING_SCHEDULE_NOT_FOUND. */
    @Transactional(readOnly = true)
    public FieldStage getFieldStage(Integer bookingId) {
        return movingScheduleRepository.findFieldStageByBookingId(bookingId)
                .map(FieldStage::valueOf)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, "đơn " + bookingId));
    }

    /**
     * Nhận vật tư: NOT_STARTED → MATERIALS_PICKED trong transaction của người gọi. Đã MATERIALS_PICKED thì không làm gì;
     * chuyến đã qua bước đó → ERR_MOVING_INVALID_STATUS (phiếu vật tư rollback theo).
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markMaterialsPicked(Integer bookingId, Long actorUserId) {
        int updated = movingScheduleRepository.updateFieldStage(bookingId, FieldStage.NOT_STARTED.name(),
                FieldStage.MATERIALS_PICKED.name(), LocalDateTime.now(clock));
        if (updated > 0) {
            log.info("Moving schedule of booking id: {} field stage NOT_STARTED -> MATERIALS_PICKED by user {}",
                    bookingId, actorUserId);
            return;
        }
        FieldStage current = getFieldStage(bookingId);
        if (current != FieldStage.MATERIALS_PICKED) {
            log.warn("Cannot mark materials picked for booking id: {}, field stage is {}", bookingId, current);
            throw new AppException(ErrorCode.ERR_MOVING_INVALID_STATUS);
        }
    }
}
