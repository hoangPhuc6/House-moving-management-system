package com.example.house_moving_service.modules.quotation.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.pricing.engine.NoteFormat;
import com.example.house_moving_service.modules.quotation.dto.response.DepositQuote;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.repository.QuotationRepository;
import com.example.house_moving_service.modules.quotation.service.QuoteDepositService;
import com.example.house_moving_service.modules.quotation.util.QuotationAuditAction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@Slf4j
@RequiredArgsConstructor
public class QuoteDepositServiceImpl implements QuoteDepositService {

    /** Khách chưa phản hồi, hoặc đã bấm chấp nhận mà chưa cọc (job hết hạn vẫn xử lý bản này khi quá hạn). */
    private static final Set<QuotationStatus> DEPOSIT_STATUSES = EnumSet.of(QuotationStatus.SENT, QuotationStatus.ACCEPTED);

    private final QuotationRepository quotationRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final QuoteSlotGuard quoteSlotGuard;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public Optional<DepositQuote> findDepositQuote(Integer bookingId) {
        return quotationRepository.findTopByBookingIdOrderByVersionDesc(bookingId)
                .filter(q -> q.getValidUntil() != null && DEPOSIT_STATUSES.contains(q.getStatus()))
                .map(q -> new DepositQuote(q.getId(), q.getVersion(), q.getStatus(), q.getFinalAmount(),
                        q.getDepositRequired(), q.getValidUntil()));
    }

    @Override
    @Transactional(readOnly = true)
    public void ensureSlotFree(Integer bookingId) {
        quotationRepository.findTopByBookingIdOrderByVersionDesc(bookingId)
                .filter(q -> q.getValidUntil() != null && DEPOSIT_STATUSES.contains(q.getStatus()))
                .filter(q -> !quoteSlotGuard.shortagesOf(q).isEmpty())
                .ifPresent(q -> {
                    throw new AppException(ErrorCode.ERR_BOOKING_SLOT_FULL);
                });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void acceptOnDeposit(Integer bookingId, Integer quotationId, Long actorUserId) {
        Quotation quotation = quotationRepository.findByIdAndBookingId(quotationId, bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_QUOTATION_NOT_FOUND, quotationId));
        // Tiền đã về thì vẫn nhận; hai khách cùng chuyển một lúc thì để lại dấu cho Điều phối gọi đổi giờ
        if (!quoteSlotGuard.shortagesOf(quotation).isEmpty()) {
            bookingAuditLogger.log(bookingId, null, QuotationAuditAction.SLOT_FULL,
                    "Khung giờ này đã kín xe hoặc người lúc nhận cọc. Điều phối sẽ gọi khách để chốt giờ khác");
        }
        if (quotation.getStatus() == QuotationStatus.ACCEPTED) {
            // Khách đã bấm chấp nhận trước khi cọc: final_amount đã ghi lúc đó
            return;
        }
        if (quotation.getStatus() != QuotationStatus.SENT) {
            throw new AppException(ErrorCode.ERR_QUOTATION_INVALID_STATUS);
        }

        List<Quotation> previous = quotationRepository.findAllByBookingIdAndStatusIn(bookingId,
                EnumSet.of(QuotationStatus.ACCEPTED));
        previous.forEach(q -> q.setStatus(QuotationStatus.SUPERSEDED));
        quotationRepository.saveAll(previous);

        quotation.setStatus(QuotationStatus.ACCEPTED);
        quotation.setAcceptedAt(LocalDateTime.now(clock));
        Quotation saved = quotationRepository.save(quotation);

        bookingWorkflowService.recordAcceptedQuote(bookingId, saved.getFinalAmount(), actorUserId);
        bookingAuditLogger.log(bookingId, actorUserId, QuotationAuditAction.QUOTE_ACCEPTED,
                "Khách chuyển cọc, chấp nhận báo giá phiên bản " + saved.getVersion() + ": "
                        + NoteFormat.money(saved.getFinalAmount()) + " đ");
        log.info("Quotation id: {} (version {}) of booking id: {} accepted on deposit", saved.getId(),
                saved.getVersion(), bookingId);
    }
}
