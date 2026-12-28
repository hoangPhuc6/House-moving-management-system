package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.modules.payment.service.impl.DepositCreditLedger;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.payment.dto.request.DepositReceipt;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;
import com.example.house_moving_service.modules.payment.entity.Payment;
import com.example.house_moving_service.modules.payment.enums.PaymentMethod;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.mapper.PaymentMapper;
import com.example.house_moving_service.modules.payment.repository.PaymentRepository;
import com.example.house_moving_service.modules.payment.service.impl.DepositConfirmationServiceImpl;
import com.example.house_moving_service.modules.payment.util.PaymentAuditAction;
import com.example.house_moving_service.modules.quotation.dto.response.DepositQuote;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.service.QuoteDepositService;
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
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DepositConfirmationServiceImplTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Integer BOOKING_ID = 7;
    private static final Long ADMIN_ID = 3L;
    private static final LocalDateTime PAID_AT = LocalDateTime.of(2026, 12, 8, 21, 30, 5);

    @Mock private PaymentRepository paymentRepository;
    @Mock private PaymentMapper paymentMapper;
    @Mock private BookingWorkflowService bookingWorkflowService;
    @Mock private BookingAuditLogger bookingAuditLogger;
    @Mock private QuoteDepositService quoteDepositService;
    @Mock private DepositCreditLedger creditLedger;

    private DepositConfirmationServiceImpl service;
    private DepositQuote sentQuote;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-08T15:00:00Z"), ZONE);
        service = new DepositConfirmationServiceImpl(paymentRepository, paymentMapper, bookingWorkflowService,
                bookingAuditLogger, quoteDepositService, creditLedger, clock);
        when(creditLedger.reserved(any(), any())).thenReturn(BigDecimal.ZERO);
        when(creditLedger.consume(any(), any(), any())).thenReturn(BigDecimal.ZERO);

        sentQuote = new DepositQuote(55, 1, QuotationStatus.SENT, BigDecimal.valueOf(2_000_000),
                BigDecimal.valueOf(400_000), PAID_AT.plusHours(20));

        when(bookingWorkflowService.lockForUpdate(BOOKING_ID)).thenReturn(snapshot(BookingStatus.SURVEYED_PENDING_CONFIRM));
        when(bookingWorkflowService.getReference(BOOKING_ID)).thenReturn(Booking.builder().id(BOOKING_ID).build());
        when(quoteDepositService.findDepositQuote(BOOKING_ID)).thenReturn(Optional.of(sentQuote));
        when(paymentRepository.findByTransactionCode(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> {
            Payment p = i.getArgument(0);
            p.setId(90);
            return p;
        });
        when(paymentMapper.toResponse(any(Payment.class)))
                .thenAnswer(i -> PaymentResponse.builder().id(((Payment) i.getArgument(0)).getId()).build());
    }

    private static BookingSnapshot snapshot(BookingStatus status) {
        return BookingSnapshot.builder().id(BOOKING_ID).bookingCode("BK-2026-0007").status(status).build();
    }

    private static DepositReceipt webhook(long amount) {
        return new DepositReceipt(BOOKING_ID, BigDecimal.valueOf(amount), PaymentMethod.BANK_TRANSFER,
                "SEPAY-92704", PAID_AT, null, "SePay MBBank", false);
    }

    private Payment savedPayment() {
        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("SePay đủ tiền: phiếu DEPOSIT SUCCESS (confirmed_by null), báo giá ACCEPTED, đơn QUOTED_PENDING_SCHEDULE")
    void webhook_enoughMoney_confirms() {
        service.confirmDeposit(webhook(400_000));

        Payment payment = savedPayment();
        assertThat(payment.getPaymentType()).isEqualTo(PaymentType.DEPOSIT);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(payment.getTransactionCode()).isEqualTo("SEPAY-92704");
        assertThat(payment.getConfirmedBy()).isNull();
        assertThat(payment.getConfirmedAt()).isEqualTo(PAID_AT);

        verify(quoteDepositService).acceptOnDeposit(BOOKING_ID, 55, null);
        verify(bookingWorkflowService).transitionStatus(eq(BOOKING_ID), eq(BookingStatus.QUOTED_PENDING_SCHEDULE),
                isNull(), eq(PaymentAuditAction.DEPOSIT_CONFIRMED), anyString());
    }

    @Test
    @DisplayName("SePay chuyển thiếu: lưu phiếu PENDING chờ chuyển nốt, không đổi báo giá và đơn")
    void webhook_underpaid_keepsPending() {
        service.confirmDeposit(webhook(300_000));

        Payment payment = savedPayment();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(payment.getNote()).contains("Chờ khách chuyển nốt 100.000 đ");
        verify(bookingAuditLogger).log(eq(BOOKING_ID), isNull(), eq(PaymentAuditAction.DEPOSIT_PARTIAL), anyString());
        assertThat(payment.getConfirmedAt()).isNull();
        verify(quoteDepositService, never()).acceptOnDeposit(anyInt(), anyInt(), any());
        verify(bookingWorkflowService, never()).transitionStatus(anyInt(), any(), any(), anyString(), anyString());
    }

    private Payment held(long amount) {
        Payment payment = Payment.builder().id(70).booking(Booking.builder().id(BOOKING_ID).build())
                .paymentType(PaymentType.DEPOSIT).amount(BigDecimal.valueOf(amount)).status(PaymentStatus.PENDING)
                .transactionCode("SEPAY-1").build();
        when(paymentRepository.findHeldDeposits(BOOKING_ID)).thenReturn(List.of(payment));
        return payment;
    }

    @Test
    @DisplayName("Chuyển nốt phần thiếu: cộng dồn đủ cọc thì cả hai phiếu SUCCESS, đơn chốt")
    void webhook_restOfDeposit_confirmsAll() {
        Payment first = held(300_000);

        service.confirmDeposit(webhook(100_000));

        assertThat(savedPayment().getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(first.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(first.getConfirmedAt()).isEqualTo(PAID_AT);
        verify(creditLedger).consume(BOOKING_ID, BigDecimal.valueOf(1_600_000), PAID_AT);
        verify(quoteDepositService).acceptOnDeposit(BOOKING_ID, 55, null);
    }

    @Test
    @DisplayName("Chuyển lần hai vẫn thiếu: giữ cả hai phiếu chờ, ghi đúng số còn thiếu")
    void webhook_stillShort_keepsWaiting() {
        Payment first = held(200_000);

        service.confirmDeposit(webhook(50_000));

        assertThat(savedPayment().getNote()).contains("Chờ khách chuyển nốt 150.000 đ");
        assertThat(first.getStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(quoteDepositService, never()).acceptOnDeposit(anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("Báo giá mới cọc thấp hơn số đã chuyển: khách đồng ý thì chốt luôn; chưa đủ thì báo lỗi")
    void confirmByCredit_usesReceivedMoney() {
        held(300_000);
        assertThatThrownBy(() -> service.confirmByCredit(BOOKING_ID, 9L)).isInstanceOf(AppException.class);

        Payment enough = held(400_000);
        service.confirmByCredit(BOOKING_ID, 9L);
        assertThat(enough.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        verify(quoteDepositService).acceptOnDeposit(BOOKING_ID, 55, 9L);
    }

    @Test
    @DisplayName("Khách chuyển sau hạn báo giá mà job chưa chạy: SePay lưu phiếu PENDING, Admin ghi tay bị từ chối")
    void quotePastDeadline_notAccepted() {
        when(quoteDepositService.findDepositQuote(BOOKING_ID)).thenReturn(Optional.of(new DepositQuote(55, 1,
                QuotationStatus.SENT, BigDecimal.valueOf(2_000_000), BigDecimal.valueOf(400_000),
                PAID_AT.minusMinutes(1))));

        service.confirmDeposit(webhook(400_000));

        assertThat(savedPayment().getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThatThrownBy(() -> service.confirmDeposit(new DepositReceipt(BOOKING_ID, BigDecimal.valueOf(400_000),
                PaymentMethod.CASH, null, null, ADMIN_ID, null, true))).isInstanceOf(AppException.class);
        verify(bookingWorkflowService, never()).transitionStatus(anyInt(), any(), any(), anyString(), anyString());
    }

    @Test
    @DisplayName("Giờ xe đi đã qua lúc khách chuyển: lưu phiếu PENDING, đơn không sang chờ xếp xe")
    void paidAfterStart_notAccepted() {
        when(bookingWorkflowService.lockForUpdate(BOOKING_ID)).thenReturn(BookingSnapshot.builder().id(BOOKING_ID)
                .bookingCode("BK-2026-0007").status(BookingStatus.SURVEYED_PENDING_CONFIRM)
                .desiredStartAt(PAID_AT.minusMinutes(5)).build());

        service.confirmDeposit(webhook(400_000));

        assertThat(savedPayment().getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(savedPayment().getNote()).contains("đã qua giờ xe đi");
        verify(bookingWorkflowService, never()).transitionStatus(anyInt(), any(), any(), anyString(), anyString());
    }

    @Test
    @DisplayName("Chuyển trước hạn, webhook tới sau hạn: vẫn nhận cọc theo giờ khách chuyển")
    void paidBeforeDeadline_accepted() {
        when(quoteDepositService.findDepositQuote(BOOKING_ID)).thenReturn(Optional.of(new DepositQuote(55, 1,
                QuotationStatus.SENT, BigDecimal.valueOf(2_000_000), BigDecimal.valueOf(400_000),
                PAID_AT.plusMinutes(1))));

        service.confirmDeposit(webhook(400_000));

        assertThat(savedPayment().getStatus()).isEqualTo(PaymentStatus.SUCCESS);
    }

    @Test
    @DisplayName("Tiền tới khi đơn đã EXPIRED: lưu phiếu PENDING để Admin quyết định")
    void webhook_expiredBooking_keepsPending() {
        when(bookingWorkflowService.lockForUpdate(BOOKING_ID)).thenReturn(snapshot(BookingStatus.EXPIRED));

        service.confirmDeposit(webhook(400_000));

        Payment payment = savedPayment();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(payment.getNote()).contains("EXPIRED");
        verify(quoteDepositService, never()).acceptOnDeposit(anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("SePay gửi lại cùng giao dịch: trả phiếu cũ, không ghi lại")
    void webhook_duplicate_returnsExisting() {
        Payment existing = Payment.builder().id(80).transactionCode("SEPAY-92704").status(PaymentStatus.SUCCESS).build();
        when(paymentRepository.findByTransactionCode("SEPAY-92704")).thenReturn(Optional.of(existing));

        PaymentResponse response = service.confirmDeposit(webhook(400_000));

        assertThat(response.getId()).isEqualTo(80);
        verify(paymentRepository, never()).save(any());
        verify(quoteDepositService, never()).acceptOnDeposit(anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("Admin ghi tay (strict) khi đơn không còn chờ cọc: báo ERR_DEPOSIT_NOT_ACCEPTABLE, không lưu phiếu")
    void manual_strict_notAcceptable_throws() {
        when(quoteDepositService.findDepositQuote(BOOKING_ID)).thenReturn(Optional.empty());
        DepositReceipt receipt = new DepositReceipt(BOOKING_ID, BigDecimal.valueOf(400_000), PaymentMethod.CASH,
                null, null, ADMIN_ID, null, true);

        assertThatThrownBy(() -> service.confirmDeposit(receipt))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_DEPOSIT_NOT_ACCEPTABLE);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("Admin ghi tay đủ tiền: confirmed_by là Admin, nhật ký ghi theo Admin")
    void manual_confirms_withAdmin() {
        DepositReceipt receipt = new DepositReceipt(BOOKING_ID, BigDecimal.valueOf(400_000), PaymentMethod.CASH,
                null, null, ADMIN_ID, "Thu tien mat", true);

        service.confirmDeposit(receipt);

        Payment payment = savedPayment();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(payment.getConfirmedBy()).isEqualTo(3);
        assertThat(payment.getConfirmedAt()).isNotNull();
        verify(quoteDepositService).acceptOnDeposit(BOOKING_ID, 55, ADMIN_ID);
        verify(bookingWorkflowService).transitionStatus(eq(BOOKING_ID), eq(BookingStatus.QUOTED_PENDING_SCHEDULE),
                eq(ADMIN_ID), eq(PaymentAuditAction.DEPOSIT_CONFIRMED), anyString());
    }

    @Test
    @DisplayName("Admin duyệt phiếu chờ chuyển thiếu: bỏ qua kiểm số tiền, xác nhận cọc")
    void approvePending_underpaid_confirms() {
        Payment pending = Payment.builder()
                .id(91)
                .booking(Booking.builder().id(BOOKING_ID).build())
                .paymentType(PaymentType.DEPOSIT)
                .paymentMethod(PaymentMethod.BANK_TRANSFER)
                .amount(BigDecimal.valueOf(300_000))
                .status(PaymentStatus.PENDING)
                .build();

        service.approvePendingDeposit(pending, ADMIN_ID);

        assertThat(pending.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(pending.getConfirmedBy()).isEqualTo(3);
        verify(quoteDepositService).acceptOnDeposit(BOOKING_ID, 55, ADMIN_ID);
    }

    @Test
    @DisplayName("Admin duyệt phiếu chờ khi đơn đã EXPIRED: báo lỗi để Admin từ chối và hoàn tiền")
    void approvePending_expired_throws() {
        when(bookingWorkflowService.lockForUpdate(BOOKING_ID)).thenReturn(snapshot(BookingStatus.EXPIRED));
        Payment pending = Payment.builder()
                .id(91)
                .booking(Booking.builder().id(BOOKING_ID).build())
                .paymentType(PaymentType.DEPOSIT)
                .amount(BigDecimal.valueOf(400_000))
                .status(PaymentStatus.PENDING)
                .build();

        assertThatThrownBy(() -> service.approvePendingDeposit(pending, ADMIN_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_DEPOSIT_NOT_ACCEPTABLE);
        assertThat(pending.getStatus()).isEqualTo(PaymentStatus.PENDING);
    }
}
