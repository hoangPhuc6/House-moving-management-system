package com.example.house_moving_service.modules.payment.service.impl;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.payment.entity.DepositCredit;
import com.example.house_moving_service.modules.payment.entity.Payment;
import com.example.house_moving_service.modules.payment.enums.DepositCreditStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentMethod;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.repository.DepositCreditRepository;
import com.example.house_moving_service.modules.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Sổ khoản cọc bảo lưu: tạo khi hủy đơn, trừ khi đơn khác đủ cọc. Người gọi đã khóa dòng đơn (đơn → khoản bảo lưu).
 * Phần trừ được ghi thành phiếu DEPOSIT mã "CREDIT-..." để mọi công thức "đã cọc" đếm đúng; báo cáo doanh thu bỏ qua
 * các phiếu này vì tiền thật đã tính ở lần cọc đầu.
 */
@Component
@RequiredArgsConstructor
public class DepositCreditLedger {

    public static final String CREDIT_PREFIX = "CREDIT-";
    public static final int VALID_MONTHS = 3;

    private final DepositCreditRepository creditRepository;
    private final PaymentRepository paymentRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final Clock clock;

    public static boolean isCredit(Payment payment) {
        return payment.getTransactionCode() != null && payment.getTransactionCode().startsWith(CREDIT_PREFIX);
    }

    /** Bảo lưu một khoản cọc của đơn vừa hủy, hạn tới hết ngày này 3 tháng sau. */
    public DepositCredit grant(Integer bookingId, BigDecimal amount) {
        Booking booking = bookingWorkflowService.getReference(bookingId);
        return creditRepository.save(DepositCredit.builder()
                .customer(booking.getCustomer())
                .sourceBooking(booking)
                .amount(amount)
                .expiresAt(LocalDateTime.now(clock).toLocalDate().plusMonths(VALID_MONTHS).atTime(23, 59, 59))
                .build());
    }

    /** Tổng khoản bảo lưu khách đang chọn dùng cho đơn, còn hạn tại thời điểm at. */
    public BigDecimal reserved(Integer bookingId, LocalDateTime at) {
        BigDecimal sum = creditRepository.sumReserved(bookingId, at);
        return sum != null ? sum : BigDecimal.ZERO;
    }

    /**
     * Trừ các khoản đã chọn cho đơn, tối đa max (phần giá đơn chưa được cọc trả): khoản dư giữ lại thành khoản mới cùng
     * hạn. Trả tổng đã trừ.
     */
    public BigDecimal consume(Integer bookingId, BigDecimal max, LocalDateTime at) {
        List<DepositCredit> credits = creditRepository.lockReserved(bookingId, at);
        BigDecimal left = max;
        BigDecimal used = BigDecimal.ZERO;
        for (DepositCredit credit : credits) {
            if (left.signum() <= 0) {
                credit.setReservedBookingId(null);
                continue;
            }
            BigDecimal take = credit.getAmount().min(left);
            BigDecimal rest = credit.getAmount().subtract(take);
            if (rest.signum() > 0) {
                creditRepository.save(DepositCredit.builder()
                        .customer(credit.getCustomer())
                        .sourceBooking(credit.getSourceBooking())
                        .amount(rest)
                        .expiresAt(credit.getExpiresAt())
                        .build());
                credit.setAmount(take);
            }
            credit.setStatus(DepositCreditStatus.USED);
            credit.setUsedBookingId(bookingId);
            credit.setUsedAt(LocalDateTime.now(clock));
            paymentRepository.save(Payment.builder()
                    .booking(bookingWorkflowService.getReference(bookingId))
                    .paymentType(PaymentType.DEPOSIT)
                    .paymentMethod(PaymentMethod.BANK_TRANSFER)
                    .amount(take)
                    .status(PaymentStatus.SUCCESS)
                    .transactionCode(CREDIT_PREFIX + credit.getId())
                    .confirmedAt(LocalDateTime.now(clock))
                    .note("Trừ từ cọc bảo lưu của đơn " + credit.getSourceBooking().getBookingCode())
                    .build());
            left = left.subtract(take);
            used = used.add(take);
        }
        creditRepository.saveAll(credits);
        return used;
    }
}
