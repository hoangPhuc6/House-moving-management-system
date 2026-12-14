package com.example.house_moving_service.modules.payment.util;

import com.example.house_moving_service.modules.booking.enums.CancelMode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class DepositRefundPolicyTest {

    private static final BigDecimal DEPOSIT = BigDecimal.valueOf(400_000);
    private static final BigDecimal PERCENT = BigDecimal.valueOf(30);

    @Test
    @DisplayName("REFUND_FULL hoàn hết, FORFEIT không hoàn, null (chưa cọc) không hoàn")
    void fullAndForfeit() {
        assertThat(DepositRefundPolicy.refund(CancelMode.REFUND_FULL, DEPOSIT, PERCENT)).isEqualByComparingTo(DEPOSIT);
        assertThat(DepositRefundPolicy.forfeited(CancelMode.REFUND_FULL, DEPOSIT, PERCENT)).isZero();

        assertThat(DepositRefundPolicy.refund(CancelMode.FORFEIT, DEPOSIT, PERCENT)).isZero();
        assertThat(DepositRefundPolicy.forfeited(CancelMode.FORFEIT, DEPOSIT, PERCENT)).isEqualByComparingTo(DEPOSIT);

        assertThat(DepositRefundPolicy.refund(null, DEPOSIT, PERCENT)).isZero();
    }

    @Test
    @DisplayName("REFUND_PARTIAL giữ customer_fault_forfeit_percent %, hoàn phần còn lại; làm tròn tới đồng")
    void partial() {
        assertThat(DepositRefundPolicy.forfeited(CancelMode.REFUND_PARTIAL, DEPOSIT, PERCENT))
                .isEqualByComparingTo("120000");
        assertThat(DepositRefundPolicy.refund(CancelMode.REFUND_PARTIAL, DEPOSIT, PERCENT))
                .isEqualByComparingTo("280000");

        // 333.333 × 12,5% = 41.666,625 → giữ 41.667, hoàn 291.666; tổng vẫn bằng cọc
        BigDecimal odd = BigDecimal.valueOf(333_333);
        BigDecimal pct = new BigDecimal("12.5");
        assertThat(DepositRefundPolicy.forfeited(CancelMode.REFUND_PARTIAL, odd, pct)).isEqualByComparingTo("41667");
        assertThat(DepositRefundPolicy.refund(CancelMode.REFUND_PARTIAL, odd, pct)).isEqualByComparingTo("291666");
    }

    @Test
    @DisplayName("REFUND_PARTIAL: phần trăm trống / âm coi như 0, trên 100 coi như 100; không cọc thì 0")
    void partial_edges() {
        assertThat(DepositRefundPolicy.refund(CancelMode.REFUND_PARTIAL, DEPOSIT, null)).isEqualByComparingTo(DEPOSIT);
        assertThat(DepositRefundPolicy.refund(CancelMode.REFUND_PARTIAL, DEPOSIT, BigDecimal.valueOf(-5)))
                .isEqualByComparingTo(DEPOSIT);
        assertThat(DepositRefundPolicy.refund(CancelMode.REFUND_PARTIAL, DEPOSIT, BigDecimal.valueOf(150))).isZero();
        assertThat(DepositRefundPolicy.refund(CancelMode.REFUND_FULL, null, PERCENT)).isZero();
    }
}
