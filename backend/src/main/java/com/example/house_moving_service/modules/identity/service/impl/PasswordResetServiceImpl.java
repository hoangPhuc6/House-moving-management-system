package com.example.house_moving_service.modules.identity.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.config.AccountProperties;
import com.example.house_moving_service.modules.identity.entity.PasswordResetToken;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.event.PasswordLinkIssuedEvent;
import com.example.house_moving_service.modules.identity.repository.PasswordResetTokenRepository;
import com.example.house_moving_service.modules.identity.repository.RefreshTokenRepository;
import com.example.house_moving_service.modules.identity.repository.UserRepository;
import com.example.house_moving_service.modules.identity.service.PasswordResetService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

@Service
@Slf4j
@RequiredArgsConstructor
public class PasswordResetServiceImpl implements PasswordResetService {

    // BCrypt chỉ nhận tối đa 72 byte
    private static final int MAX_PASSWORD_BYTES = 72;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccountProperties properties;
    private final AccountMailer accountMailer;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void requestReset(String email) {
        Optional<User> found = userRepository.findFirstByEmailIgnoreCase(email.trim());
        if (found.isEmpty() || !Boolean.TRUE.equals(found.get().getIsActive())) {
            log.info("Password reset requested for an unknown or locked account, ignored");
            return;
        }
        User user = found.get();
        if (tokenRepository.existsByUserIdAndCreatedAtAfter(user.getId(),
                Instant.now().minusSeconds(properties.getResendSeconds()))) {
            log.info("Password reset for user id: {} requested again too soon, ignored", user.getId());
            return;
        }
        issue(user, Duration.ofMinutes(properties.getResetMinutes()), false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(String token, String newPassword) {
        PasswordResetToken resetToken = tokenRepository.findByHashForUpdate(hash(token.trim()))
                .filter(t -> t.getUsedAt() == null && t.getExpiresAt().isAfter(Instant.now()))
                .filter(t -> Boolean.TRUE.equals(t.getUser().getIsActive()))
                .orElseThrow(() -> new AppException(ErrorCode.ERR_RESET_TOKEN_INVALID));
        if (newPassword.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "mật khẩu quá dài (tối đa 72 ký tự không dấu)");
        }
        User user = resetToken.getUser();
        user.setPassword(passwordEncoder.encode(newPassword));
        // Mở được liên kết trong thư nghĩa là đúng chủ email
        user.setEmailVerified(true);
        userRepository.save(user);
        resetToken.setUsedAt(Instant.now());
        tokenRepository.save(resetToken);
        // Người khác đang đăng nhập bằng mật khẩu cũ bị đẩy ra khi phiên hiện tại hết hạn
        refreshTokenRepository.revokeAllOfUser(user.getId());
        log.info("Password of user id: {} was reset by link", user.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String issueSetupLink(User user) {
        String link = issue(user, Duration.ofHours(properties.getSetupHours()), true);
        return accountMailer.isConfigured() ? null : link;
    }

    private String issue(User user, Duration ttl, boolean firstTime) {
        Instant now = Instant.now();
        tokenRepository.invalidateAll(user.getId(), now);
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokenRepository.saveAndFlush(PasswordResetToken.builder()
                .user(user)
                .tokenHash(hash(token))
                .createdAt(now)
                .expiresAt(now.plus(ttl))
                .build());
        String base = properties.getFrontendBaseUrl().replaceAll("/+$", "");
        // Mã đặt sau dấu # nên trình duyệt không gửi lên máy chủ hay lộ qua Referer
        String link = base + "/reset-password#token=" + token;
        eventPublisher.publishEvent(new PasswordLinkIssuedEvent(user.getEmail(), user.getFullName(), link, firstTime));
        return link;
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
