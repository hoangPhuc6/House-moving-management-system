package com.example.house_moving_service.modules.identity.repository;

import com.example.house_moving_service.modules.identity.entity.RefreshToken;
import com.example.house_moving_service.modules.identity.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    Optional<RefreshToken> findByToken(String token);
    void deleteByUser(User user);
    Optional<RefreshToken> findByTokenAndRevokedFalse(String token);

    /** Đăng xuất mọi thiết bị: đổi mật khẩu, khóa tài khoản, đổi vai trò. */
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query("UPDATE RefreshToken t SET t.revoked = true WHERE t.user.id = :userId AND t.revoked = false")
    int revokeAllOfUser(@org.springframework.data.repository.query.Param("userId") Long userId);
}
