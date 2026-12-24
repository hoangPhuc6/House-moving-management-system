package com.example.house_moving_service.modules.identity.event;

/**
 * Vừa cấp liên kết mật khẩu cho một tài khoản; thư chỉ gửi sau khi giao dịch lưu xong.
 *
 * @param firstTime true = đặt mật khẩu lần đầu (Admin tạo tài khoản), false = quên mật khẩu
 */
public record PasswordLinkIssuedEvent(String email, String fullName, String link, boolean firstTime) {
}
