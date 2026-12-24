package com.example.house_moving_service.modules.scheduling.repository;

import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface MovingScheduleRepository extends JpaRepository<MovingSchedule, Integer>, JpaSpecificationExecutor<MovingSchedule> {

    // Khóa dòng (SELECT ... FOR UPDATE) đến hết transaction để hai thao tác đổi trạng thái không ghi đè nhau
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM MovingSchedule s WHERE s.id = :id")
    Optional<MovingSchedule> findByIdForUpdate(@Param("id") Integer id);

    // Chuyến của đơn (schema v4: mỗi đơn đúng 1 chuyến)
    Optional<MovingSchedule> findByBookingId(Integer bookingId);

    boolean existsByBookingId(Integer bookingId);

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

    // ---------- Schema v4: đồng hồ chờ khách (wait_started_at, waiting_minutes, wait_fee; entity chưa map) ----------
    // Số phút tính trong SQL (làm tròn xuống), :now ép kiểu timestamp để phép trừ không phụ thuộc kiểu tham số

    /** Bắt đầu chờ: chỉ khi đồng hồ đang dừng. Trả 0 nếu đang chạy sẵn hoặc chuyến không tồn tại. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE moving_schedules SET wait_started_at = CAST(:now AS timestamp), updated_at = CAST(:now AS timestamp)
            WHERE id = :scheduleId AND wait_started_at IS NULL""", nativeQuery = true)
    int startWait(@Param("scheduleId") Integer scheduleId, @Param("now") LocalDateTime now);

    /** Dừng chờ: cộng số phút (làm tròn xuống, không âm) vào waiting_minutes. Trả 0 nếu đồng hồ không chạy. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE moving_schedules
            SET waiting_minutes = waiting_minutes
                  + GREATEST(0, FLOOR(EXTRACT(EPOCH FROM (CAST(:now AS timestamp) - wait_started_at)) / 60))::int,
                wait_started_at = NULL, updated_at = CAST(:now AS timestamp)
            WHERE id = :scheduleId AND wait_started_at IS NOT NULL""", nativeQuery = true)
    int stopWait(@Param("scheduleId") Integer scheduleId, @Param("now") LocalDateTime now);

    /** Ghi phí chờ đã tính (WaitFeeCalculator) theo tổng waiting_minutes. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE moving_schedules SET wait_fee = :fee WHERE id = :scheduleId", nativeQuery = true)
    int updateWaitFee(@Param("scheduleId") Integer scheduleId, @Param("fee") BigDecimal fee);

    /** Trạng thái đồng hồ chờ của chuyến tại thời điểm now. */
    interface WaitState {
        Boolean getRunning();

        /** Số phút của lần chờ đang chạy (làm tròn xuống); đồng hồ dừng thì 0. */
        Integer getRunningMinutes();

        /** Tổng số phút các lần chờ đã dừng. */
        Integer getWaitingMinutes();

        BigDecimal getWaitFee();
    }

    @Query(value = """
            SELECT wait_started_at IS NOT NULL AS "running",
                   COALESCE(GREATEST(0, FLOOR(EXTRACT(EPOCH FROM (CAST(:now AS timestamp) - wait_started_at)) / 60)), 0)::int
                       AS "runningMinutes",
                   waiting_minutes AS "waitingMinutes", wait_fee AS "waitFee"
            FROM moving_schedules WHERE id = :scheduleId""", nativeQuery = true)
    Optional<WaitState> findWaitState(@Param("scheduleId") Integer scheduleId, @Param("now") LocalDateTime now);

    // ---------- Hủy đơn (schema v4: chuyến không còn trạng thái riêng, chỉ trả xe và người) ----------
    // Không clearAutomatically: chạy trong transaction hủy đơn, xóa persistence context sẽ tách entity Booking đang dùng;
    // ba câu này không đụng entity nào đang nạp

    /** Phân công người chưa CANCELLED của chuyến thuộc đơn → CANCELLED; trả số dòng đổi. */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE schedule_staff_assignments SET status = 'CANCELLED', updated_at = CAST(:now AS timestamp)
            WHERE status <> 'CANCELLED'
              AND moving_schedule_id IN (SELECT id FROM moving_schedules WHERE booking_id = :bookingId)""",
            nativeQuery = true)
    int cancelStaffAssignmentsOfBooking(@Param("bookingId") Integer bookingId, @Param("now") LocalDateTime now);

    /** Phân công xe chưa CANCELLED của chuyến thuộc đơn → CANCELLED; trả số dòng đổi. */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE schedule_vehicle_assignments SET status = 'CANCELLED', updated_at = CAST(:now AS timestamp)
            WHERE status <> 'CANCELLED'
              AND moving_schedule_id IN (SELECT id FROM moving_schedules WHERE booking_id = :bookingId)""",
            nativeQuery = true)
    int cancelVehicleAssignmentsOfBooking(@Param("bookingId") Integer bookingId, @Param("now") LocalDateTime now);

    /** Thêm một dòng vào note của chuyến thuộc đơn (xuống dòng nếu đã có note); trả số dòng đổi. */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE moving_schedules
            SET note = CASE WHEN note IS NULL OR note = '' THEN :line ELSE note || chr(10) || :line END,
                updated_at = CAST(:now AS timestamp)
            WHERE booking_id = :bookingId""", nativeQuery = true)
    int appendNoteByBookingId(@Param("bookingId") Integer bookingId, @Param("line") String line,
                              @Param("now") LocalDateTime now);

    /** Phí chờ của chuyến thuộc đơn (mỗi đơn 1 chuyến); đơn chưa có chuyến thì rỗng. */
    @Query(value = "SELECT wait_fee FROM moving_schedules WHERE booking_id = :bookingId", nativeQuery = true)
    Optional<BigDecimal> findWaitFeeByBookingId(@Param("bookingId") Integer bookingId);

    // ---------- D-07: chuyển bước, quyết toán, xác nhận bàn giao (actual_*, handover_confirmed_at; entity chưa map) ----------

    /** Chuyến của đơn (mỗi đơn 1 chuyến); đơn chưa có chuyến thì rỗng. */
    @Query(value = "SELECT id FROM moving_schedules WHERE booking_id = :bookingId", nativeQuery = true)
    Optional<Integer> findScheduleIdByBookingId(@Param("bookingId") Integer bookingId);

    /** Ghi giờ bắt đầu làm thực tế (lần đầu sang WORKING); đã có thì giữ. */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE moving_schedules SET actual_start_at = COALESCE(actual_start_at, CAST(:now AS timestamp))
            WHERE id = :scheduleId""", nativeQuery = true)
    int markActualStart(@Param("scheduleId") Integer scheduleId, @Param("now") LocalDateTime now);

    /** Đồng hồ chờ đang chạy không; chuyến không tồn tại thì false. */
    @Query(value = "SELECT EXISTS (SELECT 1 FROM moving_schedules WHERE id = :scheduleId AND wait_started_at IS NOT NULL)",
            nativeQuery = true)
    boolean isWaitRunning(@Param("scheduleId") Integer scheduleId);

    /** Khóa dòng chuyến của đơn (FOR UPDATE), trả giờ hẹn bắt đầu; đơn chưa có chuyến thì rỗng. */
    @Query(value = "SELECT scheduled_start_at FROM moving_schedules WHERE booking_id = :bookingId FOR UPDATE",
            nativeQuery = true)
    Optional<LocalDateTime> lockScheduledStartByBookingId(@Param("bookingId") Integer bookingId);

    /** Giờ hẹn bắt đầu của chuyến thuộc đơn; đơn chưa có chuyến thì rỗng. */
    @Query("SELECT s.scheduledStartAt FROM MovingSchedule s WHERE s.booking.id = :bookingId")
    Optional<LocalDateTime> findScheduledStartAtByBookingId(@Param("bookingId") Integer bookingId);

    /** Giờ hẹn bắt đầu của chuyến. */
    @Query("SELECT s.scheduledStartAt FROM MovingSchedule s WHERE s.id = :scheduleId")
    Optional<LocalDateTime> findScheduledStartAt(@Param("scheduleId") Integer scheduleId);

    /** Số giờ hệ thống ghi từ lúc bắt đầu làm tới now, làm tròn 2 số lẻ; chưa bắt đầu làm thì rỗng. */
    @Query(value = """
            SELECT ROUND(CAST(EXTRACT(EPOCH FROM (CAST(:now AS timestamp) - actual_start_at)) / 3600 AS numeric), 2)
            FROM moving_schedules WHERE id = :scheduleId AND actual_start_at IS NOT NULL""", nativeQuery = true)
    Optional<BigDecimal> findRecordedHours(@Param("scheduleId") Integer scheduleId, @Param("now") LocalDateTime now);

    /**
     * Khách xác nhận quyết toán: ARRIVED → HANDED_OVER, ghi handover_confirmed_at, actual_end_at (đã có thì giữ).
     * Trả 0 nếu chuyến không ở ARRIVED.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE moving_schedules SET field_stage = 'HANDED_OVER',
                   handover_confirmed_at = CAST(:now AS timestamp),
                   actual_end_at = COALESCE(actual_end_at, CAST(:now AS timestamp)), updated_at = CAST(:now AS timestamp)
            WHERE id = :scheduleId AND field_stage = 'ARRIVED'""", nativeQuery = true)
    int confirmHandover(@Param("scheduleId") Integer scheduleId, @Param("now") LocalDateTime now);

    /** Leader đã gửi quyết toán chưa (dấu vết là nhật ký SETTLEMENT_SENT của đơn). */
    @Query(value = """
            SELECT EXISTS (SELECT 1 FROM booking_audit_logs WHERE booking_id = :bookingId
                           AND action = 'SETTLEMENT_SENT')""", nativeQuery = true)
    boolean isSettlementSent(@Param("bookingId") Integer bookingId);

    /** Thời điểm khách xác nhận quyết toán; chưa xác nhận hoặc đơn chưa có chuyến thì rỗng. */
    @Query(value = "SELECT handover_confirmed_at FROM moving_schedules WHERE booking_id = :bookingId "
            + "AND handover_confirmed_at IS NOT NULL", nativeQuery = true)
    Optional<LocalDateTime> findHandoverConfirmedAt(@Param("bookingId") Integer bookingId);

    /** Khách đã xác nhận quyết toán chưa; đơn chưa có chuyến thì rỗng. */
    @Query(value = "SELECT handover_confirmed_at IS NOT NULL FROM moving_schedules WHERE booking_id = :bookingId",
            nativeQuery = true)
    Optional<Boolean> isHandoverConfirmed(@Param("bookingId") Integer bookingId);

    /** Đã xác nhận quyết toán và now chưa quá handover_confirmed_at + hours; đơn chưa có chuyến thì rỗng. */
    @Query(value = """
            SELECT handover_confirmed_at IS NOT NULL
                   AND CAST(:now AS timestamp) <= handover_confirmed_at + make_interval(hours => :hours)
            FROM moving_schedules WHERE booking_id = :bookingId""", nativeQuery = true)
    Optional<Boolean> isWithinClaimWindow(@Param("bookingId") Integer bookingId, @Param("now") LocalDateTime now,
                                          @Param("hours") int hours);
}
