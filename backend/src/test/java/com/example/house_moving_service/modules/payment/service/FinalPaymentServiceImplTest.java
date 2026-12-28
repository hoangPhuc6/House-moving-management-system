package com.example.house_moving_service.modules.payment.service;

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
import com.example.house_moving_service.modules.payment.service.impl.FinalPaymentServiceImpl;
import com.example.house_moving_service.modules.payment.util.PaymentAuditAction;
import com.example.house_moving_service.modules.scheduling.service.MovingScheduleLookupService;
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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Đơn mẫu: giá chốt 2.000.000, phí chờ 100.000, đã cọc 400.000 → phải trả 1.700.000.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FinalPaymentServiceImplTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Integer BOOKING_ID = 7;
    private static final Long ADMIN_ID = 3L;
    private static final BigDecimal DUE = BigDecimal.valueOf(1_700_000);

    @Mock private PaymentRepository paymentRepository;
    @Mock private PaymentMapper paymentMapper;
    @Mock private BookingWorkflowService bookingWorkflowService;
    @Mock private BookingAuditLogger bookingAuditLogger;
    @Mock private MovingScheduleLookupService movingScheduleLookupService;
    @Mock private MaterialSlipLookupService materialSlipLookupService;
    @Mock private PaymentQrService paymentQrService;
    @Mock private RefundService refundService;

    private FinalPaymentServiceImpl service;
    private Booking booking;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-15T03:00:00Z"), ZONE);
        service = new FinalPaymentServiceImpl(paymentRepository, paymentMapper, bookingWorkflowService,
                bookingAuditLogger, movingScheduleLookupService, materialSlipLookupService, paymentQrService,
                refundService, clock);

        booking = Booking.builder().id(BOOKING_ID).bookingCode("BK-2026-0007")
                .serviceMode(ServiceMode.TRUCK_ONLY).finalAmount(BigDecimal.valueOf(2_000_000)).build();
        when(bookingWorkflowService.getReference(BOOKING_ID)).thenReturn(booking);
        givenStatus(BookingStatus.PENDING_PAYMENT_OR_CLAIM);

        when(movingScheduleLookupService.findWaitFee(BOOKING_ID)).thenReturn(BigDecimal.valueOf(100_000));
        when(movingScheduleLookupService.isHandoverConfirmed(BOOKING_ID)).thenReturn(true);
        when(paymentRepository.sumAmount(BOOKING_ID, PaymentType.DEPOSIT, PaymentStatus.SUCCESS))
                .thenReturn(BigDecimal.valueOf(400_000));
        givenFinalPaid(0);

        when(paymentRepository.findByTransactionCode(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> {
            Payment p = i.getArgument(0);
            p.setId(90);
            return p;
        });
        when(paymentMapper.toResponse(any(Payment.class)))
                .thenAnswer(i -> PaymentResponse.builder().id(((Payment) i.getArgument(0)).getId()).build());
    }

    private void givenStatus(BookingStatus status) {
        BookingSnapshot snapshot = BookingSnapshot.builder().id(BOOKING_ID).bookingCode("BK-2026-0007")
                .status(status).build();
        when(bookingWorkflowService.lockForUpdate(BOOKING_ID)).thenReturn(snapshot);
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(snapshot);
    }

    /** Đã thu trước khi ghi phiếu, rồi sau khi ghi (lần đọc thứ hai, lúc xét COMPLETED). */
    private void givenFinalPaid(long before, long... after) {
        var stub = when(paymentRepository.sumAmount(BOOKING_ID, PaymentType.FINAL, PaymentStatus.SUCCESS))
                .thenReturn(BigDecimal.valueOf(before));
        for (long value : after) {
            stub = stub.thenReturn(BigDecimal.valueOf(value));
        }
    }

    private void givenFullPackageSlip(boolean returned) {
        booking.setServiceMode(ServiceMode.FULL_PACKAGE);
        when(materialSlipLookupService.hasSlip(BOOKING_ID)).thenReturn(true);
        when(materialSlipLookupService.isSlipReturned(BOOKING_ID)).thenReturn(returned);
    }

    private Payment savedPayment() {
        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(captor.capture());
        return captor.getValue();
    }

    private void verifyCompleted() {
        verify(bookingWorkflowService).transitionStatus(eq(BOOKING_ID), eq(BookingStatus.COMPLETED), eq(ADMIN_ID),
                eq(PaymentAuditAction.BOOKING_COMPLETED), anyString());
    }

    private void verifyNotCompleted() {
        verify(bookingWorkflowService, never()).transitionStatus(any(), eq(BookingStatus.COMPLETED), any(), any(),
                any());
    }

    @Test
    @DisplayName("getInfo: phải trả = giá chốt + phí chờ − cọc đã thu; đã mở thì có QR cho số còn lại")
    void getInfo_open() {
        givenFinalPaid(500_000);
        when(paymentQrService.buildQrUrl(BigDecimal.valueOf(1_200_000), "BK20260007")).thenReturn("qr");

        FinalPaymentInfoResponse info = service.getInfo(BOOKING_ID);

        assertThat(info.getAmountDue()).isEqualByComparingTo(DUE);
        assertThat(info.getFinalPaid()).isEqualByComparingTo("500000");
        assertThat(info.getRemaining()).isEqualByComparingTo("1200000");
        assertThat(info.isOpen()).isTrue();
        assertThat(info.getClosedReason()).isNull();
        assertThat(info.isSlipRequired()).isFalse();
        assertThat(info.getPaymentCode()).isEqualTo("BK20260007");
        assertThat(info.getQrUrl()).isEqualTo("qr");
    }

    @Test
    @DisplayName("getInfo: khách chưa xác nhận quyết toán thì chưa mở, không có QR")
    void getInfo_notHandedOver() {
        when(movingScheduleLookupService.isHandoverConfirmed(BOOKING_ID)).thenReturn(false);

        FinalPaymentInfoResponse info = service.getInfo(BOOKING_ID);

        assertThat(info.isOpen()).isFalse();
        assertThat(info.getClosedReason()).contains("chưa xác nhận quyết toán");
        assertThat(info.getQrUrl()).isNull();
        verify(paymentQrService, never()).buildQrUrl(any(), any());
    }

    @Test
    @DisplayName("Admin ghi thu đủ, TRUCK_ONLY: phiếu FINAL SUCCESS, nhật ký, đơn COMPLETED không cần phiếu vật tư")
    void recordFinal_fullyPaid_truckOnly_completes() {
        givenFinalPaid(0, 1_700_000);

        service.recordFinal(BOOKING_ID, DUE, PaymentMethod.CASH, " tiền mặt ", ADMIN_ID);

        Payment payment = savedPayment();
        assertThat(payment.getPaymentType()).isEqualTo(PaymentType.FINAL);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(payment.getPaymentMethod()).isEqualTo(PaymentMethod.CASH);
        assertThat(payment.getConfirmedBy()).isEqualTo(3);
        assertThat(payment.getConfirmedAt()).isEqualTo(LocalDateTime.of(2026, 12, 15, 10, 0));
        assertThat(payment.getNote()).isEqualTo("tiền mặt");
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(ADMIN_ID), eq(PaymentAuditAction.FINAL_PAYMENT_CONFIRMED),
                anyString());
        verify(materialSlipLookupService, never()).hasSlip(any());
        verifyCompleted();
    }

    @Test
    @DisplayName("Thu đủ nhưng phiếu vật tư chưa trả kho (trọn gói): chưa COMPLETED")
    void recordFinal_fullyPaid_slipNotReturned_waits() {
        givenFullPackageSlip(false);
        givenFinalPaid(0, 1_700_000);

        service.recordFinal(BOOKING_ID, DUE, PaymentMethod.CASH, null, ADMIN_ID);

        assertThat(savedPayment().getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        verifyNotCompleted();
    }

    @Test
    @DisplayName("Trọn gói thu đủ, phiếu đã trả kho: COMPLETED")
    void recordFinal_fullyPaid_slipReturned_completes() {
        givenFullPackageSlip(true);
        givenFinalPaid(0, 1_700_000);

        service.recordFinal(BOOKING_ID, DUE, PaymentMethod.BANK_TRANSFER, null, ADMIN_ID);

        verifyCompleted();
    }

    @Test
    @DisplayName("Thu một phần: ghi phiếu, chưa COMPLETED")
    void recordFinal_partial_notCompleted() {
        givenFinalPaid(0, 1_000_000);

        service.recordFinal(BOOKING_ID, BigDecimal.valueOf(1_000_000), PaymentMethod.CASH, null, ADMIN_ID);

        assertThat(savedPayment().getAmount()).isEqualByComparingTo("1000000");
        verifyNotCompleted();
    }

    @Test
    @DisplayName("Chưa mở: khách chưa xác nhận quyết toán, hoặc đơn chưa bàn giao → ERR_FINAL_PAYMENT_NOT_OPEN")
    void recordFinal_notOpen() {
        when(movingScheduleLookupService.isHandoverConfirmed(BOOKING_ID)).thenReturn(false);
        assertThatThrownBy(() -> service.recordFinal(BOOKING_ID, DUE, PaymentMethod.CASH, null, ADMIN_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_FINAL_PAYMENT_NOT_OPEN);

        when(movingScheduleLookupService.isHandoverConfirmed(BOOKING_ID)).thenReturn(true);
        givenStatus(BookingStatus.IN_TRANSIT);
        assertThatThrownBy(() -> service.recordFinal(BOOKING_ID, DUE, PaymentMethod.CASH, null, ADMIN_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_FINAL_PAYMENT_NOT_OPEN);

        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("Vượt số còn lại → ERR_FINAL_PAYMENT_EXCEEDED; đã thu đủ → ERR_FINAL_PAYMENT_ALREADY_PAID")
    void recordFinal_exceeded_or_alreadyPaid() {
        assertThatThrownBy(() -> service.recordFinal(BOOKING_ID, BigDecimal.valueOf(1_700_001), PaymentMethod.CASH,
                null, ADMIN_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_FINAL_PAYMENT_EXCEEDED);

        givenFinalPaid(1_700_000);
        assertThatThrownBy(() -> service.recordFinal(BOOKING_ID, BigDecimal.ONE, PaymentMethod.CASH, null, ADMIN_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_FINAL_PAYMENT_ALREADY_PAID);

        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("Admin xác nhận phiếu FINAL PENDING: SUCCESS, thu đủ thì COMPLETED")
    void approvePendingFinal_completes() {
        givenFinalPaid(0, 1_700_000);
        Payment pending = Payment.builder().id(91).booking(booking).paymentType(PaymentType.FINAL)
                .paymentMethod(PaymentMethod.BANK_TRANSFER).amount(DUE).status(PaymentStatus.PENDING).build();

        service.approvePendingFinal(pending, ADMIN_ID);

        assertThat(pending.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(pending.getConfirmedBy()).isEqualTo(3);
        verifyCompleted();
    }

    @Test
    @DisplayName("Admin xác nhận phiếu FINAL khi đơn đã thu đủ → ERR_FINAL_PAYMENT_ALREADY_PAID (chuyển trùng)")
    void approvePendingFinal_alreadyPaid() {
        givenFinalPaid(1_700_000);
        Payment pending = Payment.builder().id(91).booking(booking).paymentType(PaymentType.FINAL)
                .paymentMethod(PaymentMethod.BANK_TRANSFER).amount(DUE).status(PaymentStatus.PENDING).build();

        assertThatThrownBy(() -> service.approvePendingFinal(pending, ADMIN_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_FINAL_PAYMENT_ALREADY_PAID);
        assertThat(pending.getStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    @DisplayName("SePay báo đúng số còn phải trả: phiếu FINAL SUCCESS không người xác nhận, đơn COMPLETED")
    void recordTransfer_exactAmount_confirms() {
        givenFinalPaid(0, 1_700_000);
        LocalDateTime paidAt = LocalDateTime.of(2026, 12, 15, 9, 0);

        service.recordTransfer(new FinalTransfer(BOOKING_ID, DUE, "SEPAY-1", paidAt, "SePay MBBank"));

        Payment payment = savedPayment();
        assertThat(payment.getPaymentType()).isEqualTo(PaymentType.FINAL);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(payment.getTransactionCode()).isEqualTo("SEPAY-1");
        assertThat(payment.getConfirmedBy()).isNull();
        assertThat(payment.getConfirmedAt()).isEqualTo(paidAt);
        assertThat(payment.getNote()).isEqualTo("SePay MBBank");
        verify(bookingAuditLogger).log(eq(BOOKING_ID), isNull(), eq(PaymentAuditAction.FINAL_PAYMENT_CONFIRMED),
                contains("SePay tự xác nhận"));
        verify(bookingWorkflowService).transitionStatus(eq(BOOKING_ID), eq(BookingStatus.COMPLETED), isNull(),
                eq(PaymentAuditAction.BOOKING_COMPLETED), anyString());
    }

    @Test
    @DisplayName("SePay báo đủ tiền nhưng vật tư chưa trả kho: phiếu SUCCESS, đơn chưa COMPLETED")
    void recordTransfer_exactAmount_slipNotReturned_waits() {
        givenFullPackageSlip(false);
        givenFinalPaid(0, 1_700_000);

        service.recordTransfer(new FinalTransfer(BOOKING_ID, DUE, "SEPAY-1", null, null));

        assertThat(savedPayment().getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(savedPayment().getConfirmedAt()).isEqualTo(LocalDateTime.of(2026, 12, 15, 10, 0));
        verifyNotCompleted();
    }

    @Test
    @DisplayName("SePay báo thiếu: ghi nhận luôn, đơn chưa COMPLETED, chờ khách chuyển nốt")
    void recordTransfer_underpaid_confirmsPart() {
        givenFinalPaid(0, 1_000_000);

        service.recordTransfer(new FinalTransfer(BOOKING_ID, BigDecimal.valueOf(1_000_000), "SEPAY-1", null, null));

        assertThat(savedPayment().getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        verifyNotCompleted();
    }

    @Test
    @DisplayName("SePay báo dư: ghi nhận, lập phiếu hoàn phần dư, đơn COMPLETED")
    void recordTransfer_overpaid_refundsExcess() {
        givenFinalPaid(0, 1_800_000);

        service.recordTransfer(new FinalTransfer(BOOKING_ID, BigDecimal.valueOf(1_800_000), "SEPAY-1", null, null));

        assertThat(savedPayment().getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        verify(refundService).settleOverpaid(BOOKING_ID, BigDecimal.valueOf(100_000), null);
        verify(bookingWorkflowService).transitionStatus(eq(BOOKING_ID), eq(BookingStatus.COMPLETED), isNull(),
                eq(PaymentAuditAction.BOOKING_COMPLETED), anyString());
    }

    @Test
    @DisplayName("SePay báo đúng số tiền nhưng khách chưa xác nhận quyết toán: phiếu PENDING chờ Admin")
    void recordTransfer_notOpen_keepsPending() {
        when(movingScheduleLookupService.isHandoverConfirmed(BOOKING_ID)).thenReturn(false);

        service.recordTransfer(new FinalTransfer(BOOKING_ID, DUE, "SEPAY-1", null, null));

        assertThat(savedPayment().getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(savedPayment().getNote()).contains("chưa xác nhận quyết toán");
        verifyNotCompleted();
    }

    @Test
    @DisplayName("SePay gửi lại cùng mã giao dịch: trả phiếu cũ, không ghi thêm")
    void recordTransfer_duplicate() {
        Payment existing = Payment.builder().id(80).build();
        when(paymentRepository.findByTransactionCode("SEPAY-1")).thenReturn(Optional.of(existing));

        PaymentResponse response = service.recordTransfer(new FinalTransfer(BOOKING_ID, DUE, "SEPAY-1", null, null));

        assertThat(response.getId()).isEqualTo(80);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("SePay báo tiền khi đơn đã thu đủ: vẫn lưu PENDING, ghi chú lý do để Admin xử lý")
    void recordTransfer_alreadyPaid_notes() {
        givenFinalPaid(1_700_000);

        service.recordTransfer(new FinalTransfer(BOOKING_ID, DUE, "SEPAY-2", null, null));

        assertThat(savedPayment().getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(savedPayment().getNote()).contains("Chờ Admin xử lý").contains("thu đủ");
    }

    @Test
    @DisplayName("tryComplete (phiếu vừa trả kho): đã thu đủ thì COMPLETED; còn nợ hoặc chưa bàn giao thì bỏ qua")
    void tryComplete() {
        givenFullPackageSlip(true);
        givenFinalPaid(1_700_000);
        assertThat(service.tryComplete(BOOKING_ID, ADMIN_ID)).isTrue();
        verifyCompleted();
    }

    @Test
    @DisplayName("tryComplete: còn nợ, hoặc đơn không ở PENDING_PAYMENT_OR_CLAIM → false")
    void tryComplete_notReady() {
        givenFinalPaid(1_000_000);
        assertThat(service.tryComplete(BOOKING_ID, ADMIN_ID)).isFalse();

        givenFinalPaid(1_700_000);
        givenStatus(BookingStatus.COMPLETED);
        assertThat(service.tryComplete(BOOKING_ID, ADMIN_ID)).isFalse();

        verifyNotCompleted();
    }

    @Test
    @DisplayName("tryComplete: cọc đã đủ trả hết (phải trả ≤ 0) thì COMPLETED ngay khi khách xác nhận quyết toán")
    void tryComplete_depositCoversAll() {
        when(paymentRepository.sumAmount(BOOKING_ID, PaymentType.DEPOSIT, PaymentStatus.SUCCESS))
                .thenReturn(BigDecimal.valueOf(2_100_000));

        assertThat(service.tryComplete(BOOKING_ID, ADMIN_ID)).isTrue();
        verifyCompleted();
    }
}
