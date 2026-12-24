package com.example.house_moving_service.modules.payment.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Builder;

import java.math.BigDecimal;

/**
 * Kết quả dùng cọc bảo lưu cho một đơn.
 *
 * @param confirmed     true = khoản bảo lưu đủ cọc, đơn đã chốt; false = khách chuyển nốt remaining
 * @param creditApplied số tiền trừ từ khoản bảo lưu
 * @param remaining     số còn phải chuyển để đủ cọc
 */
@Builder
public record ApplyDepositCreditResponse(
        boolean confirmed,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal creditApplied,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal remaining
) {
}
