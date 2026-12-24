package com.example.house_moving_service.modules.payment.util;

import com.example.house_moving_service.modules.booking.enums.CancelMode;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Số tiền hoàn cọc khi hủy đơn theo bookings.cancel_mode (P-08). Hàm thuần, làm tròn tới đồng.
 * <pre>
 * REFUND_FULL    → hoàn toàn bộ cọc
 * REFUND_PARTIAL → giữ lại customer_fault_forfeit_percent % cọc, hoàn phần còn lại
 * FORFEIT        → mất cọc, không hoàn
 * HOLD           → bảo lưu cho đơn sau, không hoàn
 * null           → đơn hủy lúc chưa cọc, không hoàn
 * </pre>
 */
public final class DepositRefundPolicy {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private DepositRefundPolicy() {
    }

    /** Phần cọc công ty giữ lại; làm tròn tới đồng (HALF_UP), không vượt quá cọc. */
    public static BigDecimal forfeited(CancelMode mode, BigDecimal depositPaid, BigDecimal forfeitPercent) {
        BigDecimal deposit = positiveOrZero(depositPaid);
        if (mode == null || deposit.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return switch (mode) {
            // HOLD: công ty không giữ luôn mà ghi thành khoản bảo lưu, cũng không hoàn tiền (xem refund)
            case REFUND_FULL, HOLD -> BigDecimal.ZERO;
            case FORFEIT -> deposit;
            case REFUND_PARTIAL -> {
                BigDecimal percent = positiveOrZero(forfeitPercent).min(HUNDRED);
                yield deposit.multiply(percent).divide(HUNDRED, 0, RoundingMode.HALF_UP).min(deposit);
            }
        };
    }

    /** Số tiền hoàn cho khách = cọc − phần giữ lại. */
    public static BigDecimal refund(CancelMode mode, BigDecimal depositPaid, BigDecimal forfeitPercent) {
        BigDecimal deposit = positiveOrZero(depositPaid);
        if (mode == null || mode == CancelMode.HOLD) {
            return BigDecimal.ZERO;
        }
        return deposit.subtract(forfeited(mode, deposit, forfeitPercent));
    }

    private static BigDecimal positiveOrZero(BigDecimal value) {
        return value != null && value.signum() > 0 ? value : BigDecimal.ZERO;
    }
}
