package com.example.house_moving_service.modules.identity.service.impl;

import com.example.house_moving_service.modules.identity.config.AccountProperties;
import com.example.house_moving_service.modules.identity.event.PasswordLinkIssuedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Gửi thư tài khoản. Chưa khai SMTP_HOST thì không gửi mà in liên kết ra console của backend, để máy của người phát
 * triển vẫn chạy thử được cả luồng.
 */
@Component
@Slf4j
public class AccountMailer {

    private final ObjectProvider<MailSender> mailSender;
    private final AccountProperties properties;
    private final String smtpHost;
    private final String smtpUsername;

    public AccountMailer(ObjectProvider<MailSender> mailSender, AccountProperties properties,
                         @Value("${spring.mail.host:}") String smtpHost,
                         @Value("${spring.mail.username:}") String smtpUsername) {
        this.mailSender = mailSender;
        this.properties = properties;
        this.smtpHost = smtpHost;
        this.smtpUsername = smtpUsername;
    }

    /** Máy chủ đã cấu hình gửi thư chưa. */
    public boolean isConfigured() {
        return !smtpHost.isBlank();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onLinkIssued(PasswordLinkIssuedEvent event) {
        if (!isConfigured()) {
            log.warn("Chưa cấu hình SMTP_HOST nên không gửi được thư. Liên kết mật khẩu của {}: {}", event.email(), event.link());
            return;
        }
        // Luồng riêng: máy chủ thư chậm không làm treo người dùng, và thời gian trả lời không tiết lộ email có tồn tại
        Thread.startVirtualThread(() -> send(event));
    }

    private void send(PasswordLinkIssuedEvent event) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.getMailFrom().isBlank() ? smtpUsername : properties.getMailFrom());
        message.setTo(event.email());
        message.setSubject(event.firstTime() ? "MoveFlow - Đặt mật khẩu cho tài khoản mới" : "MoveFlow - Đặt lại mật khẩu");
        message.setText(body(event));
        try {
            mailSender.getObject().send(message);
            log.info("Password mail sent");
        } catch (MailException e) {
            log.error("Không gửi được thư mật khẩu: {}", e.getMessage());
        }
    }

    private String body(PasswordLinkIssuedEvent event) {
        String intro = event.firstTime()
                ? "MoveFlow vừa tạo tài khoản cho bạn. Mở liên kết dưới đây để đặt mật khẩu (hiệu lực "
                        + properties.getSetupHours() + " giờ):"
                : "Bạn vừa yêu cầu đặt lại mật khẩu MoveFlow. Mở liên kết dưới đây để đặt mật khẩu mới (hiệu lực "
                        + properties.getResetMinutes() + " phút):";
        return "Chào " + event.fullName() + ",\n\n" + intro + "\n\n" + event.link()
                + "\n\nNếu không phải bạn yêu cầu, hãy bỏ qua thư này, mật khẩu hiện tại không thay đổi."
                + "\n\nMoveFlow\n";
    }
}
