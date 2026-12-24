package com.example.house_moving_service.modules.payment.repository;

import com.example.house_moving_service.modules.payment.entity.DepositCredit;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** "Còn dùng được" = ACTIVE và chưa quá expires_at. */
public interface DepositCreditRepository extends JpaRepository<DepositCredit, Integer> {

    /** Các khoản còn dùng được của tài khoản khách (users.id), sắp hết hạn trước. */
    @Query("""
            SELECT c FROM DepositCredit c JOIN FETCH c.sourceBooking
            WHERE c.customer.userId = :userId
              AND c.status = com.example.house_moving_service.modules.payment.enums.DepositCreditStatus.ACTIVE
              AND c.expiresAt > :now
            ORDER BY c.expiresAt, c.id
            """)
    List<DepositCredit> findUsable(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    /** Như {@link #findUsable}, khóa dòng để không đơn nào khác trừ cùng khoản này. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT c FROM DepositCredit c
            WHERE c.customer.userId = :userId
              AND c.status = com.example.house_moving_service.modules.payment.enums.DepositCreditStatus.ACTIVE
              AND c.expiresAt > :now
            ORDER BY c.id
            """)
    List<DepositCredit> lockUsable(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    /** Các khoản đang được chọn dùng cho một đơn, khóa dòng. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT c FROM DepositCredit c
            WHERE c.reservedBookingId = :bookingId
              AND c.status = com.example.house_moving_service.modules.payment.enums.DepositCreditStatus.ACTIVE
              AND c.expiresAt > :now
            ORDER BY c.id
            """)
    List<DepositCredit> lockReserved(@Param("bookingId") Integer bookingId, @Param("now") LocalDateTime now);

    @Query("""
            SELECT COALESCE(SUM(c.amount), 0) FROM DepositCredit c
            WHERE c.reservedBookingId = :bookingId
              AND c.status = com.example.house_moving_service.modules.payment.enums.DepositCreditStatus.ACTIVE
              AND c.expiresAt > :now
            """)
    BigDecimal sumReserved(@Param("bookingId") Integer bookingId, @Param("now") LocalDateTime now);

    /** Tổng khoản bảo lưu sinh ra từ một đơn, kể cả đã dùng hoặc hết hạn. */
    @Query("SELECT COALESCE(SUM(c.amount), 0) FROM DepositCredit c WHERE c.sourceBooking.id = :bookingId")
    BigDecimal sumGrantedFrom(@Param("bookingId") Integer bookingId);
}
