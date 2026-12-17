package com.example.house_moving_service.modules.payment.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Một đơn còn nợ (P-09): đơn PENDING_PAYMENT_OR_CLAIM, đã có giá chốt, còn phải thu > 0. Cùng công thức với P-07:
 * amountDue = finalAmount + waitFee − depositPaid; remaining = amountDue − finalPaid.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReceivableResponse {

    private Integer bookingId;

    private String bookingCode;

    private String contactName;

    private String contactPhone;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal finalAmount;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal waitFee;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal depositPaid;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal amountDue;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal finalPaid;

    /** Còn phải thu, luôn > 0. */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal remaining;

    /** Khách đã xác nhận quyết toán: false nghĩa là số còn nợ có thể đổi và chưa thu được (P-07 chưa mở). */
    private boolean handoverConfirmed;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime handoverConfirmedAt;
}
