package com.example.house_moving_service.modules.payment.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.inventory.service.MaterialSlipLookupService;
import com.example.house_moving_service.modules.payment.dto.request.FinalTransfer;
import com.example.house_moving_service.modules.payment.dto.response.FinalPaymentInfoResponse;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;
import com.example.house_moving_service.modules.payment.entity.Payment;
import com.example.house_moving_service.modules.payment.enums.PaymentMethod;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.mapper.PaymentMapper;
import com.example.house_moving_service.modules.payment.repository.PaymentRepository;
import com.example.house_moving_service.modules.payment.service.FinalPaymentService;
import com.example.house_moving_service.modules.payment.service.PaymentQrService;
import com.example.house_moving_service.modules.payment.service.RefundService;
import com.example.house_moving_service.modules.payment.util.PaymentAuditAction;
import com.example.house_moving_service.modules.payment.util.PaymentCode;
import com.example.house_moving_service.modules.pricing.engine.NoteFormat;
import com.example.house_moving_service.modules.scheduling.service.MovingScheduleLookupService;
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
public class FinalPaymentServiceImpl implements FinalPaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentMapper paymentMapper;
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final MovingScheduleLookupService movingScheduleLookupService;
    private final MaterialSlipLookupService materialSlipLookupService;
    private final PaymentQrService paymentQrService;
    private final RefundService refundService;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public FinalPaymentInfoResponse getInfo(Integer bookingId) {
        BookingSnapshot booking = bookingWorkflowService.getSnapshot(bookingId);
        Balance balance = balanceOf(booking);
        String paymentCode = PaymentCode.fromBookingCode(booking.bookingCode());
        boolean showQr = balance.closedReason() == null && balance.remaining().signum() > 0;
        return FinalPaymentInfoResponse.builder()
                .bookingId(booking.id())
                .bookingCode(booking.bookingCode())
                .bookingStatus(booking.status())
                .finalAmount(balance.finalAmount())
                .waitFee(balance.waitFee())
                .depositPaid(balance.depositPaid())
                .amountDue(balance.amountDue())
                .finalPaid(balance.finalPaid())
                .remaining(balance.remaining())
                .open(balance.closedReason() == null)
                .closedReason(balance.closedReason())
                .slipRequired(balance.slipRequired())
                .slipReturned(balance.slipReturned())
                .paymentCode(paymentCode)
                .bankCode(paymentQrService.bankCode())
                .accountNumber(paymentQrService.accountNumber())
                .accountName(paymentQrService.accountName())
                .qrUrl(showQr ? paymentQrService.buildQrUrl(balance.remaining(), paymentCode) : null)
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentResponse recordFinal(Integer bookingId, BigDecimal amount, PaymentMethod method, String note,
                                       Long staffId) {
        if (amount == null || amount.signum() <= 0) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "số tiền thanh toán phải lớn hơn 0");
        }
        BookingSnapshot booking = bookingWorkflowService.lockForUpdate(bookingId);
        Balance balance = requireOpenAndUnpaid(booking);
        if (amount.compareTo(balance.remaining()) > 0) {
            throw new AppException(ErrorCode.ERR_FINAL_PAYMENT_EXCEEDED, NoteFormat.money(balance.remaining()));
        }

        Payment payment = Payment.builder()
                .booking(bookingWorkflowService.getReference(bookingId))
                .paymentType(PaymentType.FINAL)
                .paymentMethod(method != null ? method : PaymentMethod.CASH)
                .amount(amount)
                .status(PaymentStatus.SUCCESS)
                .confirmedBy(toUserId(staffId))
                .confirmedAt(LocalDateTime.now(clock))
                .note(trimToNull(note))
                .build();
        Payment saved = paymentRepository.save(payment);
        afterConfirmed(bookingId, saved, staffId);
        return paymentMapper.toResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentResponse approvePendingFinal(Payment payment, Long staffId) {
        if (payment.getPaymentType() != PaymentType.FINAL || payment.getStatus() != PaymentStatus.PENDING) {
            throw new AppException(ErrorCode.ERR_PAYMENT_INVALID_STATUS, payment.getStatus());
        }
        Integer bookingId = payment.getBooking().getId();
        BookingSnapshot booking = bookingWorkflowService.lockForUpdate(bookingId);
        Balance balance = requireOpenAndUnpaid(booking);
        if (payment.getAmount().compareTo(balance.remaining()) > 0) {
            // Tiền đã vào tài khoản nên vẫn nhận; phần dư lập phiếu hoàn ở completeIfReady
            log.warn("Final payment id: {} amount {} exceeds remaining {} of booking id: {}", payment.getId(),
                    payment.getAmount(), balance.remaining(), bookingId);
        }

        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setConfirmedBy(toUserId(staffId));
        payment.setConfirmedAt(LocalDateTime.now(clock));
        Payment saved = paymentRepository.save(payment);
        afterConfirmed(bookingId, saved, staffId);
        return paymentMapper.toResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentResponse recordTransfer(FinalTransfer transfer) {
        if (transfer.amount() == null || transfer.amount().signum() <= 0) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "số tiền thanh toán phải lớn hơn 0");
        }
        // Khóa đơn trước rồi mới kiểm mã giao dịch, như luồng cọc: SePay gửi trùng sẽ chạy lần lượt
        BookingSnapshot booking = bookingWorkflowService.lockForUpdate(transfer.bookingId());
        String transactionCode = trimToNull(transfer.transactionCode());
        if (transactionCode != null) {
            Optional<Payment> existing = paymentRepository.findByTransactionCode(transactionCode);
            if (existing.isPresent()) {
                log.info("Final transaction {} already recorded as payment id: {}, skip", transactionCode,
                        existing.get().getId());
                return paymentMapper.toResponse(existing.get());
            }
        }

        Balance balance = balanceOf(booking);
        String problem = balance.closedReason() != null ? balance.closedReason()
                : balance.remaining().signum() <= 0 ? "đơn đã thu đủ, có thể là chuyển trùng" : null;
        String note = trimToNull(transfer.note());
        if (problem != null) {
            note = note != null ? note + " | Chờ Admin xử lý: " + problem : "Chờ Admin xử lý: " + problem;
        }

        Payment payment = Payment.builder()
                .booking(bookingWorkflowService.getReference(transfer.bookingId()))
                .paymentType(PaymentType.FINAL)
                .paymentMethod(PaymentMethod.BANK_TRANSFER)
                .amount(transfer.amount())
                .status(problem == null ? PaymentStatus.SUCCESS : PaymentStatus.PENDING)
                .transactionCode(transactionCode)
                // Lúc tiền vào; SePay tự xác nhận thì không có người xác nhận
                .confirmedAt(transfer.paidAt() != null || problem != null ? transfer.paidAt() : LocalDateTime.now(clock))
                .note(note)
                .build();
        Payment saved = paymentRepository.save(payment);
        if (problem != null) {
            log.warn("Final transfer {} of booking id: {} kept PENDING for Admin (payment id: {}): {}", transactionCode,
                    transfer.bookingId(), saved.getId(), problem);
            return paymentMapper.toResponse(saved);
        }
        afterConfirmed(transfer.bookingId(), saved, null);
        return paymentMapper.toResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean tryComplete(Integer bookingId, Long actorUserId) {
        BookingSnapshot booking = bookingWorkflowService.lockForUpdate(bookingId);
        return completeIfReady(booking, actorUserId);
    }

    private void afterConfirmed(Integer bookingId, Payment payment, Long staffId) {
        bookingAuditLogger.log(bookingId, staffId, PaymentAuditAction.FINAL_PAYMENT_CONFIRMED,
                "Thu thanh toán cuối " + NoteFormat.money(payment.getAmount()) + " đ ("
                        + payment.getPaymentMethod() + (staffId == null ? ", SePay tự xác nhận" : "") + ")"
                        + (payment.getTransactionCode() != null ? ", mã giao dịch " + payment.getTransactionCode() : ""));
        log.info("Final payment id: {} of booking id: {} confirmed by user {}", payment.getId(), bookingId, staffId);
        completeIfReady(bookingWorkflowService.getSnapshot(bookingId), staffId);
    }

    /** Đơn đã khóa. Đủ điều kiện thì chuyển COMPLETED. */
    private boolean completeIfReady(BookingSnapshot booking, Long actorUserId) {
        if (booking.status() != BookingStatus.PENDING_PAYMENT_OR_CLAIM) {
            return false;
        }
        Balance balance = balanceOf(booking);
        if (balance.closedReason() != null || balance.remaining().signum() > 0) {
            return false;
        }
        // Khách trả dư (chuyển khoản quá số nợ, hoặc cọc nhiều hơn giá chốt): trả lại phần dư
        BigDecimal overpaid = balance.finalPaid().subtract(balance.amountDue());
        if (overpaid.signum() > 0) {
            refundService.settleOverpaid(booking.id(), overpaid, actorUserId);
        }
        if (balance.slipRequired() && !balance.slipReturned()) {
            log.info("Booking id: {} fully paid, waiting for material slip to be returned", booking.id());
            return false;
        }
        String note = "Đã thu đủ " + NoteFormat.money(balance.amountDue().max(BigDecimal.ZERO)) + " đ"
                + (balance.slipRequired() ? ", vật tư đã trả kho" : "");
        bookingWorkflowService.transitionStatus(booking.id(), BookingStatus.COMPLETED, actorUserId,
                PaymentAuditAction.BOOKING_COMPLETED, note);
        log.info("Booking id: {} -> COMPLETED ({})", booking.id(), note);
        return true;
    }

    private Balance requireOpenAndUnpaid(BookingSnapshot booking) {
        Balance balance = balanceOf(booking);
        if (balance.closedReason() != null) {
            throw new AppException(ErrorCode.ERR_FINAL_PAYMENT_NOT_OPEN, balance.closedReason());
        }
        if (balance.remaining().signum() <= 0) {
            throw new AppException(ErrorCode.ERR_FINAL_PAYMENT_ALREADY_PAID);
        }
        return balance;
    }

    private Balance balanceOf(BookingSnapshot snapshot) {
        Integer bookingId = snapshot.id();
        Booking booking = bookingWorkflowService.getReference(bookingId);
        BigDecimal finalAmount = booking.getFinalAmount();
        BigDecimal waitFee = orZero(movingScheduleLookupService.findWaitFee(bookingId));
        BigDecimal depositPaid = orZero(paymentRepository.sumAmount(bookingId, PaymentType.DEPOSIT,
                PaymentStatus.SUCCESS));
        BigDecimal finalPaid = orZero(paymentRepository.sumAmount(bookingId, PaymentType.FINAL,
                PaymentStatus.SUCCESS));
        BigDecimal amountDue = orZero(finalAmount).add(waitFee).subtract(depositPaid);
        BigDecimal remaining = amountDue.subtract(finalPaid).max(BigDecimal.ZERO);

        String closedReason = null;
        if (snapshot.status() != BookingStatus.PENDING_PAYMENT_OR_CLAIM) {
            closedReason = "đơn " + snapshot.bookingCode() + " đang ở trạng thái " + snapshot.status();
        } else if (!movingScheduleLookupService.isHandoverConfirmed(bookingId)) {
            closedReason = "khách chưa xác nhận quyết toán";
        } else if (finalAmount == null) {
            closedReason = "đơn chưa có giá chốt";
        }

        // TRUCK_ONLY không cần phiếu; đơn trọn gói không xuất vật tư thì cũng không có phiếu để chờ
        boolean slipRequired = booking.getServiceMode() != ServiceMode.TRUCK_ONLY
                && materialSlipLookupService.hasSlip(bookingId);
        boolean slipReturned = slipRequired && materialSlipLookupService.isSlipReturned(bookingId);
        return new Balance(finalAmount, waitFee, depositPaid, amountDue, finalPaid, remaining, closedReason,
                slipRequired, slipReturned);
    }

    private record Balance(BigDecimal finalAmount, BigDecimal waitFee, BigDecimal depositPaid, BigDecimal amountDue,
                           BigDecimal finalPaid, BigDecimal remaining, String closedReason, boolean slipRequired,
                           boolean slipReturned) {
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private static Integer toUserId(Long userId) {
        return userId != null ? Math.toIntExact(userId) : null;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
