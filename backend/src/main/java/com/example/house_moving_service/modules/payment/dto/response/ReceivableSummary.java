package com.example.house_moving_service.modules.payment.dto.response;

import lombok.Builder;

import java.math.BigDecimal;

/**
 * Công nợ hiện tại (cùng công thức P-09): số đơn còn nợ, tổng còn phải thu, số đơn khách chưa xác nhận quyết toán
 * (chưa mở thanh toán cuối) trong số đó.
 */
@Builder
public record ReceivableSummary(
        long bookingCount,
        BigDecimal totalOutstanding,
        long awaitingHandoverConfirm
) {
}
