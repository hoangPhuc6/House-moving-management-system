package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.pricing.engine.NoteFormat;
import com.example.house_moving_service.modules.pricing.engine.WaitFeeCalculator;
import com.example.house_moving_service.modules.pricing.service.PriceBookLoader;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import com.example.house_moving_service.modules.scheduling.dto.response.WaitStatusResponse;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.service.FieldWaitService;
import com.example.house_moving_service.modules.scheduling.util.MovingAuditAction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

/**
 * Đồng hồ chờ khách. Cột wait_started_at, waiting_minutes, wait_fee chưa map vào entity nên đọc / ghi bằng native SQL;
 * số phút tính trong SQL. Bắt đầu / dừng khóa dòng chuyến trước (FieldLeaderGuard), cùng thứ tự khóa với các thao tác
 * khác của Leader, để field_stage vừa xét không đổi giữa chừng.
 *
 * <p>TODO(T-02): chuyển field_stage khi đồng hồ còn chạy phải từ chối hoặc tự dừng đồng hồ (gọi stop) để phí chờ được
 * tính; hiện chưa có luồng chuyển bước nên chưa chặn.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class FieldWaitServiceImpl implements FieldWaitService {

    /** Đơn đã xếp đội (chờ ở điểm đi) hoặc đang chở (chờ ở điểm đến). */
    private static final Set<BookingStatus> ACTIVE = EnumSet.of(BookingStatus.ASSIGNED, BookingStatus.IN_TRANSIT);

    private final MovingScheduleRepository movingScheduleRepository;
    private final FieldLeaderGuard leaderGuard;
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final PriceBookLoader priceBookLoader;
    private final PricingSettingsProvider pricingSettingsProvider;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public WaitStatusResponse get(Integer scheduleId, Long userId) {
        leaderGuard.requireLeaderBooking(scheduleId, userId);
        return status(scheduleId, LocalDateTime.now(clock));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WaitStatusResponse start(Integer scheduleId, Long userId) {
        Integer bookingId = leaderGuard.requireLeaderBooking(scheduleId, userId);
        FieldStage stage = lockActive(scheduleId, bookingId);
        if (!FieldStage.WAITABLE.contains(stage)) {
            log.warn("Reject wait start for schedule id: {}, field stage is {}", scheduleId, stage);
            throw new AppException(ErrorCode.ERR_MOVING_INVALID_STATUS);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (movingScheduleRepository.startWait(scheduleId, now) == 0) {
            throw new AppException(ErrorCode.ERR_MOVING_WAIT_RUNNING);
        }
        bookingAuditLogger.log(bookingId, userId, MovingAuditAction.WAIT_STARTED,
                "Bắt đầu chờ khách (chuyến #" + scheduleId + ")");
        log.info("Leader id: {} started waiting clock of schedule id: {} at {}", userId, scheduleId, now);
        return status(scheduleId, now);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WaitStatusResponse stop(Integer scheduleId, Long userId) {
        Integer bookingId = leaderGuard.requireLeaderBooking(scheduleId, userId);
        // Dừng được ở mọi bước, kể cả khi bước vừa đổi trong lúc đồng hồ chạy
        lockActive(scheduleId, bookingId);
        LocalDateTime now = LocalDateTime.now(clock);
        if (movingScheduleRepository.stopWait(scheduleId, now) == 0) {
            throw new AppException(ErrorCode.ERR_MOVING_WAIT_NOT_RUNNING);
        }
        int total = movingScheduleRepository.findWaitState(scheduleId, now)
                .map(MovingScheduleRepository.WaitState::getWaitingMinutes)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId));
        BigDecimal fee = WaitFeeCalculator.waitFee(total, priceBookLoader.load());
        movingScheduleRepository.updateWaitFee(scheduleId, fee);
        bookingAuditLogger.log(bookingId, userId, MovingAuditAction.WAIT_STOPPED,
                "Dừng chờ khách (chuyến #" + scheduleId + "): tổng " + total + " phút, phí chờ "
                        + NoteFormat.money(fee) + " đ");
        log.info("Leader id: {} stopped waiting clock of schedule id: {}, total {} minutes, fee {}",
                userId, scheduleId, total, fee);
        return status(scheduleId, now);
    }

    // Khóa dòng chuyến rồi kiểm đơn còn đang vận chuyển; trả field_stage đã đọc dưới khóa
    private FieldStage lockActive(Integer scheduleId, Integer bookingId) {
        FieldStage stage = leaderGuard.lockFieldStage(scheduleId);
        BookingStatus bookingStatus = bookingWorkflowService.getSnapshot(bookingId).status();
        if (!ACTIVE.contains(bookingStatus)) {
            log.warn("Reject waiting clock for booking id: {}, booking status is {}", bookingId, bookingStatus);
            throw new AppException(ErrorCode.ERR_MOVING_BOOKING_INVALID_STATUS);
        }
        return stage;
    }

    private WaitStatusResponse status(Integer scheduleId, LocalDateTime now) {
        MovingScheduleRepository.WaitState state = movingScheduleRepository.findWaitState(scheduleId, now)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId));
        Integer freeMinutes = pricingSettingsProvider.get().waitFreeMinutes();
        return WaitStatusResponse.builder()
                .running(Boolean.TRUE.equals(state.getRunning()))
                .runningMinutes(state.getRunningMinutes() != null ? state.getRunningMinutes() : 0)
                .waitingMinutes(state.getWaitingMinutes() != null ? state.getWaitingMinutes() : 0)
                .waitFee(state.getWaitFee() != null ? state.getWaitFee() : BigDecimal.ZERO)
                .freeMinutes(freeMinutes != null ? freeMinutes : 0)
                .build();
    }
}
