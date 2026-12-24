package com.example.house_moving_service.modules.identity.repository;

import com.example.house_moving_service.modules.identity.entity.PasswordResetToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    // Khóa dòng: bấm "Lưu" hai lần cùng lúc thì chỉ lần đầu dùng được liên kết
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM PasswordResetToken t WHERE t.tokenHash = :hash")
    Optional<PasswordResetToken> findByHashForUpdate(@Param("hash") String hash);

    boolean existsByUserIdAndCreatedAtAfter(Long userId, Instant after);

    /** Vô hiệu các liên kết chưa dùng của tài khoản: chỉ liên kết gửi sau cùng còn hiệu lực. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE PasswordResetToken t SET t.usedAt = :now WHERE t.user.id = :userId AND t.usedAt IS NULL")
    int invalidateAll(@Param("userId") Long userId, @Param("now") Instant now);
}
