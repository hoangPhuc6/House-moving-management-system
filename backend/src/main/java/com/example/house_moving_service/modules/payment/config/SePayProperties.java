package com.example.house_moving_service.modules.payment.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Cấu hình nhận cọc qua chuyển khoản QR và webhook SePay (app.payment.sepay trong application.yml). */
@Configuration
@ConfigurationProperties(prefix = "app.payment.sepay")
@Getter
@Setter
public class SePayProperties {

    /** Mã ngân hàng theo SePay / VietQR, ví dụ MBBank, Vietcombank. Trống = chưa cấu hình, không tạo link QR. */
    private String bankCode = "";

    /** Số tài khoản nhận cọc, hiện trên QR; là số tài khoản ảo nếu ngân hàng chỉ báo tiền qua đó. Tài khoản khác bị bỏ qua. */
    private String accountNumber = "";

    /** Tên chủ tài khoản, hiện cho khách đối chiếu. */
    private String accountName = "";

    /** Key đặt ở webhook SePay, gửi kèm header "Authorization: Apikey &lt;key&gt;". Trống = từ chối mọi webhook. */
    private String webhookApiKey = "";

    /** Dịch vụ tạo ảnh QR của SePay. */
    private String qrBaseUrl = "https://qr.sepay.vn/img";
}
