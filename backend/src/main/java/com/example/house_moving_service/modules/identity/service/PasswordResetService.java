package com.example.house_moving_service.modules.identity.service;

import com.example.house_moving_service.modules.identity.entity.User;

/** Quên mật khẩu và đặt mật khẩu lần đầu qua liên kết gửi email. */
public interface PasswordResetService {

    /**
     * Khách / nhân viên quên mật khẩu. Email không có tài khoản, tài khoản bị khóa hoặc vừa xin xong thì im lặng bỏ
     * qua: người gọi luôn nhận cùng một câu trả lời, không dò được email nào có tài khoản.
     */
    void requestReset(String email);

    /** Đặt mật khẩu mới bằng mã trong liên kết; đăng xuất mọi thiết bị. Mã sai / hết hạn / đã dùng → lỗi 1009. */
    void resetPassword(String token, String newPassword);

    /**
     * Cấp liên kết đặt mật khẩu lần đầu và gửi thư (Admin tạo tài khoản hoặc bấm gửi lại).
     *
     * @return liên kết khi máy chủ chưa cấu hình gửi thư, để Admin tự đưa cho người dùng; đã gửi thư thì null
     */
    String issueSetupLink(User user);
}
