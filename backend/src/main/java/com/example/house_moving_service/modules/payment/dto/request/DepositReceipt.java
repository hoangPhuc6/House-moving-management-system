package com.example.house_moving_service.modules.payment.dto.request;

import com.example.house_moving_service.modules.payment.enums.PaymentMethod;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Một khoản cọc đã nhận, đưa vào DepositConfirmationService (webhook SePay hoặc Admin ghi thu tay).
 *
 * @param transactionCode id giao dịch ("SEPAY-&lt;id&gt;") hoặc mã Admin nhập; trùng mã đã có thì không ghi lại
 * @param paidAt          lúc tiền vào (transactionDate của SePay); null = bây giờ
 * @param confirmedBy     id người dùng Admin; null = SePay tự xác nhận
 * @param strict          true (Admin ghi tay): đơn không nhận cọc được thì báo lỗi; false (webhook): lưu PENDING
 *                        để Admin quyết định, vì tiền đã vào tài khoản
 */
public record DepositReceipt(
        Integer bookingId,
        BigDecimal amount,
        PaymentMethod method,
        String transactionCode,
        LocalDateTime paidAt,
        Long confirmedBy,
        String note,
        boolean strict
) {
}
