package com.example.house_moving_service.modules.payment.service.impl;

import com.example.house_moving_service.modules.booking.enums.CancelMode;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;
import com.example.house_moving_service.modules.payment.entity.Payment;
import com.example.house_moving_service.modules.payment.enums.PaymentMethod;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.mapper.PaymentMapper;
import com.example.house_moving_service.modules.payment.repository.PaymentRepository;
import com.example.house_moving_service.modules.payment.service.DepositRefundService;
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
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final PricingSettingsProvider pricingSettingsProvider;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<PaymentResponse> settleOnCancel(Integer bookingId, CancelMode cancelMode, Long actorUserId,
                                                String reason) {
        List<Payment> payments = paymentRepository.findAllByBookingId(bookingId);
        boolean refundExists = payments.stream().anyMatch(p -> p.getPaymentType() == PaymentType.REFUND
                && p.getStatus() != PaymentStatus.FAILED && p.getStatus() != PaymentStatus.CANCELLED);
        if (refundExists) {
            log.info("Booking id: {} already has a refund payment, skip deposit refund on cancel", bookingId);
            return List.of();
        }

        String cancelNote = reason != null && !reason.isBlank() ? "Hủy đơn: " + reason.trim() : "Hủy đơn";
        List<PaymentResponse> created = new ArrayList<>();

        // Phiếu cọc chưa xác nhận: khách khai đã chuyển thì hủy phiếu; SePay đã báo tiền vào thì hoàn đủ số đó
        BigDecimal unacceptedTransfer = BigDecimal.ZERO;
        for (Payment pending : payments) {
            if (pending.getPaymentType() != PaymentType.DEPOSIT || pending.getStatus() != PaymentStatus.PENDING) {
                continue;
            }
            pending.setStatus(PaymentStatus.CANCELLED);
            pending.setNote(appendNote(pending.getNote(), cancelNote));
            paymentRepository.save(pending);
            if (isSePay(pending)) {
                unacceptedTransfer = unacceptedTransfer.add(pending.getAmount());
            }
        }
        if (unacceptedTransfer.signum() > 0) {
            created.add(createRefund(bookingId, unacceptedTransfer,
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
                created.addAll(settleDeposit(bookingId, cancelMode, depositPaid, actorUserId, cancelNote));
            }
        }
        return created;
    }

    private List<PaymentResponse> settleDeposit(Integer bookingId, CancelMode cancelMode, BigDecimal depositPaid,
                                                Long actorUserId, String cancelNote) {
        BigDecimal percent = cancelMode == CancelMode.REFUND_PARTIAL
                ? pricingSettingsProvider.get().customerFaultForfeitPercent() : null;
        BigDecimal forfeited = DepositRefundPolicy.forfeited(cancelMode, depositPaid, percent);
        BigDecimal refund = DepositRefundPolicy.refund(cancelMode, depositPaid, percent);

        String rule = switch (cancelMode) {
            case REFUND_FULL -> "hoàn toàn bộ cọc";
            case REFUND_PARTIAL -> "giữ " + percent.stripTrailingZeros().toPlainString() + "% cọc ("
                    + NoteFormat.money(forfeited) + " đ) do khách khai sai";
            case FORFEIT -> "mất cọc do hủy sát giờ đi";
        };
        String summary = "Cọc " + NoteFormat.money(depositPaid) + " đ, " + rule;

        if (refund.signum() <= 0) {
            bookingAuditLogger.log(bookingId, actorUserId, PaymentAuditAction.DEPOSIT_FORFEITED, summary);
            log.info("Booking id: {} cancelled ({}), deposit {} forfeited", bookingId, cancelMode, depositPaid);
            return List.of();
        }
        PaymentResponse response = createRefund(bookingId, refund,
                summary + ", hoàn " + NoteFormat.money(refund) + " đ. " + cancelNote, actorUserId);
        log.info("Booking id: {} cancelled ({}), deposit {}, refund {} pending", bookingId, cancelMode, depositPaid,
                refund);
        return List.of(response);
    }

    private PaymentResponse createRefund(Integer bookingId, BigDecimal amount, String note, Long actorUserId) {
        Payment refund = Payment.builder()
                .booking(bookingWorkflowService.getReference(bookingId))
                .paymentType(PaymentType.REFUND)
                .paymentMethod(PaymentMethod.BANK_TRANSFER)
                .amount(amount)
                .status(PaymentStatus.PENDING)
                .note(note)
                .build();
        Payment saved = paymentRepository.save(refund);
        bookingAuditLogger.log(bookingId, actorUserId, PaymentAuditAction.DEPOSIT_REFUND_CREATED,
                "Tạo phiếu hoàn " + NoteFormat.money(amount) + " đ chờ Admin chuyển: " + note);
        return paymentMapper.toResponse(saved);
    }

    private static boolean isSePay(Payment payment) {
        return payment.getTransactionCode() != null && payment.getTransactionCode().startsWith(SEPAY_PREFIX);
    }

    private static String appendNote(String note, String extra) {
        return note != null && !note.isBlank() ? note + " | " + extra : extra;
    }
}
