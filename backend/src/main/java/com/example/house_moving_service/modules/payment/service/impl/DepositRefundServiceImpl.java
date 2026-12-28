package com.example.house_moving_service.modules.payment.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.payment.entity.DepositCredit;
import java.time.format.DateTimeFormatter;
import com.example.house_moving_service.modules.booking.enums.CancelMode;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;
import com.example.house_moving_service.modules.payment.entity.Payment;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.enums.RefundReason;
import com.example.house_moving_service.modules.payment.mapper.PaymentMapper;
import com.example.house_moving_service.modules.payment.repository.PaymentRepository;
import com.example.house_moving_service.modules.payment.service.DepositRefundService;
import com.example.house_moving_service.modules.payment.service.RefundService;
import com.example.house_moving_service.modules.payment.util.DepositRefundPolicy;
import com.example.house_moving_service.modules.payment.util.PaymentAuditAction;
import com.example.house_moving_service.modules.pricing.engine.NoteFormat;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class DepositRefundServiceImpl implements DepositRefundService {

    /** Mã giao dịch của phiếu SePay ghi (SePayWebhookService): tiền đã thật sự vào tài khoản. */
    private static final String SEPAY_PREFIX = "SEPAY-";

    private final PaymentRepository paymentRepository;
    private final PaymentMapper paymentMapper;
    private final BookingAuditLogger bookingAuditLogger;
    private final PricingSettingsProvider pricingSettingsProvider;
    private final DepositCreditLedger creditLedger;
    private final RefundService refundService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<PaymentResponse> settleOnCancel(Integer bookingId, CancelMode cancelMode, Long actorUserId,
                                                String reason) {
        List<Payment> payments = paymentRepository.findAllByBookingId(bookingId);
        boolean refundExists = payments.stream().anyMatch(p -> p.getPaymentType() == PaymentType.REFUND
                && p.getStatus() != PaymentStatus.FAILED && p.getStatus() != PaymentStatus.CANCELLED
                // Trả lại một lần chuyển nhầm trước đó không liên quan tới cọc
                && p.getRefundReason() != RefundReason.TRANSFER_RETURNED);
        if (refundExists) {
            log.info("Booking id: {} already has a refund payment, skip deposit refund on cancel", bookingId);
            return List.of();
        }

        String cancelNote = reason != null && !reason.isBlank() ? "Hủy đơn: " + reason.trim() : "Hủy đơn";
        List<PaymentResponse> created = new ArrayList<>();

        // Phiếu cọc chưa xác nhận: khách khai đã chuyển thì hủy phiếu; SePay đã báo tiền vào thì hoàn đủ số đó
        BigDecimal unacceptedTransfer = cancelPendingDeposits(payments, cancelNote);
        if (unacceptedTransfer.signum() > 0) {
            created.add(createRefund(bookingId, unacceptedTransfer, RefundReason.TRANSFER_RETURNED,
                    "Hoàn tiền khách đã chuyển nhưng chưa được nhận làm cọc. " + cancelNote, actorUserId));
        }

        // Cọc đã thu: hoàn / giữ theo cancel_mode
        BigDecimal depositPaid = payments.stream()
                .filter(p -> p.getPaymentType() == PaymentType.DEPOSIT && p.getStatus() == PaymentStatus.SUCCESS)
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (depositPaid.signum() > 0) {
            if (cancelMode == null) {
                // Đơn đã cọc thì phần đặt đơn luôn gán cancel_mode; lọt vào đây là dữ liệu lệch, để Admin xử lý tay
                log.warn("Booking id: {} cancelled without cancel mode but has deposit {}, no refund created",
                        bookingId, depositPaid);
            } else {
                BigDecimal creditPaid = payments.stream()
                        .filter(p -> p.getPaymentType() == PaymentType.DEPOSIT && p.getStatus() == PaymentStatus.SUCCESS
                                && DepositCreditLedger.isCredit(p))
                        .map(Payment::getAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                if (cancelMode == CancelMode.HOLD) {
                    holdDeposit(bookingId, depositPaid.subtract(creditPaid), creditPaid, actorUserId);
                } else {
                    created.addAll(settleDeposit(bookingId, cancelMode, depositPaid, creditPaid, actorUserId, cancelNote));
                }
            }
        }
        return created;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnOnExpire(Integer bookingId) {
        String note = "Báo giá hết hạn khi chưa đủ cọc";
        BigDecimal held = cancelPendingDeposits(paymentRepository.findAllByBookingId(bookingId), note);
        if (held.signum() > 0) {
            createRefund(bookingId, held, RefundReason.TRANSFER_RETURNED, "Hoàn tiền khách đã chuyển. " + note, null);
            log.info("Booking id: {} expired, refund {} of partial deposit pending", bookingId, held);
        }
    }

    /** Hủy mọi phiếu cọc còn chờ, trả tổng tiền SePay đã báo vào trong số đó. */
    private BigDecimal cancelPendingDeposits(List<Payment> payments, String note) {
        BigDecimal received = BigDecimal.ZERO;
        for (Payment pending : payments) {
            if (pending.getPaymentType() != PaymentType.DEPOSIT || pending.getStatus() != PaymentStatus.PENDING) {
                continue;
            }
            pending.setStatus(PaymentStatus.CANCELLED);
            pending.setNote(appendNote(pending.getNote(), note));
            paymentRepository.save(pending);
            if (isSePay(pending)) {
                received = received.add(pending.getAmount());
            }
        }
        return received;
    }

    /** Hủy sát giờ mà khách chọn bảo lưu. Mỗi khoản cọc chỉ bảo lưu một lần: phần trả bằng khoản bảo lưu cũ thì mất. */
    private void holdDeposit(Integer bookingId, BigDecimal cashPaid, BigDecimal creditPaid, Long actorUserId) {
        if (cashPaid.signum() <= 0) {
            throw new AppException(ErrorCode.ERR_DEPOSIT_HOLD_NOT_ALLOWED,
                    "đơn này đã cọc bằng khoản bảo lưu, mỗi khoản cọc chỉ bảo lưu được một lần");
        }
        DepositCredit credit = creditLedger.grant(bookingId, cashPaid);
        bookingAuditLogger.log(bookingId, actorUserId, PaymentAuditAction.DEPOSIT_HELD, heldNote(credit)
                + (creditPaid.signum() > 0 ? ". Phần " + NoteFormat.money(creditPaid)
                        + " đ trả bằng khoản bảo lưu cũ không bảo lưu lại" : ""));
        log.info("Booking id: {} cancelled (HOLD), deposit {} held until {}", bookingId, cashPaid, credit.getExpiresAt());
    }

    private static String heldNote(DepositCredit credit) {
        return "Bảo lưu " + NoteFormat.money(credit.getAmount()) + " đ cho đơn sau, hạn tới "
                + credit.getExpiresAt().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }

    private List<PaymentResponse> settleDeposit(Integer bookingId, CancelMode cancelMode, BigDecimal depositPaid,
                                                BigDecimal creditPaid, Long actorUserId, String cancelNote) {
        BigDecimal percent = cancelMode == CancelMode.REFUND_PARTIAL
                ? pricingSettingsProvider.get().customerFaultForfeitPercent() : null;
        BigDecimal forfeited = DepositRefundPolicy.forfeited(cancelMode, depositPaid, percent);
        BigDecimal refund = DepositRefundPolicy.refund(cancelMode, depositPaid, percent);

        String rule = switch (cancelMode) {
            case REFUND_FULL -> "hoàn toàn bộ cọc";
            case REFUND_PARTIAL -> "giữ " + percent.stripTrailingZeros().toPlainString() + "% cọc ("
                    + NoteFormat.money(forfeited) + " đ) do khách khai sai";
            case FORFEIT -> "mất cọc do hủy sát giờ đi";
            case HOLD -> throw new IllegalStateException("HOLD được xử lý ở holdDeposit");
        };
        String summary = "Cọc " + NoteFormat.money(depositPaid) + " đ, " + rule;

        if (refund.signum() <= 0) {
            bookingAuditLogger.log(bookingId, actorUserId, PaymentAuditAction.DEPOSIT_FORFEITED, summary);
            log.info("Booking id: {} cancelled ({}), deposit {} forfeited", bookingId, cancelMode, depositPaid);
            return List.of();
        }
        // Phần đã cọc bằng khoản bảo lưu thì trả lại thành khoản bảo lưu, không đổi thành tiền mặt
        BigDecimal creditBack = DepositRefundPolicy.refund(cancelMode, creditPaid, percent).min(refund);
        if (creditBack.signum() > 0) {
            bookingAuditLogger.log(bookingId, actorUserId, PaymentAuditAction.DEPOSIT_HELD,
                    heldNote(creditLedger.grant(bookingId, creditBack)));
            refund = refund.subtract(creditBack);
            if (refund.signum() == 0) {
                return List.of();
            }
        }
        PaymentResponse response = createRefund(bookingId, refund, RefundReason.DEPOSIT_CANCEL,
                summary + ", hoàn " + NoteFormat.money(refund) + " đ. " + cancelNote, actorUserId);
        log.info("Booking id: {} cancelled ({}), deposit {}, refund {} pending", bookingId, cancelMode, depositPaid,
                refund);
        return List.of(response);
    }

    private PaymentResponse createRefund(Integer bookingId, BigDecimal amount, RefundReason reason, String note,
                                         Long actorUserId) {
        return paymentMapper.toResponse(refundService.createPending(bookingId, amount, reason, note, actorUserId));
    }

    private static boolean isSePay(Payment payment) {
        return payment.getTransactionCode() != null && payment.getTransactionCode().startsWith(SEPAY_PREFIX);
    }

    private static String appendNote(String note, String extra) {
        return note != null && !note.isBlank() ? note + " | " + extra : extra;
    }
}
