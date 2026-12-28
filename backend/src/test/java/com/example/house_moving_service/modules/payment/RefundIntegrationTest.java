package com.example.house_moving_service.modules.payment;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.request.ManagementCancelBookingRequest;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.CancelCause;
import com.example.house_moving_service.modules.booking.enums.CancelMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.booking.service.BookingManagementService;
import com.example.house_moving_service.modules.claim.service.ClaimManagementService;
import com.example.house_moving_service.modules.payment.dto.request.ConfirmPaymentRequest;
import com.example.house_moving_service.modules.payment.dto.request.CreatePaymentRequest;
import com.example.house_moving_service.modules.payment.dto.request.FinalTransfer;
import com.example.house_moving_service.modules.payment.dto.request.RefundPayeeRequest;
import com.example.house_moving_service.modules.payment.dto.response.CancelPreviewResponse;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;
import com.example.house_moving_service.modules.payment.dto.response.RevenueSummary;
import com.example.house_moving_service.modules.payment.enums.PaymentMethod;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.enums.RefundReason;
import com.example.house_moving_service.modules.payment.service.FinalPaymentService;
import com.example.house_moving_service.modules.payment.service.PaymentLookupService;
import com.example.house_moving_service.modules.payment.service.PaymentManagementService;
import com.example.house_moving_service.modules.payment.service.PaymentService;
import com.example.house_moving_service.modules.payment.service.PaymentStatisticsService;
import com.example.house_moving_service.modules.payment.service.RefundService;
import com.example.house_moving_service.modules.survey.SurveyDbFixture;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Tiền trả lại khách trên PostgreSQL thật. Đơn mẫu: giá chốt 2.000.000, đã cọc 400.000. */
@SpringBootTest
@Transactional
class RefundIntegrationTest {

    @Autowired private RefundService refundService;
    @Autowired private PaymentManagementService paymentManagementService;
    @Autowired private PaymentService paymentService;
    @Autowired private PaymentLookupService paymentLookupService;
    @Autowired private PaymentStatisticsService paymentStatisticsService;
    @Autowired private FinalPaymentService finalPaymentService;
    @Autowired private BookingManagementService bookingManagementService;
    @Autowired private ClaimManagementService claimManagementService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingRouteRepository bookingRouteRepository;
    @Autowired private BookingSurveyRepository bookingSurveyRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    private SurveyDbFixture fixture;
    private Long owner;
    private Long staff;
    private Integer bookingId;

    @BeforeEach
    void setUp() {
        fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository, bookingSurveyRepository);
        owner = fixture.userId(SurveyDbFixture.CUSTOMER_EMAIL);
        staff = fixture.userId(SurveyDbFixture.HUNG);
        Booking booking = fixture.booking("BK-REFUND-1", LocalDateTime.now().plusDays(3));
        bookingId = booking.getId();
        jdbc.update("UPDATE bookings SET status = 'QUOTED_PENDING_SCHEDULE', final_amount = 2000000 WHERE id = ?", bookingId);
        income("DEPOSIT", "400000", "SEPAY-T1");
    }

    private void income(String type, String amount, String code) {
        jdbc.update("""
                INSERT INTO payments (booking_id, payment_type, payment_method, amount, status, transaction_code, confirmed_at, created_at)
                VALUES (?, ?, 'BANK_TRANSFER', ?, 'SUCCESS', ?, now(), now())""", bookingId, type, new BigDecimal(amount), code);
        entityManager.clear();
    }

    private void handedOver() {
        jdbc.update("UPDATE bookings SET status = 'PENDING_PAYMENT_OR_CLAIM' WHERE id = ?", bookingId);
        jdbc.update("""
                INSERT INTO moving_schedules (booking_id, scheduled_start_at, scheduled_end_at, handover_confirmed_at, created_at)
                VALUES (?, now(), now(), now(), now())""", bookingId);
        entityManager.clear();
    }

    private void sync() {
        entityManager.flush();
        entityManager.clear();
    }

    private List<PaymentResponse> refunds() {
        sync();
        return paymentService.getPaymentsByBookingId(bookingId, owner).stream()
                .filter(p -> p.getPaymentType() == PaymentType.REFUND).toList();
    }

    private String status() {
        sync();
        return jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, bookingId);
    }

    private void cancel(CancelCause cause) {
        bookingManagementService.cancelBookingByManagement(bookingId,
                ManagementCancelBookingRequest.builder().reason("Xe hỏng").cause(cause).build(), staff);
    }

    private static RefundPayeeRequest payee() {
        return new RefundPayeeRequest("Vietcombank", "0123456789", "nguyễn thị lan");
    }

    private CreatePaymentRequest refund(String amount) {
        return CreatePaymentRequest.builder().bookingId(bookingId).paymentType(PaymentType.REFUND)
                .paymentMethod(PaymentMethod.BANK_TRANSFER).amount(new BigDecimal(amount)).build();
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(expected);
    }

    @Test
    @DisplayName("Hủy đơn → phiếu chờ; khách nhập tài khoản nhận; chuyển rồi thì không sửa được; lần sau có sẵn để điền")
    void payeeOfCancelRefund() {
        cancel(CancelCause.COMPANY);
        PaymentResponse pending = refunds().get(0);
        assertThat(pending.getRefundReason()).isEqualTo(RefundReason.DEPOSIT_CANCEL);
        assertThat(pending.getAmount()).isEqualByComparingTo("400000");
        assertThat(refundService.findLastPayee(owner)).isEmpty();

        assertError(() -> refundService.updatePayeeByCustomer(pending.getId(), payee(), staff), ErrorCode.ERR_BOOKING_FORBIDDEN);
        PaymentResponse saved = refundService.updatePayeeByCustomer(pending.getId(), payee(), owner);
        assertThat(saved.getPayeeAccountName()).isEqualTo("NGUYỄN THỊ LAN");
        sync();
        assertThat(refundService.findLastPayee(owner)).get().satisfies(p -> assertThat(p.accountNumber()).isEqualTo("0123456789"));

        paymentManagementService.confirmPayment(pending.getId(), new ConfirmPaymentRequest(), staff);
        sync();
        assertError(() -> refundService.updatePayeeByStaff(pending.getId(), payee(), staff), ErrorCode.ERR_PAYMENT_INVALID_STATUS);
        // Nhật ký không lộ số tài khoản
        assertThat(jdbc.queryForObject("SELECT count(*) FROM booking_audit_logs WHERE booking_id = ? AND detail LIKE '%0123456789%'",
                Integer.class, bookingId)).isZero();
    }

    @Test
    @DisplayName("Phiếu cọc không sửa tài khoản nhận được")
    void payeeOnlyOnRefund() {
        Integer deposit = paymentService.getPaymentsByBookingId(bookingId, owner).get(0).getId();
        assertError(() -> refundService.updatePayeeByCustomer(deposit, payee(), owner), ErrorCode.ERR_PAYMENT_INVALID_STATUS);
    }

    @Test
    @DisplayName("Hoàn tay: tối đa bằng số đã thu trừ phiếu hoàn đang chờ")
    void refundCap() {
        assertError(() -> paymentManagementService.createRefund(refund("400001"), staff), ErrorCode.ERR_REFUND_EXCEEDED);
        paymentManagementService.createRefund(refund("150000"), staff);
        sync();
        assertThat(refundService.refundable(bookingId)).isEqualByComparingTo("250000");
        assertError(() -> paymentManagementService.recordManualPayment(refund("250001"), staff), ErrorCode.ERR_REFUND_EXCEEDED);

        // Tiền SePay chuyển trùng: chưa nhận thì chưa tính, từ chối thì tự lập phiếu trả lại nên không hoàn tay thêm được
        PaymentResponse dup = finalPaymentService.recordTransfer(new FinalTransfer(bookingId, new BigDecimal("900000"), "SEPAY-T9", LocalDateTime.now(), null));
        sync();
        assertThat(refundService.refundable(bookingId)).isEqualByComparingTo("250000");
        paymentManagementService.rejectPayment(dup.getId(), "chuyển trùng", staff);
        assertThat(refunds()).anySatisfy(p -> {
            assertThat(p.getRefundReason()).isEqualTo(RefundReason.TRANSFER_RETURNED);
            assertThat(p.getAmount()).isEqualByComparingTo("900000");
            assertThat(p.getStatus()).isEqualTo(PaymentStatus.PENDING);
        });
        assertThat(refundService.refundable(bookingId)).isEqualByComparingTo("250000");
    }

    @Test
    @DisplayName("Trả lại tiền chuyển nhầm không làm mất phiếu hoàn cọc khi hủy đơn sau đó")
    void returnedTransferDoesNotBlockDepositRefund() {
        PaymentResponse dup = finalPaymentService.recordTransfer(new FinalTransfer(bookingId, new BigDecimal("50000"), "SEPAY-T8", LocalDateTime.now(), null));
        sync();
        paymentManagementService.rejectPayment(dup.getId(), null, staff);
        sync();
        cancel(CancelCause.COMPANY);
        assertThat(refunds()).extracting(PaymentResponse::getRefundReason)
                .containsExactlyInAnyOrder(RefundReason.TRANSFER_RETURNED, RefundReason.DEPOSIT_CANCEL);
    }

    @Test
    @DisplayName("Nợ 1.600.000, SePay báo đúng 1.600.000: tự xác nhận, đơn hoàn thành, gửi lại webhook không ghi thêm")
    void exactTransferConfirmsItself() {
        handedOver();
        FinalTransfer transfer = new FinalTransfer(bookingId, new BigDecimal("1600000"), "SEPAY-T3", LocalDateTime.now(), null);
        PaymentResponse first = finalPaymentService.recordTransfer(transfer);
        assertThat(first.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(status()).isEqualTo("COMPLETED");
        assertThat(finalPaymentService.recordTransfer(transfer).getId()).isEqualTo(first.getId());
        assertThat(refunds()).isEmpty();
    }

    @Test
    @DisplayName("Nợ 1.600.000, chuyển 1.000.000 rồi 600.000: lần đầu giảm nợ còn 600.000, lần sau hoàn thành đơn")
    void transfersInParts() {
        handedOver();
        finalPaymentService.recordTransfer(new FinalTransfer(bookingId, new BigDecimal("1000000"), "SEPAY-T4", LocalDateTime.now(), null));
        assertThat(status()).isEqualTo("PENDING_PAYMENT_OR_CLAIM");
        assertThat(finalPaymentService.getInfo(bookingId).getRemaining()).isEqualByComparingTo("600000");
        finalPaymentService.recordTransfer(new FinalTransfer(bookingId, new BigDecimal("600000"), "SEPAY-T5", LocalDateTime.now(), null));
        assertThat(status()).isEqualTo("COMPLETED");
        assertThat(refunds()).isEmpty();
    }

    @Test
    @DisplayName("Nợ 1.600.000, chuyển 1.700.000: tự xác nhận, đơn hoàn thành và có phiếu trả lại 100.000, chỉ một phiếu")
    void overpaid() {
        handedOver();
        finalPaymentService.recordTransfer(new FinalTransfer(bookingId, new BigDecimal("1700000"), "SEPAY-T2", LocalDateTime.now(), null));

        assertThat(status()).isEqualTo("COMPLETED");
        assertThat(refunds()).singleElement().satisfies(p -> {
            assertThat(p.getAmount()).isEqualByComparingTo("100000");
            assertThat(p.getRefundReason()).isEqualTo(RefundReason.OVERPAID);
            assertThat(p.getStatus()).isEqualTo(PaymentStatus.PENDING);
        });
        refundService.settleOverpaid(bookingId, new BigDecimal("100000"), staff);
        assertThat(refunds()).hasSize(1);
    }

    @Test
    @DisplayName("Giá chốt lại thấp hơn cọc: trả lại phần cọc dư; cọc bằng khoản bảo lưu thì trả lại thành khoản bảo lưu, không lặp")
    void depositMoreThanDue() {
        handedOver();
        jdbc.update("UPDATE bookings SET final_amount = 300000 WHERE id = ?", bookingId);
        entityManager.clear();
        finalPaymentService.tryComplete(bookingId, staff);
        assertThat(refunds()).singleElement().satisfies(p -> assertThat(p.getAmount()).isEqualByComparingTo("100000"));

        jdbc.update("DELETE FROM payments WHERE booking_id = ? AND payment_type = 'REFUND'", bookingId);
        jdbc.update("UPDATE payments SET transaction_code = 'CREDIT-1' WHERE booking_id = ?", bookingId);
        entityManager.clear();
        refundService.settleOverpaid(bookingId, new BigDecimal("100000"), staff);
        sync();
        refundService.settleOverpaid(bookingId, new BigDecimal("100000"), staff);
        assertThat(refunds()).isEmpty();
        assertThat(jdbc.queryForObject("SELECT sum(amount) FROM deposit_credits WHERE source_booking_id = ?", BigDecimal.class, bookingId))
                .isEqualByComparingTo("100000");
    }

    @Test
    @DisplayName("Duyệt đền → phiếu chi chờ; chuyển xong thì trừ thực thu, tính riêng với tiền hoàn và không ăn vào hạn mức hoàn")
    void claimPayout() {
        handedOver();
        Integer claimId = jdbc.queryForObject("""
                INSERT INTO claims (booking_id, description, status, reported_by, agreed_amount, handling_note, created_at)
                VALUES (?, 'Vỡ gương', 'PENDING_APPROVAL', ?, 300000, 'Có ảnh', now()) RETURNING id""", Integer.class, bookingId, owner);
        LocalDate today = LocalDate.now();
        RevenueSummary before = paymentStatisticsService.summarizeRevenue(today.minusDays(1), today.plusDays(1));

        assertThat(claimManagementService.approve(claimId, null, staff).payoutStatus()).isNotNull();
        PaymentResponse payout = refunds().get(0);
        assertThat(payout.getClaimId()).isEqualTo(claimId);
        assertThat(payout.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(paymentLookupService.getCollection(bookingId).netCollected()).isEqualByComparingTo("400000");

        paymentManagementService.confirmPayment(payout.getId(), new ConfirmPaymentRequest(), staff);
        sync();
        assertThat(claimManagementService.getById(claimId).payoutStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(paymentLookupService.getCollection(bookingId)).satisfies(c -> {
            assertThat(c.refunded()).isEqualByComparingTo("0");
            assertThat(c.compensated()).isEqualByComparingTo("300000");
            assertThat(c.netCollected()).isEqualByComparingTo("100000");
        });
        RevenueSummary after = paymentStatisticsService.summarizeRevenue(today.minusDays(1), today.plusDays(1));
        assertThat(after.compensated().subtract(before.compensated())).isEqualByComparingTo("300000");
        assertThat(after.refunded()).isEqualByComparingTo(before.refunded());
        assertThat(before.net().subtract(after.net())).isEqualByComparingTo("300000");
        assertThat(refundService.refundable(bookingId)).isEqualByComparingTo("400000");
    }

    @Test
    @DisplayName("Xem trước hủy: khớp số thực hoàn khi hủy theo từng nguyên nhân; sát giờ thì khách yêu cầu là mất cọc")
    void cancelPreview() {
        CancelPreviewResponse early = refundService.previewCancel(bookingId);
        assertThat(early.cancellable()).isTrue();
        assertThat(option(early, CancelCause.CUSTOMER_REQUEST).refund()).isEqualByComparingTo("400000");
        assertThat(option(early, CancelCause.COMPANY).refund()).isEqualByComparingTo("400000");
        assertThat(option(early, CancelCause.CUSTOMER_FAULT).kept()).isEqualByComparingTo("200000");

        jdbc.update("UPDATE bookings SET desired_start_at = ? WHERE id = ?", LocalDateTime.now().plusHours(6), bookingId);
        entityManager.clear();
        CancelPreviewResponse late = refundService.previewCancel(bookingId);
        assertThat(option(late, CancelCause.CUSTOMER_REQUEST).cancelMode()).isEqualTo(CancelMode.FORFEIT);
        assertThat(option(late, CancelCause.CUSTOMER_REQUEST).refund()).isEqualByComparingTo("0");
        assertThat(option(late, CancelCause.COMPANY).refund()).isEqualByComparingTo("400000");

        cancel(CancelCause.CUSTOMER_REQUEST);
        assertThat(refunds()).isEmpty();
        assertThat(refundService.previewCancel(bookingId).cancellable()).isFalse();
    }

    private static CancelPreviewResponse.Option option(CancelPreviewResponse preview, CancelCause cause) {
        return preview.options().stream().filter(o -> o.cause() == cause).findFirst().orElseThrow();
    }
}
