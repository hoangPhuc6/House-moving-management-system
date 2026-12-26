package com.example.house_moving_service.modules.identity.service.impl;

import com.example.house_moving_service.modules.identity.config.AccountProperties;
import com.example.house_moving_service.modules.identity.event.PasswordLinkIssuedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.nio.charset.StandardCharsets;

/**
 * Gửi thư tài khoản. Chưa khai SMTP_HOST thì không gửi mà in liên kết ra console của backend, để máy của người phát
 * triển vẫn chạy thử được cả luồng.
 */
@Component
@Slf4j
public class AccountMailer {

    private static final String SENDER_NAME = "MoveFlow";

    private final ObjectProvider<JavaMailSender> mailSender;
    private final AccountProperties properties;
    private final String smtpHost;
    private final String smtpUsername;

    public AccountMailer(ObjectProvider<JavaMailSender> mailSender, AccountProperties properties,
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
        String validity = event.firstTime() ? properties.getSetupHours() + " giờ" : properties.getResetMinutes() + " phút";
        PasswordMailContent content = PasswordMailContent.of(event.fullName(), event.link(), event.firstTime(), validity);
        String from = properties.getMailFrom().isBlank() ? smtpUsername : properties.getMailFrom();
        try {
            mailSender.getObject().send(message -> {
                MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
                helper.setFrom(from, SENDER_NAME);
                helper.setTo(event.email());
                helper.setSubject(content.subject());
                helper.setText(content.text(), content.html());
            });
            log.info("Password mail sent");
        } catch (MailException e) {
            log.error("Không gửi được thư mật khẩu: {}", e.getMessage());
        }
    }
}
