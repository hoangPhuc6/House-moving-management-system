package com.example.house_moving_service.modules.scheduling.repository;

import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import com.example.house_moving_service.modules.scheduling.enums.MovingScheduleStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface MovingScheduleRepository extends JpaRepository<MovingSchedule, Integer>, JpaSpecificationExecutor<MovingSchedule> {

    // Khóa dòng (SELECT ... FOR UPDATE) đến hết transaction để hai thao tác đổi trạng thái không ghi đè nhau
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM MovingSchedule s WHERE s.id = :id")
    Optional<MovingSchedule> findByIdForUpdate(@Param("id") Integer id);

    // Mọi chuyến của đơn, sắp theo giờ hẹn bắt đầu
    List<MovingSchedule> findAllByBookingIdOrderByScheduledStartAtAscIdAsc(Integer bookingId);

    // Còn chuyến nào khác của đơn ở các trạng thái truyền vào không (dùng khi hoàn tất chuyến)
    boolean existsByBookingIdAndIdNotAndStatusIn(Integer bookingId, Integer excludeId,
                                                 Collection<MovingScheduleStatus> statuses);

    /**
     * Khóa tư vấn (advisory lock) của PostgreSQL, tự nhả khi transaction kết thúc. Dùng để hai điều phối viên không
     * cùng lúc phân công một xe / một nhân viên vào hai chuyến trùng giờ (kiểm tra trùng rồi mới ghi nên cần tuần tự).
     * namespace phân biệt loại tài nguyên (xe / nhân viên), key là ID.
     */
    @Query(value = "SELECT 1 FROM pg_advisory_xact_lock(:namespace, :key)", nativeQuery = true)
    Integer acquireTransactionLock(@Param("namespace") int namespace, @Param("key") int key);

    // ---------- Schema v4: field_stage, is_leader (entity chưa map, đọc / ghi bằng native SQL) ----------

    /** Đơn của chuyến; chuyến không tồn tại thì rỗng. */
    @Query(value = "SELECT booking_id FROM moving_schedules WHERE id = :scheduleId", nativeQuery = true)
    Optional<Integer> findBookingIdById(@Param("scheduleId") Integer scheduleId);

    /** field_stage của chuyến thuộc đơn (mỗi đơn 1 chuyến); đơn chưa có chuyến thì rỗng. */
    @Query(value = "SELECT field_stage FROM moving_schedules WHERE booking_id = :bookingId", nativeQuery = true)
    Optional<String> findFieldStageByBookingId(@Param("bookingId") Integer bookingId);

    /**
     * field_stage của chuyến, khóa dòng chuyến (FOR UPDATE) tới hết transaction: bắt đầu chuyến và chuyển field_stage
     * phải chờ, nên giai đoạn vừa đọc còn đúng khi người gọi ghi tiếp. Chuyến không tồn tại thì rỗng.
     */
    @Query(value = "SELECT field_stage FROM moving_schedules WHERE id = :scheduleId FOR UPDATE", nativeQuery = true)
    Optional<String> lockFieldStageById(@Param("scheduleId") Integer scheduleId);

    /** userId (users.id) có phải Leader (is_leader, phân công chưa CANCELLED) của chuyến thuộc đơn không. */
    @Query(value = """
            SELECT EXISTS (
                SELECT 1 FROM schedule_staff_assignments a
                JOIN moving_schedules m ON m.id = a.moving_schedule_id
                JOIN staff s ON s.id = a.staff_id
                WHERE m.booking_id = :bookingId
                  AND s.user_id = :userId
                  AND a.is_leader = true
                  AND a.status <> 'CANCELLED')
            """, nativeQuery = true)
    boolean isLeaderOfBooking(@Param("bookingId") Integer bookingId, @Param("userId") Long userId);

    /**
     * Chuyển field_stage của chuyến thuộc đơn từ fromStage sang toStage; trả số dòng đổi (0 = chuyến không ở fromStage
     * hoặc không tồn tại). Điều kiện fromStage nằm trong câu UPDATE nên hai thao tác cùng lúc không chuyển hai lần.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE moving_schedules SET field_stage = :toStage, updated_at = :now
            WHERE booking_id = :bookingId AND field_stage = :fromStage
            """, nativeQuery = true)
    int updateFieldStage(@Param("bookingId") Integer bookingId, @Param("fromStage") String fromStage,
                         @Param("toStage") String toStage, @Param("now") LocalDateTime now);
}
