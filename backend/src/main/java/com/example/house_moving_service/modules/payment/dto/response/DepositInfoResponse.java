package com.example.house_moving_service.modules.payment.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Thông tin chuyển cọc cho khách: số tiền, nội dung chuyển khoản, link ảnh QR. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DepositInfoResponse {

    private Integer bookingId;

    private String bookingCode;

    private Integer quotationId;

    private Integer quotationVersion;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal finalAmount;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal depositAmount;

    /** Tiền khách đã chuyển mà chưa đủ cọc; depositAmount đã trừ khoản này nên QR đúng bằng số còn thiếu. */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal receivedAmount;

    /** Cọc bảo lưu khách đang chọn dùng cho đơn; depositAmount đã trừ khoản này. */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal creditApplied;

    /** Nội dung chuyển khoản bắt buộc, ví dụ BK20260001. */
    private String paymentCode;

    private String bankCode;

    private String accountNumber;

    private String accountName;

    /** Link ảnh QR (đã gồm số tiền và nội dung); null khi server chưa cấu hình tài khoản nhận. */
    private String qrUrl;

    /** Hạn chuyển cọc = hạn báo giá; quá hạn đơn chuyển EXPIRED. */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime validUntil;
}
