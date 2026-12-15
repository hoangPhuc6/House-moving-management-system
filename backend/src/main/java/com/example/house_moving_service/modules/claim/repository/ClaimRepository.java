package com.example.house_moving_service.modules.claim.repository;

import com.example.house_moving_service.modules.claim.entity.Claim;
import com.example.house_moving_service.modules.claim.enums.ClaimStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ClaimRepository extends JpaRepository<Claim, Integer>, JpaSpecificationExecutor<Claim> {

    // Kèm đơn, người gửi, người duyệt để map response
    @EntityGraph(attributePaths = {"booking", "reportedBy", "approvedBy"})
    Optional<Claim> findWithDetailsById(Integer id);

    // Khóa dòng khiếu nại tới hết transaction: hai người không cùng chuyển bước một khiếu nại
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Claim c WHERE c.id = :id")
    Optional<Claim> findByIdForUpdate(@Param("id") Integer id);

    @EntityGraph(attributePaths = {"booking", "reportedBy", "approvedBy"})
    List<Claim> findAllByBookingIdOrderByCreatedAtDescIdDesc(Integer bookingId);

    Optional<Claim> findFirstByBookingIdAndStatusIn(Integer bookingId, Collection<ClaimStatus> statuses);

    /** Số khiếu nại theo trạng thái, gửi trong [from, to). */
    @Query("SELECT c.status AS status, COUNT(c) AS total FROM Claim c "
            + "WHERE c.createdAt >= :from AND c.createdAt < :to GROUP BY c.status")
    List<StatusCount> countByStatusBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Số khiếu nại đang chờ xử lý (mọi thời điểm). */
    long countByStatusIn(Collection<ClaimStatus> statuses);

    /** Tổng tiền đền đã duyệt, duyệt trong [from, to). */
    @Query("SELECT COALESCE(SUM(c.agreedAmount), 0) FROM Claim c WHERE c.status = :approved "
            + "AND c.resolvedAt >= :from AND c.resolvedAt < :to")
    BigDecimal sumApprovedBetween(@Param("approved") ClaimStatus approved, @Param("from") LocalDateTime from,
                                  @Param("to") LocalDateTime to);

    interface StatusCount {
        ClaimStatus getStatus();

        Long getTotal();
    }
}
