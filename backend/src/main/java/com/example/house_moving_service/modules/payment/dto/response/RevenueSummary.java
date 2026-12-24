package com.example.house_moving_service.modules.payment.dto.response;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Doanh thu theo phiếu SUCCESS, tính theo ngày xác nhận (confirmed_at, chưa có thì created_at): collected = cọc + thanh
 * toán cuối, net = collected − refunded. daily có đủ mọi ngày trong khoảng (0 khi không có phiếu).
 */
@Builder
public record RevenueSummary(
        BigDecimal depositCollected,
        BigDecimal finalCollected,
        BigDecimal collected,
        BigDecimal refunded,
        BigDecimal compensated,
        BigDecimal net,
        List<Daily> daily
) {

    @Builder
    public record Daily(LocalDate date, BigDecimal collected, BigDecimal refunded, BigDecimal net) {
    }
}
