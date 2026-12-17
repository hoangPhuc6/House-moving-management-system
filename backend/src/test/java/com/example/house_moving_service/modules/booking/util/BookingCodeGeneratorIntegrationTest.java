package com.example.house_moving_service.modules.booking.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Cấp mã đơn trên PostgreSQL thật: khóa tư vấn chạy được, đọc số lớn nhất theo số, bỏ qua mã cũ khác dạng. */
@SpringBootTest
class BookingCodeGeneratorIntegrationTest {

    @Autowired
    private BookingCodeGenerator generator;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;

    private void insertBooking(String code) {
        Integer customerId = jdbc.queryForObject("SELECT MIN(id) FROM customers", Integer.class);
        jdbc.update("""
                INSERT INTO bookings (booking_code, customer_id, service_mode, status, desired_start_at, created_at)
                VALUES (?, ?, 'FULL_PACKAGE', 'NEW_PENDING_SURVEY', now() + interval '3 day', now())""",
                code, customerId);
    }

    @Test
    @Transactional
    @DisplayName("Có 0009, 0010, 10000 (so theo số), mã cũ BKG..., mã năm trước → số kế tiếp là 10001 của năm nay")
    void nextCodeOnRealDb() {
        int year = LocalDate.now(clock).getYear();
        insertBooking(BookingCodeGenerator.format(year, 9));
        insertBooking(BookingCodeGenerator.format(year, 10));
        insertBooking(BookingCodeGenerator.format(year, 10000));
        insertBooking("BKG261018ABCD");
        insertBooking(BookingCodeGenerator.format(year - 1, 50000));
        insertBooking(BookingCodeGenerator.yearPrefix(year) + "TEST");

        assertThat(generator.generateUniqueBookingCode()).isEqualTo(BookingCodeGenerator.format(year, 10001));
    }

    @Test
    @DisplayName("Gọi ngoài transaction → báo lỗi (khóa chỉ có tác dụng trong transaction đặt đơn)")
    void requiresTransaction() {
        assertThatThrownBy(() -> generator.generateUniqueBookingCode())
                .isInstanceOf(IllegalTransactionStateException.class);
    }
}
