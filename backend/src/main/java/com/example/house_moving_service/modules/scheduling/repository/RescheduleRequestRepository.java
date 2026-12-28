package com.example.house_moving_service.modules.scheduling.repository;

import com.example.house_moving_service.modules.scheduling.entity.RescheduleRequest;
import com.example.house_moving_service.modules.scheduling.enums.RescheduleRequestStatus;
import com.example.house_moving_service.modules.scheduling.enums.RescheduleTarget;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface RescheduleRequestRepository extends JpaRepository<RescheduleRequest, Integer> {

    boolean existsByBookingIdAndTargetAndStatus(Integer bookingId, RescheduleTarget target, RescheduleRequestStatus status);

    @EntityGraph(attributePaths = {"booking", "newTimeSlot"})
    Optional<RescheduleRequest> findWithDetailById(Integer id);

    @EntityGraph(attributePaths = {"booking", "newTimeSlot"})
    List<RescheduleRequest> findAllByBookingIdOrderByIdDesc(Integer bookingId);

    @EntityGraph(attributePaths = {"booking", "newTimeSlot"})
    List<RescheduleRequest> findAllByStatusOrderByIdAsc(RescheduleRequestStatus status);

    /** Chốt một yêu cầu đang chờ. Trả 0 nếu người khác vừa xử lý, để hai người bấm cùng lúc chỉ một người được. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE RescheduleRequest r
            SET r.status = :status, r.resolvedBy = :userId, r.resolvedAt = :now, r.rejectReason = :rejectReason
            WHERE r.id = :id AND r.status = RescheduleRequestStatus.PENDING
            """)
    int resolve(@Param("id") Integer id, @Param("status") RescheduleRequestStatus status, @Param("userId") Long userId,
                @Param("now") LocalDateTime now, @Param("rejectReason") String rejectReason);

    /** Đơn bị hủy: đóng các yêu cầu còn chờ. Không clear để luồng hủy đơn còn dùng tiếp entity của nó. */
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE RescheduleRequest r SET r.status = RescheduleRequestStatus.CANCELLED, r.resolvedAt = :now
            WHERE r.booking.id = :bookingId AND r.status = RescheduleRequestStatus.PENDING
            """)
    int cancelPendingOfBooking(@Param("bookingId") Integer bookingId, @Param("now") LocalDateTime now);
}
