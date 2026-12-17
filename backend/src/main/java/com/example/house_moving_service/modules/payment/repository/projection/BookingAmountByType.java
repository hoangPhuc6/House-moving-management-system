package com.example.house_moving_service.modules.payment.repository.projection;

import com.example.house_moving_service.modules.payment.enums.PaymentType;

import java.math.BigDecimal;

/** Tổng tiền phiếu của một đơn theo loại ({@code PaymentRepository#sumByBookingAndType}). */
public interface BookingAmountByType {

    Integer getBookingId();

    PaymentType getPaymentType();

    BigDecimal getTotal();
}
