package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.modules.payment.config.SePayProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Tài khoản nhận tiền và link ảnh QR chuyển khoản (SePay, theo chuẩn VietQR), dùng cho cọc và thanh toán cuối. */
@Component
@Slf4j
@RequiredArgsConstructor
public class PaymentQrService {

    private final SePayProperties properties;

    public String bankCode() {
        return trimToNull(properties.getBankCode());
    }

    public String accountNumber() {
        return trimToNull(properties.getAccountNumber());
    }

    public String accountName() {
        return trimToNull(properties.getAccountName());
    }

    /** Link ảnh QR đã gồm số tiền và nội dung; chưa cấu hình tài khoản nhận hoặc số tiền ≤ 0 thì null. */
    public String buildQrUrl(BigDecimal amount, String paymentCode) {
        String account = accountNumber();
        String bank = bankCode();
        if (account == null || bank == null) {
            log.warn("SePay bank account is not configured, payment QR not generated");
            return null;
        }
        if (amount == null || amount.signum() <= 0) {
            return null;
        }
        // Chuyển khoản theo đồng: làm tròn lên để khách không chuyển thiếu vì phần lẻ
        String wholeAmount = amount.setScale(0, RoundingMode.CEILING).toPlainString();
        return properties.getQrBaseUrl()
                + "?acc=" + encode(account)
                + "&bank=" + encode(bank)
                + "&amount=" + wholeAmount
                + "&des=" + encode(paymentCode);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
