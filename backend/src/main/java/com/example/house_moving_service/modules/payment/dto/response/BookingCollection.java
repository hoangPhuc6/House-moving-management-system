package com.example.house_moving_service.modules.payment.dto.response;

import java.math.BigDecimal;

/**
 * Tiền đã thu của một đơn, chỉ tính phiếu SUCCESS: cọc, thanh toán cuối, đã hoàn cho khách. Đơn chưa có phiếu nào thì
 * mọi số bằng 0. Dùng cho module khác qua {@code PaymentLookupService} (M11 khiếu nại: trần đền bù, hoàn tiền).
 */
public record BookingCollection(
        Integer bookingId,
        BigDecimal depositPaid,
        BigDecimal finalPaid,
        BigDecimal refunded,
        // Bồi thường khiếu nại đã chuyển, tính riêng với tiền hoàn
        BigDecimal compensated
) {

    public static BookingCollection empty(Integer bookingId) {
        return new BookingCollection(bookingId, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    /** Tổng khách đã trả: cọc + thanh toán cuối. */
    public BigDecimal totalPaid() {
        return depositPaid.add(finalPaid);
    }

    /** Công ty thực giữ: đã trả − đã hoàn. */
    public BigDecimal netCollected() {
        return totalPaid().subtract(refunded).subtract(compensated);
    }
}
