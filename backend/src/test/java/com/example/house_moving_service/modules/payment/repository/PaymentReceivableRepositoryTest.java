package com.example.house_moving_service.modules.payment.repository;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.repository.projection.BookingAmountByType;
import com.example.house_moving_service.modules.payment.repository.projection.ReceivableRow;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Truy vấn công nợ (P-09) trên PostgreSQL thật: đơn, chuyến (phí chờ, lúc xác nhận quyết toán) và phiếu chèn trong
 * transaction, rollback sau mỗi test. Mã đơn có tiền tố riêng để lọc khỏi dữ liệu seed.
 */
@SpringBootTest
@Transactional
class PaymentReceivableRepositoryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 3, 1, 9, 0);
    private static final String KEYWORD = "%bk-p09-%";

    @Autowired private PaymentRepository paymentRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entityManager;

    private Long customerId;

    @BeforeEach
    void setUp() {
        Long customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
    }

    @Test
    @DisplayName("Chỉ lấy đơn chờ thanh toán có giá chốt mà còn nợ; tính phí chờ, trừ cọc và FINAL SUCCESS")
    void findReceivables_filtersAndComputes() {
        // Nợ: 10tr + phí chờ 200k − cọc 3tr − FINAL 2tr = 5,2tr; phiếu PENDING / FAILED không tính
        Integer owing = booking("BK-P09-OWING", BookingStatus.PENDING_PAYMENT_OR_CLAIM, "10000000");
        schedule(owing, "200000", NOW.minusDays(2));
        payment(owing, PaymentType.DEPOSIT, PaymentStatus.SUCCESS, "3000000");
        payment(owing, PaymentType.FINAL, PaymentStatus.SUCCESS, "2000000");
        payment(owing, PaymentType.FINAL, PaymentStatus.PENDING, "5200000");
        payment(owing, PaymentType.FINAL, PaymentStatus.FAILED, "1000000");

        // Chưa xác nhận quyết toán, chưa có chuyến: vẫn nợ, xếp cuối
        Integer notConfirmed = booking("BK-P09-NOCONF", BookingStatus.PENDING_PAYMENT_OR_CLAIM, "4000000");
        payment(notConfirmed, PaymentType.DEPOSIT, PaymentStatus.SUCCESS, "1000000");

        // Xác nhận sớm hơn → lên trước
        Integer older = booking("BK-P09-OLDER", BookingStatus.PENDING_PAYMENT_OR_CLAIM, "1000000");
        schedule(older, "0", NOW.minusDays(5));

        // Không nợ: đã thu đủ, khác trạng thái, chưa có giá chốt
        Integer paid = booking("BK-P09-PAID", BookingStatus.PENDING_PAYMENT_OR_CLAIM, "5000000");
        schedule(paid, "0", NOW.minusDays(3));
        payment(paid, PaymentType.DEPOSIT, PaymentStatus.SUCCESS, "1000000");
        payment(paid, PaymentType.FINAL, PaymentStatus.SUCCESS, "4000000");
        booking("BK-P09-DONE", BookingStatus.COMPLETED, "5000000");
        booking("BK-P09-NOPRICE", BookingStatus.PENDING_PAYMENT_OR_CLAIM, null);
        entityManager.flush();

        Page<ReceivableRow> page = paymentRepository.findReceivables(BookingStatus.PENDING_PAYMENT_OR_CLAIM, KEYWORD,
                PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).extracting(ReceivableRow::getBookingId)
                .containsExactly(older, owing, notConfirmed);
        ReceivableRow row = page.getContent().get(1);
        assertThat(row.getFinalAmount()).isEqualByComparingTo("10000000");
        assertThat(row.getWaitFee()).isEqualByComparingTo("200000");
        assertThat(row.getDepositPaid()).isEqualByComparingTo("3000000");
        assertThat(row.getFinalPaid()).isEqualByComparingTo("2000000");
        assertThat(row.getHandoverConfirmedAt()).isEqualTo(NOW.minusDays(2));
        ReceivableRow last = page.getContent().get(2);
        assertThat(last.getWaitFee()).isEqualByComparingTo("0");
        assertThat(last.getFinalPaid()).isEqualByComparingTo("0");
        assertThat(last.getHandoverConfirmedAt()).isNull();
    }

    @Test
    @DisplayName("Lọc theo từ khóa và phân trang đếm đúng")
    void findReceivables_keywordAndPaging() {
        booking("BK-P09-A", BookingStatus.PENDING_PAYMENT_OR_CLAIM, "1000000");
        booking("BK-P09-B", BookingStatus.PENDING_PAYMENT_OR_CLAIM, "1000000");
        booking("BK-P09-C", BookingStatus.PENDING_PAYMENT_OR_CLAIM, "1000000");
        entityManager.flush();

        Page<ReceivableRow> first = paymentRepository.findReceivables(BookingStatus.PENDING_PAYMENT_OR_CLAIM, KEYWORD,
                PageRequest.of(0, 2));
        assertThat(first.getTotalElements()).isEqualTo(3);
        assertThat(first.getContent()).hasSize(2);

        Page<ReceivableRow> one = paymentRepository.findReceivables(BookingStatus.PENDING_PAYMENT_OR_CLAIM,
                "%bk-p09-b%", PageRequest.of(0, 10));
        assertThat(one.getContent()).extracting(ReceivableRow::getBookingCode).containsExactly("BK-P09-B");
    }

    @Test
    @DisplayName("Tổng theo đơn và loại phiếu, chỉ phiếu đúng trạng thái")
    void sumByBookingAndType() {
        Integer a = booking("BK-P09-SUM-A", BookingStatus.COMPLETED, "5000000");
        Integer b = booking("BK-P09-SUM-B", BookingStatus.CANCELLED, null);
        Integer none = booking("BK-P09-SUM-N", BookingStatus.CANCELLED, null);
        payment(a, PaymentType.DEPOSIT, PaymentStatus.SUCCESS, "1000000");
        payment(a, PaymentType.FINAL, PaymentStatus.SUCCESS, "1500000");
        payment(a, PaymentType.FINAL, PaymentStatus.SUCCESS, "2500000");
        payment(a, PaymentType.FINAL, PaymentStatus.PENDING, "9000000");
        payment(b, PaymentType.DEPOSIT, PaymentStatus.SUCCESS, "800000");
        payment(b, PaymentType.REFUND, PaymentStatus.SUCCESS, "400000");
        entityManager.flush();

        List<BookingAmountByType> rows = paymentRepository.sumByBookingAndType(List.of(a, b, none),
                PaymentStatus.SUCCESS);

        assertThat(rows).extracting(BookingAmountByType::getBookingId, BookingAmountByType::getPaymentType,
                        r -> r.getTotal().stripTrailingZeros().toPlainString())
                .containsExactlyInAnyOrder(
                        tuple(a, PaymentType.DEPOSIT, "1000000"),
                        tuple(a, PaymentType.FINAL, "4000000"),
                        tuple(b, PaymentType.DEPOSIT, "800000"),
                        tuple(b, PaymentType.REFUND, "400000"));
    }

    private Integer booking(String code, BookingStatus status, String finalAmount) {
        Booking booking = bookingRepository.saveAndFlush(Booking.builder()
                .bookingCode(code)
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(status)
                .desiredStartAt(NOW.minusDays(7))
                .contactName("Chị Lan")
                .contactPhone("0901234567")
                .finalAmount(finalAmount != null ? new BigDecimal(finalAmount) : null)
                .build());
        return booking.getId();
    }

    private void schedule(Integer bookingId, String waitFee, LocalDateTime handoverConfirmedAt) {
        jdbc.update("""
                INSERT INTO moving_schedules (booking_id, scheduled_start_at, scheduled_end_at, wait_fee,
                                              handover_confirmed_at, created_at)
                VALUES (?, ?, ?, ?, ?, now())
                """, bookingId, NOW.minusDays(7), NOW.minusDays(7).plusHours(4), new BigDecimal(waitFee),
                handoverConfirmedAt);
    }

    private void payment(Integer bookingId, PaymentType type, PaymentStatus status, String amount) {
        jdbc.update("""
                INSERT INTO payments (booking_id, payment_method, payment_type, amount, status, created_at)
                VALUES (?, 'CASH', ?, ?, ?, now())
                """, bookingId, type.name(), new BigDecimal(amount), status.name());
    }
}
