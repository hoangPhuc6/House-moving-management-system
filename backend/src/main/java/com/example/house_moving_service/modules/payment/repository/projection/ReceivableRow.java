package com.example.house_moving_service.modules.payment.repository.projection;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Một dòng của truy vấn đơn còn nợ ({@code PaymentRepository#findReceivables}). */
public interface ReceivableRow {

    Integer getBookingId();

    String getBookingCode();

    String getContactName();

    String getContactPhone();

    BigDecimal getFinalAmount();

    BigDecimal getWaitFee();

    BigDecimal getDepositPaid();

    BigDecimal getFinalPaid();

    LocalDateTime getHandoverConfirmedAt();
}
