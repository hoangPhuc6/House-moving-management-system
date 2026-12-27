package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.modules.scheduling.service.DepositPaidGateway;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.quotation.dto.response.EffectiveQuotation;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
import com.example.house_moving_service.modules.quotation.service.QuoteService;
import com.example.house_moving_service.modules.scheduling.dto.response.SettlementResponse;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.event.HandoverConfirmedEvent;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.service.CustomerSettlementService;
import com.example.house_moving_service.modules.scheduling.util.MovingAuditAction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.function.IntConsumer;

/**
 * Kiểm chủ đơn trước (đọc snapshot, không khóa) để không lộ / không khóa chuyến của đơn người khác; sau đó khóa chuyến
 * (FieldLeaderGuard) rồi mới tới đơn (acceptQuotation, transitionStatus), cùng thứ tự khóa với thao tác của Leader.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class CustomerSettlementServiceImpl implements CustomerSettlementService {

    private final MovingScheduleRepository movingScheduleRepository;
    private final FieldLeaderGuard leaderGuard;
    private final BookingWorkflowService bookingWorkflowService;
    private final QuotationLookupService quotationLookupService;
    private final QuoteService quoteService;
    private final ApplicationEventPublisher eventPublisher;
    private final DepositPaidGateway depositPaidGateway;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public SettlementResponse get(Integer bookingId, Long customerUserId) {
        requireOwner(bookingId, customerUserId);
        return view(bookingId, scheduleIdOf(bookingId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SettlementResponse confirm(Integer bookingId, Long customerUserId) {
        requireOwner(bookingId, customerUserId);
        return confirm(bookingId, customerUserId, id -> quoteService.acceptQuotation(bookingId, id, customerUserId),
                "Khách xác nhận quyết toán, bắt đầu tính hạn khiếu nại");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SettlementResponse confirmOnBehalf(Integer bookingId, String reason, Long adminUserId) {
        return confirm(bookingId, adminUserId, id -> quoteService.acceptOnBehalf(bookingId, id, adminUserId),
                "Admin xác nhận quyết toán thay khách, bắt đầu tính hạn khiếu nại. Lý do: " + reason.trim());
    }

    private SettlementResponse confirm(Integer bookingId, Long actorUserId, IntConsumer acceptPending, String note) {
        Integer scheduleId = scheduleIdOf(bookingId);
        FieldStage stage = leaderGuard.lockFieldStage(scheduleId);
        if (stage != FieldStage.ARRIVED) {
            log.warn("Reject settlement confirm for booking id: {}, field stage is {}", bookingId, stage);
            throw new AppException(ErrorCode.ERR_MOVING_INVALID_STATUS);
        }
        if (!movingScheduleRepository.isSettlementSent(bookingId)) {
            throw new AppException(ErrorCode.ERR_SETTLEMENT_NOT_SENT);
        }
        // Từ chối quyết toán = chưa đồng ý số tiền (khác bản phát sinh D-04): không bàn giao theo giá cũ
        if (quotationLookupService.isLatestRejected(bookingId)) {
            throw new AppException(ErrorCode.ERR_SETTLEMENT_REJECTED);
        }
        if (movingScheduleRepository.isWaitRunning(scheduleId)) {
            throw new AppException(ErrorCode.ERR_MOVING_WAIT_RUNNING);
        }

        // Xác nhận một lần: có bản quyết toán đang chờ thì khách chấp nhận luôn bản đó
        Optional<Integer> pendingId = quotationLookupService.findPendingRevisionId(bookingId);
        pendingId.ifPresent(acceptPending::accept);

        LocalDateTime now = LocalDateTime.now(clock);
        if (movingScheduleRepository.confirmHandover(scheduleId, now) == 0) {
            throw new AppException(ErrorCode.ERR_MOVING_INVALID_STATUS);
        }
        bookingWorkflowService.transitionStatus(bookingId, BookingStatus.PENDING_PAYMENT_OR_CLAIM, actorUserId,
                MovingAuditAction.SETTLEMENT_CONFIRMED, note);
        eventPublisher.publishEvent(new HandoverConfirmedEvent(bookingId, actorUserId));
        log.info("User {} confirmed settlement of booking id: {} (schedule id: {}, accepted pending version: {})",
                actorUserId, bookingId, scheduleId, pendingId.isPresent());
        return view(bookingId, scheduleId);
    }

    private void requireOwner(Integer bookingId, Long customerUserId) {
        BookingSnapshot snapshot = bookingWorkflowService.getSnapshot(bookingId);
        if (snapshot.customerUserId() == null || !snapshot.customerUserId().equals(customerUserId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }
    }

    private Integer scheduleIdOf(Integer bookingId) {
        return movingScheduleRepository.findScheduleIdByBookingId(bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, bookingId));
    }

    private SettlementResponse view(Integer bookingId, Integer scheduleId) {
        Optional<Integer> pendingId = quotationLookupService.findPendingRevisionId(bookingId);
        Integer quotationId = pendingId.or(() -> quotationLookupService.findEffective(bookingId)
                        .map(EffectiveQuotation::id))
                .orElseThrow(() -> new AppException(ErrorCode.ERR_QUOTATION_NO_EFFECTIVE));
        QuotationResponse quotation = quoteService.getQuotation(bookingId, quotationId);

        BigDecimal waitFee = movingScheduleRepository.findWaitFeeByBookingId(bookingId).orElse(BigDecimal.ZERO);
        // Cọc đã thu thật, cùng công thức với thanh toán cuối (Admin có thể nhận cọc khác số yêu cầu)
        BigDecimal deposit = orZero(depositPaidGateway.findDepositPaid(bookingId));
        BigDecimal amountDue = orZero(quotation.getFinalAmount()).add(waitFee).subtract(deposit);
        Optional<LocalDateTime> confirmedAt = movingScheduleRepository.findHandoverConfirmedAt(bookingId);
        return SettlementResponse.builder()
                .quotation(quotation)
                .pendingAcceptance(pendingId.isPresent())
                .waitFee(waitFee)
                .depositAmount(deposit)
                .amountDue(amountDue)
                .fieldStage(movingScheduleRepository.findFieldStageByBookingId(bookingId)
                        .map(FieldStage::valueOf).orElse(null))
                .sent(movingScheduleRepository.isSettlementSent(bookingId))
                .rejected(quotationLookupService.isLatestRejected(bookingId))
                .waitRunning(movingScheduleRepository.isWaitRunning(scheduleId))
                .confirmed(confirmedAt.isPresent())
                .handoverConfirmedAt(confirmedAt.orElse(null))
                .build();
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }
}
