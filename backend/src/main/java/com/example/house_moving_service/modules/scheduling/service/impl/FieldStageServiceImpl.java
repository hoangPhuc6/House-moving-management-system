package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.inventory.service.MaterialSlipLookupService;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
import com.example.house_moving_service.modules.scheduling.config.MovingProperties;
import com.example.house_moving_service.modules.scheduling.dto.response.FieldStageResponse;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.service.FieldStageService;
import com.example.house_moving_service.modules.scheduling.util.MovingAuditAction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.Set;

/**
 * Chuyển field_stage bằng native SQL (entity chưa map cột). Khóa dòng chuyến trước (FieldLeaderGuard), rồi mới tới đơn
 * (transitionStatus), cùng thứ tự khóa với các thao tác khác của Leader. Thay cho start() / complete() cũ của
 * FieldMovingScheduleController (dùng cột status của schema cũ).
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class FieldStageServiceImpl implements FieldStageService {

    /** Sang WORKING: đơn đã xếp đội (IN_TRANSIT nếu đã bắt đầu bằng API cũ thì transitionStatus bỏ qua). */
    private static final Set<BookingStatus> START_STATUSES = EnumSet.of(BookingStatus.ASSIGNED, BookingStatus.IN_TRANSIT);

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    private final MovingScheduleRepository movingScheduleRepository;
    private final FieldLeaderGuard leaderGuard;
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final MaterialSlipLookupService materialSlipLookupService;
    private final QuotationLookupService quotationLookupService;
    private final MovingProperties movingProperties;
    private final Clock clock;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FieldStageResponse advance(Integer scheduleId, FieldStage to, Long userId) {
        Integer bookingId = leaderGuard.requireLeaderBooking(scheduleId, userId);
        FieldStage from = leaderGuard.lockFieldStage(scheduleId);
        if (to == null || !FieldStage.LEADER_NEXT.getOrDefault(from, Set.of()).contains(to)) {
            log.warn("Reject field stage {} -> {} for schedule id: {}", from, to, scheduleId);
            throw new AppException(ErrorCode.ERR_MOVING_INVALID_STATUS);
        }
        BookingStatus bookingStatus = bookingWorkflowService.getSnapshot(bookingId).status();
        Set<BookingStatus> allowed = to == FieldStage.WORKING ? START_STATUSES : EnumSet.of(BookingStatus.IN_TRANSIT);
        if (!allowed.contains(bookingStatus)) {
            log.warn("Reject field stage {} -> {} for booking id: {}, booking status is {}",
                    from, to, bookingId, bookingStatus);
            throw new AppException(ErrorCode.ERR_MOVING_BOOKING_INVALID_STATUS);
        }
        // Đồng hồ chờ phải dừng trước khi chuyển bước, để phí chờ được tính đủ
        if (movingScheduleRepository.isWaitRunning(scheduleId)) {
            throw new AppException(ErrorCode.ERR_MOVING_WAIT_RUNNING);
        }

        LocalDateTime now = LocalDateTime.now(clock);
        if (to == FieldStage.WORKING) {
            requireNotTooEarly(scheduleId, now);
            // Đơn có phiếu vật tư thì phải nhận vật tư (MATERIALS_PICKED) trước
            if (from == FieldStage.NOT_STARTED && materialSlipLookupService.hasSlip(bookingId)) {
                log.warn("Reject start of schedule id: {}, booking id: {} has a material slip not picked yet",
                        scheduleId, bookingId);
                throw new AppException(ErrorCode.ERR_MOVING_INVALID_STATUS);
            }
            if (quotationLookupService.hasPendingRevision(bookingId)) {
                throw new AppException(ErrorCode.ERR_MOVING_PENDING_ADJUSTMENT);
            }
            movingScheduleRepository.markActualStart(scheduleId, now);
        }
        if (movingScheduleRepository.updateFieldStage(bookingId, from.name(), to.name(), now) == 0) {
            throw new AppException(ErrorCode.ERR_MOVING_INVALID_STATUS);
        }

        String action = MovingAuditAction.FIELD_STAGE_PREFIX + to.name();
        if (to == FieldStage.WORKING && bookingStatus == BookingStatus.ASSIGNED) {
            bookingWorkflowService.transitionStatus(bookingId, BookingStatus.IN_TRANSIT, userId, action,
                    "Bắt đầu làm (chuyến #" + scheduleId + ")");
            bookingStatus = BookingStatus.IN_TRANSIT;
        } else {
            bookingAuditLogger.log(bookingId, userId, action, "Chuyến #" + scheduleId + ": " + from + " → " + to);
        }
        log.info("Leader id: {} moved schedule id: {} from {} to {}", userId, scheduleId, from, to);
        return FieldStageResponse.builder()
                .scheduleId(scheduleId)
                .bookingId(bookingId)
                .fieldStage(to)
                .bookingStatus(bookingStatus)
                .build();
    }

    /** Bắt đầu quá sớm làm sai actual_start_at, là mốc tính giờ làm thực tế lúc quyết toán. */
    private void requireNotTooEarly(Integer scheduleId, LocalDateTime now) {
        LocalDateTime scheduledStart = movingScheduleRepository.findScheduledStartAt(scheduleId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId));
        LocalDateTime earliest = scheduledStart.minusMinutes(movingProperties.getEarlyStartMinutes());
        if (now.isBefore(earliest)) {
            log.warn("Reject early start of schedule id: {}, scheduled at {}", scheduleId, scheduledStart);
            throw new AppException(ErrorCode.ERR_MOVING_INVALID_TIME, "chuyến hẹn lúc " + scheduledStart.format(TIME_FORMAT)
                    + ", chỉ được bắt đầu từ " + earliest.format(TIME_FORMAT));
        }
    }
}
