package com.example.house_moving_service.modules.payment.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.CancelCause;
import com.example.house_moving_service.modules.booking.enums.CancelMode;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.booking.util.CancelModePolicy;
import com.example.house_moving_service.modules.payment.dto.request.RefundPayeeRequest;
import com.example.house_moving_service.modules.payment.dto.response.CancelPreviewResponse;
import com.example.house_moving_service.modules.payment.dto.response.CompensationPayout;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;
import com.example.house_moving_service.modules.payment.dto.response.RefundPayeeResponse;
import com.example.house_moving_service.modules.payment.entity.Payment;
import com.example.house_moving_service.modules.payment.enums.PaymentMethod;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.enums.RefundReason;
import com.example.house_moving_service.modules.payment.mapper.PaymentMapper;
import com.example.house_moving_service.modules.payment.repository.DepositCreditRepository;
import com.example.house_moving_service.modules.payment.repository.PaymentRepository;
import com.example.house_moving_service.modules.payment.service.RefundService;
import com.example.house_moving_service.modules.payment.util.DepositRefundPolicy;
import com.example.house_moving_service.modules.payment.util.PaymentAuditAction;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.engine.NoteFormat;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import com.example.house_moving_service.modules.scheduling.service.MovingScheduleLookupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class RefundServiceImpl implements RefundService {

    private static final String SEPAY_PREFIX = "SEPAY-";
    /** Phiếu hoàn còn hiệu lực: chờ chuyển hoặc đã chuyển. */
    private static final Set<PaymentStatus> LIVE = EnumSet.of(PaymentStatus.PENDING, PaymentStatus.SUCCESS);

    private final PaymentRepository paymentRepository;
    private final PaymentMapper paymentMapper;
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final DepositCreditRepository depositCreditRepository;
    private final DepositCreditLedger creditLedger;
    private final PricingSettingsProvider pricingSettingsProvider;
    private final MovingScheduleLookupService movingScheduleLookupService;
    private final Clock clock;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Payment createPending(Integer bookingId, BigDecimal amount, RefundReason reason, String note, Long actorUserId) {
        return create(bookingId, amount, reason, null, note, actorUserId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createCompensation(Integer bookingId, Integer claimId, BigDecimal amount, Long actorUserId) {
        if (amount == null || amount.signum() <= 0) {
            return;
        }
        create(bookingId, amount, RefundReason.CLAIM, claimId, "Bồi thường khiếu nại #" + claimId, actorUserId);
    }

    private Payment create(Integer bookingId, BigDecimal amount, RefundReason reason, Integer claimId, String note,
                           Long actorUserId) {
        Payment saved = paymentRepository.save(Payment.builder()
                .booking(bookingWorkflowService.getReference(bookingId))
                .paymentType(PaymentType.REFUND)
                .paymentMethod(PaymentMethod.BANK_TRANSFER)
                .amount(amount)
                .status(PaymentStatus.PENDING)
                .refundReason(reason)
                .claimId(claimId)
                .note(note)
                .build());
        boolean depositRefund = reason == RefundReason.DEPOSIT_CANCEL;
        bookingAuditLogger.log(bookingId, actorUserId,
                depositRefund ? PaymentAuditAction.DEPOSIT_REFUND_CREATED : PaymentAuditAction.REFUND_CREATED,
                (depositRefund ? "Tạo phiếu hoàn " : "Tạo phiếu trả khách ") + NoteFormat.money(amount)
                        + " đ chờ Admin chuyển: " + note);
        log.info("Refund payment id: {} ({}) created for booking id: {}, amount {}", saved.getId(), reason, bookingId, amount);
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Integer, CompensationPayout> findCompensations(Collection<Integer> claimIds) {
        if (claimIds.isEmpty()) {
            return Map.of();
        }
        return paymentRepository.findAllByClaimIdIn(claimIds).stream().collect(Collectors.toMap(Payment::getClaimId,
                p -> new CompensationPayout(p.getStatus(), p.getStatus() == PaymentStatus.SUCCESS ? p.getConfirmedAt() : null)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void settleOverpaid(Integer bookingId, BigDecimal overpaid, Long actorUserId) {
        List<Payment> payments = paymentRepository.findAllByBookingId(bookingId);
        // Tính cả phiếu Admin đã từ chối: không tự lập lại phiếu Admin quyết định không trả
        BigDecimal handled = sum(payments, p -> p.getPaymentType() == PaymentType.REFUND
                && p.getRefundReason() == RefundReason.OVERPAID);
        // Đơn chưa hủy mà có khoản bảo lưu sinh ra từ nó thì đó là phần trả dư đã trả lại ở lần gọi trước
        BigDecimal left = overpaid.subtract(handled).subtract(depositCreditRepository.sumGrantedFrom(bookingId));
        if (left.signum() <= 0) {
            return;
        }
        BigDecimal cashReceived = sum(payments, p -> isIncome(p) && p.getStatus() == PaymentStatus.SUCCESS
                && !DepositCreditLedger.isCredit(p));
        BigDecimal cash = left.min(cashReceived.subtract(handled).max(BigDecimal.ZERO));
        if (cash.signum() > 0) {
            create(bookingId, cash, RefundReason.OVERPAID, null, "Khách trả dư so với số phải trả của đơn", actorUserId);
        }
        BigDecimal credit = left.subtract(cash);
        if (credit.signum() > 0) {
            creditLedger.grant(bookingId, credit);
            bookingAuditLogger.log(bookingId, actorUserId, PaymentAuditAction.DEPOSIT_HELD,
                    "Trả lại " + NoteFormat.money(credit) + " đ vào cọc bảo lưu vì đơn không dùng hết");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal refundable(Integer bookingId) {
        List<Payment> payments = paymentRepository.findAllByBookingId(bookingId);
        // Tiền thật đã vào: phiếu thu SUCCESS (trừ phiếu trừ cọc bảo lưu), và giao dịch SePay báo về mà không được nhận
        BigDecimal received = sum(payments, p -> isIncome(p) && !DepositCreditLedger.isCredit(p)
                && (p.getStatus() == PaymentStatus.SUCCESS || (p.getStatus() != PaymentStatus.PENDING && isSePay(p))));
        BigDecimal refunded = sum(payments, p -> p.getPaymentType() == PaymentType.REFUND && LIVE.contains(p.getStatus())
                && p.getRefundReason() != RefundReason.CLAIM);
        BigDecimal held = depositCreditRepository.sumGrantedFrom(bookingId);
        return received.subtract(refunded).subtract(held).max(BigDecimal.ZERO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentResponse updatePayeeByCustomer(Integer paymentId, RefundPayeeRequest request, Long customerUserId) {
        Payment payment = loadPendingRefund(paymentId, customerUserId);
        return savePayee(payment, request, customerUserId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentResponse updatePayeeByStaff(Integer paymentId, RefundPayeeRequest request, Long staffUserId) {
        return savePayee(loadPendingRefund(paymentId, null), request, staffUserId);
    }

    /** customerUserId null = nhân viên, không kiểm chủ đơn. Khóa đơn trước để không sửa phiếu Admin đang xác nhận. */
    private Payment loadPendingRefund(Integer paymentId, Long customerUserId) {
        Integer bookingId = paymentRepository.findBookingIdById(paymentId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PAYMENT_NOT_FOUND, paymentId));
        if (customerUserId != null
                && !customerUserId.equals(bookingWorkflowService.getSnapshot(bookingId).customerUserId())) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }
        bookingWorkflowService.lockForUpdate(bookingId);
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PAYMENT_NOT_FOUND, paymentId));
        if (payment.getPaymentType() != PaymentType.REFUND || payment.getStatus() != PaymentStatus.PENDING) {
            throw new AppException(ErrorCode.ERR_PAYMENT_INVALID_STATUS, payment.getStatus());
        }
        return payment;
    }

    private PaymentResponse savePayee(Payment payment, RefundPayeeRequest request, Long actorUserId) {
        payment.setPayeeBank(request.getBank().trim());
        payment.setPayeeAccountNumber(request.getAccountNumber().trim());
        payment.setPayeeAccountName(request.getAccountName().trim().toUpperCase(Locale.ROOT));
        Payment saved = paymentRepository.save(payment);
        // Nhật ký đơn nhiều người đọc được nên không ghi số tài khoản
        bookingAuditLogger.log(payment.getBooking().getId(), actorUserId, PaymentAuditAction.REFUND_PAYEE_UPDATED,
                "Cập nhật tài khoản nhận " + NoteFormat.money(payment.getAmount()) + " đ");
        return paymentMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RefundPayeeResponse> findLastPayee(Long customerUserId) {
        return paymentRepository.findWithPayeeByCustomer(customerUserId, PageRequest.of(0, 1)).stream().findFirst()
                .map(p -> new RefundPayeeResponse(p.getPayeeBank(), p.getPayeeAccountNumber(), p.getPayeeAccountName()));
    }

    @Override
    @Transactional(readOnly = true)
    public CancelPreviewResponse previewCancel(Integer bookingId) {
        BookingSnapshot booking = bookingWorkflowService.getSnapshot(bookingId);
        PricingSettingsSnapshot settings = pricingSettingsProvider.get();
        LocalDateTime startAt = movingScheduleLookupService.findScheduledStart(bookingId).orElse(booking.desiredStartAt());
        LocalDateTime now = LocalDateTime.now(clock);
        BigDecimal deposit = paymentRepository.sumAmount(bookingId, PaymentType.DEPOSIT, PaymentStatus.SUCCESS);
        List<CancelPreviewResponse.Option> options = Arrays.stream(CancelCause.values()).map(cause -> {
            CancelMode mode = CancelModePolicy.forManagement(cause, booking.status(), startAt, now, settings.rescheduleLockHours());
            BigDecimal refund = DepositRefundPolicy.refund(mode, deposit, settings.customerFaultForfeitPercent());
            BigDecimal kept = mode == null ? BigDecimal.ZERO : deposit.subtract(refund);
            return new CancelPreviewResponse.Option(cause, mode, refund, kept);
        }).toList();
        return new CancelPreviewResponse(CancelModePolicy.MANAGEMENT_CANCELLABLE.contains(booking.status()), deposit, startAt,
                settings.rescheduleLockHours(), options);
    }

    private static boolean isIncome(Payment p) {
        return p.getPaymentType() == PaymentType.DEPOSIT || p.getPaymentType() == PaymentType.FINAL;
    }

    static boolean isSePay(Payment p) {
        return p.getTransactionCode() != null && p.getTransactionCode().startsWith(SEPAY_PREFIX);
    }

    private static BigDecimal sum(List<Payment> payments, Predicate<Payment> filter) {
        return payments.stream().filter(filter).map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
