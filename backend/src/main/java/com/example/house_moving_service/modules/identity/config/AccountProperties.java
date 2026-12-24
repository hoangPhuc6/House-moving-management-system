package com.example.house_moving_service.modules.identity.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Cấu hình thư tài khoản (app.account.*). */
@Component
@ConfigurationProperties(prefix = "app.account")
@Getter
@Setter
public class AccountProperties {

    /** Địa chỉ giao diện, để ghép liên kết trong thư. */
    private String frontendBaseUrl = "http://localhost:5173";

    /** Địa chỉ người gửi; trống thì dùng tài khoản SMTP. */
    private String mailFrom = "";

    /** Hạn liên kết quên mật khẩu. */
    private int resetMinutes = 15;

    /** Hạn liên kết đặt mật khẩu lần đầu của tài khoản do Admin tạo. */
    private int setupHours = 72;

    /** Khoảng cách tối thiểu giữa hai lần xin liên kết của cùng một tài khoản. */
    private int resendSeconds = 60;
}
