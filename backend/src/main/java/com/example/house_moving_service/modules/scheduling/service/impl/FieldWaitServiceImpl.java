package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.pricing.engine.NoteFormat;
import com.example.house_moving_service.modules.pricing.engine.WaitFeeCalculator;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.service.PriceBookLoader;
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
 * <p>Phí chờ tính lại trên tổng số phút theo bảng giá lúc dừng: Admin đổi giá WAIT_FEE / wait_free_minutes giữa hai lần
 * chờ thì giá mới áp cho cả các lần trước (hiếm, chấp nhận). WAIT_FEE đang tắt = không thu phí chờ: vẫn dừng được, phí 0.
 *
 * <p>Chuyển field_stage (FieldStageService), gửi quyết toán (FieldSettlementService) và khách xác nhận quyết toán đều
 * từ chối khi đồng hồ còn chạy (ERR_MOVING_WAIT_RUNNING), để lần chờ đang chạy luôn được cộng vào phí chờ.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class FieldWaitServiceImpl implements FieldWaitService {

    /** Bắt đầu chờ: đơn đã xếp đội (chờ ở điểm đi) hoặc đang chở (chờ ở điểm đến). */
    private static final Set<BookingStatus> STARTABLE = EnumSet.of(BookingStatus.ASSIGNED, BookingStatus.IN_TRANSIT);
    /**
     * Dừng chờ: thêm PENDING_PAYMENT_OR_CLAIM (đã bàn giao), để Leader quên dừng trước khi bàn giao vẫn dừng được và
     * phí chờ vẫn được tính trước thanh toán cuối.
     */
    private static final Set<BookingStatus> STOPPABLE = EnumSet.of(BookingStatus.ASSIGNED, BookingStatus.IN_TRANSIT,
            BookingStatus.PENDING_PAYMENT_OR_CLAIM);

    private final MovingScheduleRepository movingScheduleRepository;
    private final FieldLeaderGuard leaderGuard;
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final PriceBookLoader priceBookLoader;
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
        FieldStage stage = lockWithBookingIn(scheduleId, bookingId, STARTABLE);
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
        lockWithBookingIn(scheduleId, bookingId, STOPPABLE);
        LocalDateTime now = LocalDateTime.now(clock);
        if (movingScheduleRepository.stopWait(scheduleId, now) == 0) {
            throw new AppException(ErrorCode.ERR_MOVING_WAIT_NOT_RUNNING);
        }
        int total = movingScheduleRepository.findWaitState(scheduleId, now)
                .map(MovingScheduleRepository.WaitState::getWaitingMinutes)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId));
        BigDecimal fee = feeOf(total, priceBookLoader.load(), scheduleId);
        movingScheduleRepository.updateWaitFee(scheduleId, fee);
        bookingAuditLogger.log(bookingId, userId, MovingAuditAction.WAIT_STOPPED,
                "Dừng chờ khách (chuyến #" + scheduleId + "): tổng " + total + " phút, phí chờ "
                        + NoteFormat.money(fee) + " đ");
        log.info("Leader id: {} stopped waiting clock of schedule id: {}, total {} minutes, fee {}",
                userId, scheduleId, total, fee);
        return status(scheduleId, now);
    }

    // Khóa dòng chuyến rồi kiểm trạng thái đơn; trả field_stage đã đọc dưới khóa
    private FieldStage lockWithBookingIn(Integer scheduleId, Integer bookingId, Set<BookingStatus> allowed) {
        FieldStage stage = leaderGuard.lockFieldStage(scheduleId);
        BookingStatus bookingStatus = bookingWorkflowService.getSnapshot(bookingId).status();
        if (!allowed.contains(bookingStatus)) {
            log.warn("Reject waiting clock for booking id: {}, booking status is {}", bookingId, bookingStatus);
            throw new AppException(ErrorCode.ERR_MOVING_BOOKING_INVALID_STATUS);
        }
        return stage;
    }

    // WAIT_FEE đang tắt = không thu phí chờ: trả 0 thay vì ném lỗi, để dừng đồng hồ không bị rollback
    private static BigDecimal feeOf(int minutes, PriceBook book, Integer scheduleId) {
        try {
            return WaitFeeCalculator.waitFee(minutes, book);
        } catch (AppException e) {
            if (e.getErrorCode() != ErrorCode.ERR_PRICE_SERVICE_INACTIVE) {
                throw e;
            }
            log.warn("WAIT_FEE service is inactive, wait fee of schedule id: {} ({} minutes) set to 0",
                    scheduleId, minutes);
            return BigDecimal.ZERO;
        }
    }

    private WaitStatusResponse status(Integer scheduleId, LocalDateTime now) {
        MovingScheduleRepository.WaitState state = movingScheduleRepository.findWaitState(scheduleId, now)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId));
        int runningMinutes = state.getRunningMinutes() != null ? state.getRunningMinutes() : 0;
        int waitingMinutes = state.getWaitingMinutes() != null ? state.getWaitingMinutes() : 0;
        BigDecimal waitFee = state.getWaitFee() != null ? state.getWaitFee() : BigDecimal.ZERO;
        PriceBook book = priceBookLoader.load();
        boolean running = Boolean.TRUE.equals(state.getRunning());
        return WaitStatusResponse.builder()
                .running(running)
                .runningMinutes(runningMinutes)
                .waitingMinutes(waitingMinutes)
                .waitFee(waitFee)
                // Đồng hồ dừng thì đúng bằng waitFee đã ghi; đang chạy thì tính thêm lần đang chạy, để app hiện tăng dần
                .estimatedFee(running ? feeOf(waitingMinutes + runningMinutes, book, scheduleId) : waitFee)
                .freeMinutes(book.settings().waitFreeMinutes())
                .build();
    }
}
