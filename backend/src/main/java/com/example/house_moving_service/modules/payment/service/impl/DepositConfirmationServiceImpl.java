package com.example.house_moving_service.modules.payment.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.payment.dto.request.DepositReceipt;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;
import com.example.house_moving_service.modules.payment.entity.Payment;
import com.example.house_moving_service.modules.payment.enums.PaymentMethod;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.mapper.PaymentMapper;
import com.example.house_moving_service.modules.payment.repository.PaymentRepository;
import com.example.house_moving_service.modules.payment.service.DepositConfirmationService;
import com.example.house_moving_service.modules.payment.util.PaymentAuditAction;
import com.example.house_moving_service.modules.pricing.engine.NoteFormat;
import com.example.house_moving_service.modules.quotation.dto.response.DepositQuote;
import com.example.house_moving_service.modules.quotation.service.QuoteDepositService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
@Slf4j
@RequiredArgsConstructor
public class DepositConfirmationServiceImpl implements DepositConfirmationService {

    private final PaymentRepository paymentRepository;
    private final PaymentMapper paymentMapper;
    private final BookingWorkflowService bookingWorkflowService;
    private final QuoteDepositService quoteDepositService;
    private final DepositCreditLedger creditLedger;
    private final Clock clock;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentResponse confirmDeposit(DepositReceipt receipt) {
        if (receipt.amount() == null || receipt.amount().signum() <= 0) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "số tiền cọc phải lớn hơn 0");
        }

        // Khóa đơn trước rồi mới kiểm mã giao dịch: hai lần SePay gửi cùng lúc sẽ chạy lần lượt, lần sau thấy phiếu
        // của lần trước và trả về luôn
        BookingSnapshot booking = bookingWorkflowService.lockForUpdate(receipt.bookingId());
        String transactionCode = trimToNull(receipt.transactionCode());
        if (transactionCode != null) {
            Optional<Payment> existing = paymentRepository.findByTransactionCode(transactionCode);
            if (existing.isPresent()) {
                log.info("Deposit transaction {} already recorded as payment id: {}, skip", transactionCode,
                        existing.get().getId());
                return paymentMapper.toResponse(existing.get());
            }
        }

        Optional<DepositQuote> quote = quoteDepositService.findDepositQuote(receipt.bookingId());
        LocalDateTime paidAt = receipt.paidAt() != null ? receipt.paidAt() : LocalDateTime.now(clock);
        // Khách chọn dùng cọc bảo lưu thì chỉ phải chuyển phần còn thiếu
        BigDecimal credit = creditLedger.reserved(receipt.bookingId(), paidAt);
        String problem = findProblem(booking, quote.orElse(null), receipt.amount().add(credit), paidAt);
        if (problem != null && receipt.strict()) {
            throw new AppException(ErrorCode.ERR_DEPOSIT_NOT_ACCEPTABLE, problem);
        }

        Payment payment = Payment.builder()
                .booking(bookingWorkflowService.getReference(receipt.bookingId()))
                .paymentType(PaymentType.DEPOSIT)
                .paymentMethod(receipt.method() != null ? receipt.method() : PaymentMethod.BANK_TRANSFER)
                .amount(receipt.amount())
                .transactionCode(transactionCode)
                .note(trimToNull(receipt.note()))
                .build();

        if (problem != null) {
            // Tiền đã vào tài khoản: giữ lại phiếu chờ để Admin xác nhận hoặc từ chối rồi hoàn tiền
            payment.setStatus(PaymentStatus.PENDING);
            payment.setNote(appendNote(payment.getNote(), "Chờ Admin xử lý: " + problem));
            Payment saved = paymentRepository.save(payment);
            log.warn("Deposit for booking id: {} kept PENDING (payment id: {}): {}", receipt.bookingId(),
                    saved.getId(), problem);
            return paymentMapper.toResponse(saved);
        }

        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setConfirmedBy(toUserId(receipt.confirmedBy()));
        payment.setConfirmedAt(paidAt);
        Payment saved = paymentRepository.save(payment);
        BigDecimal used = creditLedger.consume(receipt.bookingId(),
                quote.get().finalAmount().subtract(saved.getAmount()), paidAt);
        acceptAndSchedule(receipt.bookingId(), quote.get(), receivedNote(saved, used, receipt.confirmedBy()),
                receipt.confirmedBy());
        return paymentMapper.toResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentResponse approvePendingDeposit(Payment payment, Long staffId) {
        if (payment.getPaymentType() != PaymentType.DEPOSIT || payment.getStatus() != PaymentStatus.PENDING) {
            throw new AppException(ErrorCode.ERR_PAYMENT_INVALID_STATUS, payment.getStatus());
        }
        Integer bookingId = payment.getBooking().getId();
        BookingSnapshot booking = bookingWorkflowService.lockForUpdate(bookingId);
        Optional<DepositQuote> quote = quoteDepositService.findDepositQuote(bookingId);
        // Admin đã xem và quyết định nhận nên không kiểm số tiền và hạn báo giá
        String problem = findProblem(booking, quote.orElse(null), payment.getAmount(), null);
        if (problem != null) {
            throw new AppException(ErrorCode.ERR_DEPOSIT_NOT_ACCEPTABLE, problem);
        }

        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setConfirmedBy(toUserId(staffId));
        payment.setConfirmedAt(LocalDateTime.now(clock));
        Payment saved = paymentRepository.save(payment);
        BigDecimal used = creditLedger.consume(bookingId, quote.get().finalAmount().subtract(saved.getAmount()),
                LocalDateTime.now(clock));
        acceptAndSchedule(bookingId, quote.get(), receivedNote(saved, used, staffId), staffId);
        return paymentMapper.toResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmByCredit(Integer bookingId, Long customerUserId) {
        LocalDateTime now = LocalDateTime.now(clock);
        BookingSnapshot booking = bookingWorkflowService.lockForUpdate(bookingId);
        Optional<DepositQuote> quote = quoteDepositService.findDepositQuote(bookingId);
        String problem = findProblem(booking, quote.orElse(null), creditLedger.reserved(bookingId, now), now);
        if (problem != null) {
            throw new AppException(ErrorCode.ERR_DEPOSIT_NOT_ACCEPTABLE, problem);
        }
        BigDecimal used = creditLedger.consume(bookingId, quote.get().finalAmount(), now);
        acceptAndSchedule(bookingId, quote.get(), "Khách dùng " + NoteFormat.money(used) + " đ cọc bảo lưu", customerUserId);
    }

    /**
     * Lý do không nhận cọc được; null = nhận được.
     *
     * @param paidAt lúc khách chuyển tiền, để so với hạn báo giá; null = Admin đã quyết định nhận, bỏ qua hạn và số tiền
     */
    private static String findProblem(BookingSnapshot booking, DepositQuote quote, BigDecimal amount,
                                      LocalDateTime paidAt) {
        if (booking.status() != BookingStatus.SURVEYED_PENDING_CONFIRM) {
            return "đơn " + booking.bookingCode() + " đang ở trạng thái " + booking.status() + ", không còn chờ cọc";
        }
        if (quote == null) {
            return "đơn " + booking.bookingCode() + " chưa có báo giá chờ cọc";
        }
        if (paidAt != null && quote.validUntil() != null && !quote.validUntil().isAfter(paidAt)) {
            return "báo giá của đơn " + booking.bookingCode() + " đã quá hạn chốt và cọc";
        }
        // Dời giờ đi lên sớm hơn sau khi gửi báo giá: hạn báo giá còn mà giờ đi đã qua
        if (paidAt != null && booking.desiredStartAt() != null && !booking.desiredStartAt().isAfter(paidAt)) {
            return "đơn " + booking.bookingCode() + " đã qua giờ xe đi";
        }
        if (paidAt != null && amount.compareTo(quote.depositRequired()) < 0) {
            return "chuyển thiếu: nhận " + NoteFormat.money(amount) + " đ, cần "
                    + NoteFormat.money(quote.depositRequired()) + " đ";
        }
        return null;
    }

    /** Báo giá chờ cọc → ACCEPTED (ghi final_amount), đơn → QUOTED_PENDING_SCHEDULE; cùng transaction với phiếu. */
    private void acceptAndSchedule(Integer bookingId, DepositQuote quote, String note, Long actorUserId) {
        quoteDepositService.acceptOnDeposit(bookingId, quote.quotationId(), actorUserId);
        bookingWorkflowService.transitionStatus(bookingId, BookingStatus.QUOTED_PENDING_SCHEDULE, actorUserId,
                PaymentAuditAction.DEPOSIT_CONFIRMED, note);
        log.info("Deposit confirmed, booking id: {} -> QUOTED_PENDING_SCHEDULE", bookingId);
    }

    private static String receivedNote(Payment payment, BigDecimal creditUsed, Long actorUserId) {
        return "Nhận cọc " + NoteFormat.money(payment.getAmount()) + " đ"
                + (actorUserId == null ? " qua SePay" : "")
                + (payment.getTransactionCode() != null ? ", mã giao dịch " + payment.getTransactionCode() : "")
                + (creditUsed.signum() > 0 ? ", cộng " + NoteFormat.money(creditUsed) + " đ cọc bảo lưu" : "");
    }

    private static Integer toUserId(Long userId) {
        return userId != null ? Math.toIntExact(userId) : null;
    }

    private static String appendNote(String note, String extra) {
        return note != null ? note + " | " + extra : extra;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
