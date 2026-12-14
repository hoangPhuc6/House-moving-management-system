package com.example.house_moving_service.modules.payment.dto.request;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Tiền chuyển khoản vào ở giai đoạn thanh toán cuối (webhook SePay). Được lưu phiếu FINAL PENDING để Admin xác nhận.
 *
 * @param transactionCode "SEPAY-&lt;id&gt;"; trùng mã đã có thì không ghi lại
 * @param paidAt          lúc tiền vào; null = bây giờ
 */
public record FinalTransfer(
        Integer bookingId,
        BigDecimal amount,
        String transactionCode,
        LocalDateTime paidAt,
        String note
) {
}
