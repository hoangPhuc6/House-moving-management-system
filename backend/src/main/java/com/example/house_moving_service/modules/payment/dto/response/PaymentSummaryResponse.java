package com.example.house_moving_service.modules.payment.dto.response;

import com.example.house_moving_service.modules.payment.enums.PaymentMethod;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.enums.RefundReason;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PaymentSummaryResponse {

    private Integer id;

    private Integer bookingId;

    private String bookingCode;

    private PaymentMethod paymentMethod;

    private PaymentType paymentType;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal amount;

    private PaymentStatus status;

    private String transactionCode;

    private Integer confirmedBy;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime confirmedAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    // Người đặt đơn, để Admin liên hệ khi hoàn tiền
    private String contactName;
    private String contactPhone;
    private String note;

    // Chỉ phiếu REFUND
    private RefundReason refundReason;
    private Integer claimId;
    private String payeeBank;
    private String payeeAccountNumber;
    private String payeeAccountName;
}
