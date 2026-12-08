package com.example.house_moving_service.modules.voucher.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Hai khách cùng lúc đặt đơn với voucher chỉ còn 1 lượt: lockForBooking khóa dòng voucher nên lượt sau chờ lượt trước
 * commit rồi mới đếm, đúng một đơn giữ được voucher. Cần transaction thật (không @Transactional) để hai thread đua
 * nhau; dữ liệu tự tạo và tự xóa sau test. Phần ghi đơn làm bằng SQL, đứng thay cho bước lưu đơn của luồng đặt đơn.
 */
@SpringBootTest
class VoucherBookingConcurrencyIntegrationTest {

    private static final String CODE = "VC-RACE";

    @Autowired private VoucherService voucherService;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbc;

    private Integer voucherId;
    private Long customerUserId;
    private Integer customerId;

    @BeforeEach
    void setUp() {
        customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Integer.class, customerUserId);
        voucherId = jdbc.queryForObject("""
                INSERT INTO vouchers (code, name, discount_type, discount_value, starts_at, ends_at,
                                      usage_limit_total, usage_limit_per_customer, created_at)
                VALUES (?, 'Voucher đua lượt cuối', 'FIXED_AMOUNT', 50000, now() - interval '1 day',
                        now() + interval '30 day', 1, 5, now())
                RETURNING id""", Integer.class, CODE);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM bookings WHERE voucher_id = ?", voucherId);
        jdbc.update("DELETE FROM vouchers WHERE id = ?", voucherId);
    }

    @Test
    @DisplayName("2 thread cùng giữ voucher còn 1 lượt → đúng 1 đơn giữ được, lượt kia ERR_VOUCHER_LIMIT_REACHED")
    void raceOnLastUsage() throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<Object>> results = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            String bookingCode = "BK-VC-RACE-" + i;
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                try {
                    return transactionTemplate.execute(status -> {
                        Integer id = voucherService.lockForBooking(CODE, ServiceMode.FULL_PACKAGE, customerUserId).getId();
                        // Giữ khóa một lúc để thread kia chắc chắn phải chờ
                        sleep();
                        jdbc.update("""
                                INSERT INTO bookings (booking_code, customer_id, service_mode, status, desired_start_at,
                                                      voucher_id, created_at)
                                VALUES (?, ?, 'FULL_PACKAGE', 'NEW_PENDING_SURVEY', now() + interval '10 day', ?, now())""",
                                bookingCode, customerId, id);
                        return (Object) bookingCode;
                    });
                } catch (RuntimeException ex) {
                    return ex;
                }
            }));
        }
        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        go.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();

        List<Object> outcomes = new ArrayList<>();
        for (Future<Object> result : results) {
            outcomes.add(result.get());
        }
        List<Object> failures = outcomes.stream().filter(RuntimeException.class::isInstance).toList();
        assertThat(failures).as("đúng 1 lượt bị từ chối: %s", outcomes).hasSize(1);
        assertThat(failures.getFirst()).isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(ErrorCode.ERR_VOUCHER_LIMIT_REACHED);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bookings WHERE voucher_id = ?", Integer.class, voucherId))
                .isEqualTo(1);
    }

    private static void sleep() {
        try {
            Thread.sleep(300);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
