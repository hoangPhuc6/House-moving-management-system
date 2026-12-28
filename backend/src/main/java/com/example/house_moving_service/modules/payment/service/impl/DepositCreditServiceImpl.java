package com.example.house_moving_service.modules.payment.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.payment.dto.response.ApplyDepositCreditResponse;
import com.example.house_moving_service.modules.payment.dto.response.DepositCreditResponse;
import com.example.house_moving_service.modules.payment.entity.DepositCredit;
import com.example.house_moving_service.modules.payment.entity.Payment;
import com.example.house_moving_service.modules.payment.repository.DepositCreditRepository;
import com.example.house_moving_service.modules.payment.repository.PaymentRepository;
import com.example.house_moving_service.modules.payment.service.DepositConfirmationService;
import com.example.house_moving_service.modules.payment.service.DepositCreditService;
import com.example.house_moving_service.modules.quotation.dto.response.DepositQuote;
import com.example.house_moving_service.modules.quotation.service.QuoteDepositService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class DepositCreditServiceImpl implements DepositCreditService {

    private final DepositCreditRepository creditRepository;
    private final PaymentRepository paymentRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final QuoteDepositService quoteDepositService;
    private final DepositConfirmationService depositConfirmationService;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<DepositCreditResponse> findUsable(Long customerUserId) {
        return creditRepository.findUsable(customerUserId, LocalDateTime.now(clock)).stream()
                .map(c -> DepositCreditResponse.builder()
                        .id(c.getId())
                        .amount(c.getAmount())
                        .expiresAt(c.getExpiresAt())
                        .sourceBookingCode(c.getSourceBooking().getBookingCode())
                        .reservedBookingId(c.getReservedBookingId())
                        .build())
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ApplyDepositCreditResponse apply(Integer bookingId, Long customerUserId) {
        lockOwned(bookingId, customerUserId);
        LocalDateTime now = LocalDateTime.now(clock);
        DepositQuote quote = quoteDepositService.findDepositQuote(bookingId)
                .filter(q -> q.validUntil() == null || q.validUntil().isAfter(now))
                .orElseThrow(() -> new AppException(ErrorCode.ERR_DEPOSIT_NOT_AVAILABLE));
        quoteDepositService.ensureSlotFree(bookingId);
        List<DepositCredit> credits = creditRepository.lockUsable(customerUserId, now);
        if (credits.isEmpty()) {
            throw new AppException(ErrorCode.ERR_DEPOSIT_CREDIT_NOT_AVAILABLE);
        }
        credits.forEach(c -> c.setReservedBookingId(bookingId));
        creditRepository.saveAllAndFlush(credits);
        BigDecimal total = credits.stream().map(DepositCredit::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        // Khách có thể đã chuyển một phần trước khi chọn dùng cọc bảo lưu
        BigDecimal received = paymentRepository.findHeldDeposits(bookingId).stream().map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal missing = quote.depositRequired().subtract(received).subtract(total);
        boolean enough = missing.signum() <= 0;
        if (enough) {
            depositConfirmationService.confirmByCredit(bookingId, customerUserId);
        }
        log.info("Customer user id: {} applied deposit credit {} to booking id: {} (confirmed = {})", customerUserId, total,
                bookingId, enough);
        return ApplyDepositCreditResponse.builder()
                .confirmed(enough)
                .creditApplied(enough ? total.min(quote.finalAmount().subtract(received).max(BigDecimal.ZERO)) : total)
                .remaining(missing.max(BigDecimal.ZERO))
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmReceived(Integer bookingId, Long customerUserId) {
        lockOwned(bookingId, customerUserId);
        quoteDepositService.ensureSlotFree(bookingId);
        depositConfirmationService.confirmByCredit(bookingId, customerUserId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void release(Integer bookingId, Long customerUserId) {
        lockOwned(bookingId, customerUserId);
        List<DepositCredit> credits = creditRepository.lockReserved(bookingId, LocalDateTime.now(clock));
        credits.forEach(c -> c.setReservedBookingId(null));
        creditRepository.saveAll(credits);
    }

    // Chủ đơn trước, rồi khóa đơn (đơn → khoản bảo lưu); chỉ đơn đang chờ cọc
    private void lockOwned(Integer bookingId, Long customerUserId) {
        BookingSnapshot owner = bookingWorkflowService.getSnapshot(bookingId);
        if (owner.customerUserId() == null || !owner.customerUserId().equals(customerUserId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }
        if (bookingWorkflowService.lockForUpdate(bookingId).status() != BookingStatus.SURVEYED_PENDING_CONFIRM) {
            throw new AppException(ErrorCode.ERR_DEPOSIT_NOT_AVAILABLE);
        }
    }
}
