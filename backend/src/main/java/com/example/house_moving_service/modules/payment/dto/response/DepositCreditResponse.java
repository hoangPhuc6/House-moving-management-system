package com.example.house_moving_service.modules.payment.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Khoản cọc bảo lưu khách còn dùng được. */
@Builder
public record DepositCreditResponse(
        Integer id,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss") LocalDateTime expiresAt,
        String sourceBookingCode,
        // Đơn đang chọn dùng khoản này; null = chưa chọn
        Integer reservedBookingId
) {
}
