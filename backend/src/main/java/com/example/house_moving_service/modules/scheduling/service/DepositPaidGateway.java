package com.example.house_moving_service.modules.scheduling.service;

import java.math.BigDecimal;

/**
 * Điểm mở rộng để phần quyết toán đọc số cọc đã thu mà không phụ thuộc module payment (payment đã phụ thuộc
 * scheduling): payment cài đặt.
 */
public interface DepositPaidGateway {

    /** Tổng cọc đã thu (phiếu SUCCESS) của đơn; chưa thu thì 0. */
    BigDecimal findDepositPaid(Integer bookingId);
}
