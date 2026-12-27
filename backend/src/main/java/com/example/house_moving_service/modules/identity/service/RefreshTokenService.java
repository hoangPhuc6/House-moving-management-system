package com.example.house_moving_service.modules.identity.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.entity.RefreshToken;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.repository.RefreshTokenRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {
    @Value("${app.jwt.refresh-expiration}")
    private Long refreshExpiration;

    final private RefreshTokenRepository refreshTokenRepository;

    @Transactional
    public String createRefreshToken(User user) {
        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .token(UUID.randomUUID().toString())
                .expiryDate(Instant.now().plusMillis(refreshExpiration))
                .revoked(false)
                .build();

        refreshTokenRepository.save(refreshToken);

        return refreshToken.getToken();
    }

    // Vẫn commit việc xóa token hết hạn dù ném lỗi
    @Transactional(dontRollbackOn = AppException.class)
    public RefreshToken verifyRefreshToken(String token) {
        RefreshToken refreshToken = refreshTokenRepository.findByTokenAndRevokedFalse(token)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_REFRESH_TOKEN_INVALID));

        if (refreshToken.getExpiryDate().isBefore(Instant.now())) {
            refreshTokenRepository.delete(refreshToken);

            throw new AppException(ErrorCode.ERR_REFRESH_TOKEN_INVALID);
        }

        // Tài khoản bị khóa sau khi đăng nhập: không cấp thêm access token
        if (!Boolean.TRUE.equals(refreshToken.getUser().getIsActive())) {
            throw new AppException(ErrorCode.ERR_REFRESH_TOKEN_INVALID);
        }

        return refreshToken;
    }

    /** Đăng xuất mọi thiết bị của một tài khoản. */
    @Transactional
    public void revokeAllOfUser(Long userId) {
        refreshTokenRepository.revokeAllOfUser(userId);
    }

    public void revokeToken(String token) {
        refreshTokenRepository.findByToken(token).ifPresent(rt -> {
            rt.setRevoked(true);
            refreshTokenRepository.save(rt);
        });
    }
}
