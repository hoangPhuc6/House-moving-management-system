package com.example.house_moving_service.modules.payment.dto.response;

import com.example.house_moving_service.modules.booking.enums.CancelCause;
import com.example.house_moving_service.modules.booking.enums.CancelMode;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Nếu hủy đơn ngay bây giờ thì cọc xử lý thế nào, theo từng nguyên nhân. */
public record CancelPreviewResponse(
        boolean cancellable,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal depositPaid,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss") LocalDateTime startAt,
        int lockHours,
        List<Option> options
) {

    /**
     * @param cancelMode null = chưa cọc, hủy miễn phí
     * @param refund     số hoàn cho khách
     * @param kept       số công ty giữ
     */
    public record Option(
            CancelCause cause,
            CancelMode cancelMode,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal refund,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal kept
    ) {
    }
}
