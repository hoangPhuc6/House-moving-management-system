package com.example.house_moving_service.modules.payment.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.math.BigDecimal;

/** Payload SePay gửi tới webhook khi tài khoản có biến động (https://developer.sepay.vn). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
@JsonIgnoreProperties(ignoreUnknown = true)
public class SePayWebhookRequest {

    /** Id giao dịch trên SePay, dùng chống ghi trùng khi SePay gửi lại. */
    private Long id;

    /** Tên ngân hàng, ví dụ MBBank. */
    private String gateway;

    /** Thời gian giao dịch, dạng yyyy-MM-dd HH:mm:ss. */
    private String transactionDate;

    private String accountNumber;

    /** Mã thanh toán SePay tách từ nội dung (theo cấu hình tiền tố BK); có thể null. */
    private String code;

    /** Nội dung chuyển khoản. */
    private String content;

    /** "in" = tiền vào, "out" = tiền ra. */
    private String transferType;

    private BigDecimal transferAmount;

    private BigDecimal accumulated;

    private String subAccount;

    /** Mã tham chiếu của ngân hàng, dùng đối soát với sao kê. */
    private String referenceCode;

    private String description;
}
