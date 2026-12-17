package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.pricing.engine.NoteFormat;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.service.QuoteRevisionService;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateSettlementRequest;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.mapper.QuoteChangesMapper;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.service.FieldSettlementService;
import com.example.house_moving_service.modules.scheduling.util.MovingAuditAction;
import com.example.house_moving_service.modules.survey.service.SurveyCrewService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Khóa dòng chuyến (FieldLeaderGuard) rồi mới tới đơn (revise khóa đơn). Giờ hệ thống ghi (recordedHours) tính từ
 * actual_start_at tới lúc gửi; Leader nhập giờ khác số này thì engine bắt buộc hoursReason.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class FieldSettlementServiceImpl implements FieldSettlementService {

    private final MovingScheduleRepository movingScheduleRepository;
    private final FieldLeaderGuard leaderGuard;
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final SurveyCrewService surveyCrewService;
    private final QuoteRevisionService quoteRevisionService;
    private final Clock clock;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QuotationResponse send(Integer scheduleId, CreateSettlementRequest request, Long userId) {
        Integer bookingId = leaderGuard.requireLeaderBooking(scheduleId, userId);
        FieldStage stage = leaderGuard.lockFieldStage(scheduleId);
        if (stage != FieldStage.ARRIVED) {
            log.warn("Reject settlement for schedule id: {}, field stage is {}", scheduleId, stage);
            throw new AppException(ErrorCode.ERR_MOVING_INVALID_STATUS);
        }
        // Lần chờ đang chạy chưa được cộng vào wait_fee: phải dừng trước khi quyết toán
        if (movingScheduleRepository.isWaitRunning(scheduleId)) {
            throw new AppException(ErrorCode.ERR_MOVING_WAIT_RUNNING);
        }
        // Đơn trọn gói: mọi món đồ phải có tình trạng lúc giao (căn cứ khiếu nại)
        if (isFullPackage(bookingId) && surveyCrewService.getItemsForMoving(bookingId).stream()
                .anyMatch(item -> item.getDropoffCondition() == null)) {
            throw new AppException(ErrorCode.ERR_MOVING_DROPOFF_INCOMPLETE);
        }

        LocalDateTime now = LocalDateTime.now(clock);
        CreateSettlementRequest body = request != null ? request : new CreateSettlementRequest();
        BigDecimal recordedHours = movingScheduleRepository.findRecordedHours(scheduleId, now).orElse(null);
        QuoteChanges changes = QuoteChangesMapper.fromSettlement(body, recordedHours);
        QuotationResponse result = quoteRevisionService.revise(bookingId, changes, userId,
                QuoteChangesMapper.trimToNull(body.getNote()), true);
        bookingAuditLogger.log(bookingId, userId, MovingAuditAction.SETTLEMENT_SENT,
                "Gửi quyết toán (chuyến #" + scheduleId + "): phiên bản " + result.getVersion() + ", "
                        + NoteFormat.money(result.getFinalAmount()) + " đ");
        log.info("Leader id: {} sent settlement of booking id: {} (schedule id: {}): version {}, recorded hours {}",
                userId, bookingId, scheduleId, result.getVersion(), recordedHours);
        return result;
    }

    private boolean isFullPackage(Integer bookingId) {
        return bookingWorkflowService.getReference(bookingId).getServiceMode() == ServiceMode.FULL_PACKAGE;
    }
}
