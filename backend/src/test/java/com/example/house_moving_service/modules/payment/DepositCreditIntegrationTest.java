package com.example.house_moving_service.modules.payment;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.request.CancelBookingRequest;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.booking.service.BookingService;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.payment.dto.request.DepositReceipt;
import com.example.house_moving_service.modules.payment.dto.response.ApplyDepositCreditResponse;
import com.example.house_moving_service.modules.payment.dto.response.DepositCreditResponse;
import com.example.house_moving_service.modules.payment.dto.response.DepositInfoResponse;
import com.example.house_moving_service.modules.payment.enums.PaymentMethod;
import com.example.house_moving_service.modules.payment.service.DepositConfirmationService;
import com.example.house_moving_service.modules.payment.service.DepositCreditService;
import com.example.house_moving_service.modules.payment.service.PaymentService;
import com.example.house_moving_service.modules.payment.service.PaymentStatisticsService;
import com.example.house_moving_service.modules.quotation.dto.request.CreateQuoteRequest;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.service.QuoteService;
import com.example.house_moving_service.modules.survey.SurveyDbFixture;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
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

/** Cọc trên PostgreSQL thật: bảo lưu cả vòng đời (hủy sát giờ → dùng cho đơn sau → hủy đơn sau), và chuyển thiếu nhiều lần. */
@SpringBootTest
@Transactional
class DepositCreditIntegrationTest {

    @Autowired private BookingService bookingService;
    @Autowired private BookingWorkflowService bookingWorkflowService;
    @Autowired private QuoteService quoteService;
    @Autowired private DepositConfirmationService depositConfirmationService;
    @Autowired private DepositCreditService depositCreditService;
    @Autowired private PaymentService paymentService;
    @Autowired private PaymentStatisticsService paymentStatisticsService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingRouteRepository bookingRouteRepository;
    @Autowired private BookingSurveyRepository bookingSurveyRepository;
    @Autowired private SurveyItemRepository surveyItemRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    private SurveyDbFixture fixture;
    private Long owner;
    private int seq;

    @BeforeEach
    void setUp() {
        fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository, bookingSurveyRepository);
        owner = fixture.userId(SurveyDbFixture.CUSTOMER_EMAIL);
    }

    private record Quoted(Integer bookingId, BigDecimal deposit, BigDecimal total) {
    }

    private Quoted quotedBooking() {
        Booking booking = fixture.booking("BK-HOLD-0" + ++seq, LocalDateTime.of(2030, 3, 1, 8, 0));
        jdbc.update("""
                UPDATE booking_routes SET estimated_distance_km = 14.30, depot_to_pickup_km = 6.20,
                       depot_to_dropoff_km = 12.60 WHERE booking_id = ?""", booking.getId());
        BookingSurvey survey = fixture.survey(booking, SurveyMethod.PHOTO, SurveyStatus.ASSIGNED, null, null, SurveyDbFixture.HUNG);
        surveyItemRepository.saveAndFlush(SurveyItem.builder().survey(survey).itemName("Tủ lạnh").quantity(1).build());
        entityManager.clear();
        Integer vehicleTypeId = jdbc.queryForObject("SELECT id FROM vehicle_types WHERE capacity_tons = 2.00", Integer.class);
        QuotationResponse quote = quoteService.createQuote(booking.getId(), CreateQuoteRequest.builder()
                .vehicles(List.of(new CreateQuoteRequest.VehicleLine(vehicleTypeId, 1)))
                .workers(3).estimatedHours(new BigDecimal("5")).floorsFrom(0).floorsTo(5).build(), fixture.userId(SurveyDbFixture.HUNG));
        sync();
        return new Quoted(booking.getId(), quote.getDepositRequired(), quote.getFinalAmount());
    }

    private void sync() {
        entityManager.flush();
        entityManager.clear();
    }

    private void transfer(Integer bookingId, BigDecimal amount) {
        depositConfirmationService.confirmDeposit(new DepositReceipt(bookingId, amount,
                PaymentMethod.BANK_TRANSFER, "TX-" + bookingId + "-" + amount, null, null, null, true));
        sync();
    }

    private void nearDeparture(Integer bookingId) {
        jdbc.update("UPDATE bookings SET desired_start_at = ? WHERE id = ?", LocalDateTime.now().plusHours(6), bookingId);
        entityManager.clear();
    }

    private void cancel(Integer bookingId, Boolean hold) {
        bookingService.cancelBooking(bookingId, CancelBookingRequest.builder().reason("Bận đột xuất").holdDeposit(hold).build(), owner);
        sync();
    }

    private String col(String column, Integer bookingId) {
        return jdbc.queryForObject("SELECT " + column + " FROM bookings WHERE id = ?", String.class, bookingId);
    }

    private BigDecimal payments(Integer bookingId, String type) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(amount), 0) FROM payments WHERE booking_id = ? AND payment_type = ? AND status <> 'CANCELLED'",
                BigDecimal.class, bookingId, type);
    }

    /** Đơn đã cọc, hủy sát giờ, chọn bảo lưu. */
    private Quoted heldBooking() {
        Quoted first = quotedBooking();
        transfer(first.bookingId(), first.deposit());
        nearDeparture(first.bookingId());
        cancel(first.bookingId(), true);
        return first;
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(expected);
    }

    @Test
    @DisplayName("Hủy sát giờ chọn bảo lưu → có khoản 3 tháng, không có phiếu hoàn; không chọn thì vẫn mất cọc")
    void holdInsteadOfForfeit() {
        Quoted first = heldBooking();

        assertThat(col("cancel_mode", first.bookingId())).isEqualTo("HOLD");
        assertThat(payments(first.bookingId(), "REFUND")).isZero();
        List<DepositCreditResponse> credits = depositCreditService.findUsable(owner);
        assertThat(credits).hasSize(1);
        assertThat(credits.get(0).amount()).isEqualByComparingTo(first.deposit());
        assertThat(credits.get(0).expiresAt().toLocalDate()).isEqualTo(LocalDate.now().plusMonths(3));

        Quoted second = quotedBooking();
        transfer(second.bookingId(), second.deposit());
        nearDeparture(second.bookingId());
        cancel(second.bookingId(), null);
        assertThat(col("cancel_mode", second.bookingId())).isEqualTo("FORFEIT");
        assertThat(depositCreditService.findUsable(owner)).hasSize(1);
    }

    @Test
    @DisplayName("Hủy sớm mà gửi cờ bảo lưu thì vẫn được hoàn đủ cọc")
    void earlyCancelStillRefunds() {
        Quoted first = quotedBooking();
        transfer(first.bookingId(), first.deposit());
        cancel(first.bookingId(), true);
        assertThat(col("cancel_mode", first.bookingId())).isEqualTo("REFUND_FULL");
        assertThat(payments(first.bookingId(), "REFUND")).isEqualByComparingTo(first.deposit());
        assertThat(depositCreditService.findUsable(owner)).isEmpty();
    }

    @Test
    @DisplayName("Khoản bảo lưu đủ cọc → đơn sau chốt luôn, tính là đã cọc, doanh thu không đếm hai lần, không dùng lại được")
    void applyCoversDeposit() {
        Quoted first = heldBooking();
        BigDecimal revenue = paymentStatisticsService.summarizeRevenue(LocalDate.now().minusDays(1), LocalDate.now().plusDays(1)).collected();
        Quoted second = quotedBooking();

        ApplyDepositCreditResponse result = depositCreditService.apply(second.bookingId(), owner);
        sync();

        assertThat(result.confirmed()).isTrue();
        assertThat(col("status", second.bookingId())).isEqualTo("QUOTED_PENDING_SCHEDULE");
        assertThat(payments(second.bookingId(), "DEPOSIT")).isEqualByComparingTo(first.deposit());
        assertThat(depositCreditService.findUsable(owner)).isEmpty();
        assertThat(paymentStatisticsService.summarizeRevenue(LocalDate.now().minusDays(1), LocalDate.now().plusDays(1)).collected())
                .isEqualByComparingTo(revenue);
        assertError(() -> depositCreditService.apply(second.bookingId(), owner), ErrorCode.ERR_DEPOSIT_NOT_AVAILABLE);
    }

    @Test
    @DisplayName("Khoản bảo lưu chưa đủ → QR chỉ còn phần thiếu; bỏ dùng thì về đủ; chuyển phần thiếu thì chốt đơn")
    void applyPartially() {
        heldBooking();
        jdbc.update("UPDATE deposit_credits SET amount = 100000");
        entityManager.clear();
        Quoted second = quotedBooking();
        BigDecimal missing = second.deposit().subtract(new BigDecimal("100000"));

        ApplyDepositCreditResponse result = depositCreditService.apply(second.bookingId(), owner);
        sync();
        assertThat(result.confirmed()).isFalse();
        assertThat(result.remaining()).isEqualByComparingTo(missing);
        assertThat(paymentService.getDepositInfo(second.bookingId(), owner).getDepositAmount()).isEqualByComparingTo(missing);

        depositCreditService.release(second.bookingId(), owner);
        sync();
        assertThat(paymentService.getDepositInfo(second.bookingId(), owner).getDepositAmount()).isEqualByComparingTo(second.deposit());
        assertError(() -> transfer(second.bookingId(), missing), ErrorCode.ERR_DEPOSIT_NOT_ACCEPTABLE);

        depositCreditService.apply(second.bookingId(), owner);
        sync();
        transfer(second.bookingId(), missing);
        assertThat(col("status", second.bookingId())).isEqualTo("QUOTED_PENDING_SCHEDULE");
        assertThat(payments(second.bookingId(), "DEPOSIT")).isEqualByComparingTo(second.deposit());
        assertThat(depositCreditService.findUsable(owner)).isEmpty();
    }

    private void sepay(Integer bookingId, BigDecimal amount) {
        depositConfirmationService.confirmDeposit(new DepositReceipt(bookingId, amount,
                PaymentMethod.BANK_TRANSFER, "SEPAY-T" + bookingId + "-" + ++seq, null, null, null, false));
        sync();
    }

    @Test
    @DisplayName("Chuyển cọc thiếu → QR còn đúng phần thiếu; chuyển nốt → đơn chốt, tổng cọc bằng cả hai lần")
    void partialTransfersAddUp() {
        Quoted order = quotedBooking();
        BigDecimal rest = new BigDecimal("50000");
        BigDecimal part = order.deposit().subtract(rest);

        sepay(order.bookingId(), part);
        assertThat(col("status", order.bookingId())).isEqualTo("SURVEYED_PENDING_CONFIRM");
        DepositInfoResponse info = paymentService.getDepositInfo(order.bookingId(), owner);
        assertThat(info.getDepositAmount()).isEqualByComparingTo(rest);
        assertThat(info.getReceivedAmount()).isEqualByComparingTo(part);
        assertError(() -> depositCreditService.confirmReceived(order.bookingId(), owner), ErrorCode.ERR_DEPOSIT_NOT_ACCEPTABLE);

        sepay(order.bookingId(), rest);
        assertThat(col("status", order.bookingId())).isEqualTo("QUOTED_PENDING_SCHEDULE");
        assertThat(jdbc.queryForObject("SELECT SUM(amount) FROM payments WHERE booking_id = ? AND payment_type = 'DEPOSIT' AND status = 'SUCCESS'",
                BigDecimal.class, order.bookingId())).isEqualByComparingTo(order.deposit());
    }

    @Test
    @DisplayName("Báo giá mới cọc thấp hơn số đã chuyển → không cần QR, khách bấm đồng ý là chốt")
    void receivedMoneyCoversNewQuote() {
        Quoted order = quotedBooking();
        sepay(order.bookingId(), order.deposit().subtract(BigDecimal.ONE));
        jdbc.update("UPDATE quotations SET deposit_required = deposit_required - 1000 WHERE booking_id = ?", order.bookingId());
        entityManager.clear();

        assertThat(paymentService.getDepositInfo(order.bookingId(), owner).getDepositAmount()).isZero();
        depositCreditService.confirmReceived(order.bookingId(), owner);
        sync();
        assertThat(col("status", order.bookingId())).isEqualTo("QUOTED_PENDING_SCHEDULE");
    }

    @Test
    @DisplayName("Chuyển thiếu rồi báo giá hết hạn → tự lập một phiếu hoàn đủ số đã chuyển")
    void expiredReturnsPartialDeposit() {
        Quoted order = quotedBooking();
        sepay(order.bookingId(), new BigDecimal("30000"));
        sepay(order.bookingId(), new BigDecimal("20000"));

        bookingWorkflowService.expire(order.bookingId(), "Quá hạn");
        sync();

        assertThat(col("status", order.bookingId())).isEqualTo("EXPIRED");
        assertThat(payments(order.bookingId(), "DEPOSIT")).isZero();
        assertThat(payments(order.bookingId(), "REFUND")).isEqualByComparingTo("50000");
    }

    @Test
    @DisplayName("Đơn cọc bằng khoản bảo lưu: hủy sớm thì trả lại khoản bảo lưu chứ không hoàn tiền mặt; hủy sát giờ không bảo lưu lần hai")
    void cancelBookingPaidByCredit() {
        Quoted first = heldBooking();
        Quoted second = quotedBooking();
        depositCreditService.apply(second.bookingId(), owner);
        sync();
        cancel(second.bookingId(), null);
        assertThat(payments(second.bookingId(), "REFUND")).isZero();
        assertThat(depositCreditService.findUsable(owner)).singleElement()
                .satisfies(c -> assertThat(c.amount()).isEqualByComparingTo(first.deposit()));

        Quoted third = quotedBooking();
        depositCreditService.apply(third.bookingId(), owner);
        sync();
        nearDeparture(third.bookingId());
        assertError(() -> cancel(third.bookingId(), true), ErrorCode.ERR_DEPOSIT_HOLD_NOT_ALLOWED);
    }

    @Test
    @DisplayName("Khoản hết hạn không dùng được; khách khác không dùng được cho đơn không phải của mình")
    void expiredAndOwnership() {
        heldBooking();
        Quoted second = quotedBooking();
        assertError(() -> depositCreditService.apply(second.bookingId(), fixture.userId(SurveyDbFixture.HUNG)), ErrorCode.ERR_BOOKING_FORBIDDEN);
        jdbc.update("UPDATE deposit_credits SET expires_at = now() - interval '1 day'");
        entityManager.clear();
        assertThat(depositCreditService.findUsable(owner)).isEmpty();
        assertError(() -> depositCreditService.apply(second.bookingId(), owner), ErrorCode.ERR_DEPOSIT_CREDIT_NOT_AVAILABLE);
    }
}
