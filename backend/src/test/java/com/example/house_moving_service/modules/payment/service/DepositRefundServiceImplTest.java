package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.modules.payment.service.impl.DepositCreditLedger;
import com.example.house_moving_service.modules.booking.entity.Booking;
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
import com.example.house_moving_service.modules.payment.service.impl.DepositRefundServiceImpl;
import com.example.house_moving_service.modules.payment.service.impl.RefundServiceImpl;
import com.example.house_moving_service.modules.payment.util.PaymentAuditAction;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DepositRefundServiceImplTest {

    private static final Integer BOOKING_ID = 7;
    private static final Long ACTOR_ID = 3L;

    @Mock private PaymentRepository paymentRepository;
    @Mock private PaymentMapper paymentMapper;
    @Mock private BookingWorkflowService bookingWorkflowService;
    @Mock private BookingAuditLogger bookingAuditLogger;
    @Mock private PricingSettingsProvider pricingSettingsProvider;
    @Mock private DepositCreditLedger creditLedger;

    private DepositRefundServiceImpl service;
    private Booking booking;
    private List<Payment> payments;
    private final List<Payment> saved = new ArrayList<>();

    @BeforeEach
    void setUp() {
        RefundServiceImpl refundService = new RefundServiceImpl(paymentRepository, paymentMapper, bookingWorkflowService,
                bookingAuditLogger, null, creditLedger, pricingSettingsProvider, null, null);
        service = new DepositRefundServiceImpl(paymentRepository, paymentMapper, bookingAuditLogger,
                pricingSettingsProvider, creditLedger, refundService);
        booking = Booking.builder().id(BOOKING_ID).build();
        payments = new ArrayList<>();
        when(paymentRepository.findAllByBookingId(BOOKING_ID)).thenReturn(payments);
        when(bookingWorkflowService.getReference(BOOKING_ID)).thenReturn(booking);
        when(pricingSettingsProvider.get()).thenReturn(PricingSettingsSnapshot.builder()
                .customerFaultForfeitPercent(BigDecimal.valueOf(30)).build());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> {
            Payment p = i.getArgument(0);
            saved.add(p);
            return p;
        });
        when(paymentMapper.toResponse(any(Payment.class)))
                .thenAnswer(i -> PaymentResponse.builder().amount(((Payment) i.getArgument(0)).getAmount()).build());
    }

    private Payment payment(PaymentType type, PaymentStatus status, long amount, String txnCode) {
        Payment p = Payment.builder().booking(booking).paymentType(type).status(status)
                .paymentMethod(PaymentMethod.BANK_TRANSFER).amount(BigDecimal.valueOf(amount))
                .transactionCode(txnCode).build();
        payments.add(p);
        return p;
    }

    private List<Payment> refunds() {
        return saved.stream().filter(p -> p.getPaymentType() == PaymentType.REFUND).toList();
    }

    @Test
    @DisplayName("REFUND_FULL: phiếu REFUND PENDING bằng toàn bộ cọc đã thu, ghi nhật ký")
    void refundFull() {
        payment(PaymentType.DEPOSIT, PaymentStatus.SUCCESS, 400_000, "SEPAY-1");

        List<PaymentResponse> result = service.settleOnCancel(BOOKING_ID, CancelMode.REFUND_FULL, ACTOR_ID, "đổi ý");

        assertThat(result).hasSize(1);
        Payment refund = refunds().get(0);
        assertThat(refund.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(refund.getAmount()).isEqualByComparingTo("400000");
        assertThat(refund.getNote()).contains("hoàn toàn bộ cọc").contains("Hủy đơn: đổi ý");
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(ACTOR_ID), eq(PaymentAuditAction.DEPOSIT_REFUND_CREATED),
                anyString());
    }

    @Test
    @DisplayName("REFUND_PARTIAL: giữ 30% cọc, hoàn 70%")
    void refundPartial() {
        payment(PaymentType.DEPOSIT, PaymentStatus.SUCCESS, 400_000, null);

        service.settleOnCancel(BOOKING_ID, CancelMode.REFUND_PARTIAL, ACTOR_ID, null);

        Payment refund = refunds().get(0);
        assertThat(refund.getAmount()).isEqualByComparingTo("280000");
        assertThat(refund.getNote()).contains("giữ 30% cọc (120.000 đ)");
    }

    @Test
    @DisplayName("FORFEIT: không tạo phiếu hoàn, ghi nhật ký mất cọc")
    void forfeit() {
        payment(PaymentType.DEPOSIT, PaymentStatus.SUCCESS, 400_000, null);

        List<PaymentResponse> result = service.settleOnCancel(BOOKING_ID, CancelMode.FORFEIT, ACTOR_ID, null);

        assertThat(result).isEmpty();
        assertThat(refunds()).isEmpty();
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(ACTOR_ID), eq(PaymentAuditAction.DEPOSIT_FORFEITED),
                argThat(note -> note.contains("mất cọc")));
    }

    @Test
    @DisplayName("Chưa cọc (cancel_mode null, không có phiếu): không làm gì")
    void notDeposited() {
        assertThat(service.settleOnCancel(BOOKING_ID, null, ACTOR_ID, null)).isEmpty();
        verify(paymentRepository, never()).save(any());
        verify(bookingAuditLogger, never()).log(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Cọc PENDING: khách khai đã chuyển → CANCELLED, không hoàn; SePay đã báo tiền → CANCELLED và hoàn đủ")
    void pendingDeposits() {
        Payment claimed = payment(PaymentType.DEPOSIT, PaymentStatus.PENDING, 400_000, "DEP-BK20260007-123456");
        Payment sepay = payment(PaymentType.DEPOSIT, PaymentStatus.PENDING, 300_000, "SEPAY-9");

        service.settleOnCancel(BOOKING_ID, null, ACTOR_ID, "hết hạn");

        assertThat(claimed.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        assertThat(sepay.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        assertThat(claimed.getNote()).contains("Hủy đơn: hết hạn");
        assertThat(refunds()).singleElement().satisfies(r -> {
            assertThat(r.getAmount()).isEqualByComparingTo("300000");
            assertThat(r.getNote()).contains("chưa được nhận làm cọc");
        });
    }

    @Test
    @DisplayName("FORFEIT vẫn hoàn đủ khoản SePay chưa được nhận làm cọc (không phải cọc nên không bị giữ)")
    void forfeit_withUnacceptedTransfer() {
        payment(PaymentType.DEPOSIT, PaymentStatus.SUCCESS, 400_000, "SEPAY-1");
        payment(PaymentType.DEPOSIT, PaymentStatus.PENDING, 50_000, "SEPAY-2");

        service.settleOnCancel(BOOKING_ID, CancelMode.FORFEIT, ACTOR_ID, null);

        assertThat(refunds()).singleElement()
                .satisfies(r -> assertThat(r.getAmount()).isEqualByComparingTo("50000"));
    }

    @Test
    @DisplayName("Đơn đã có phiếu REFUND còn hiệu lực: không tạo thêm")
    void refundAlreadyExists() {
        payment(PaymentType.DEPOSIT, PaymentStatus.SUCCESS, 400_000, null);
        payment(PaymentType.REFUND, PaymentStatus.PENDING, 400_000, null);

        assertThat(service.settleOnCancel(BOOKING_ID, CancelMode.REFUND_FULL, ACTOR_ID, null)).isEmpty();
        verify(paymentRepository, never()).save(any());
    }
}
