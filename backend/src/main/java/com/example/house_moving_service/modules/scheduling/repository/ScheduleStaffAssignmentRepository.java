package com.example.house_moving_service.modules.scheduling.repository;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleStaffAssignment;
import com.example.house_moving_service.modules.scheduling.enums.AssignmentStatus;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.helper.TripActivity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** staffId trong repository này là staff.id (khác users.id); hàm theo tài khoản ghi rõ UserId. */
@Repository
public interface ScheduleStaffAssignmentRepository extends JpaRepository<ScheduleStaffAssignment, Integer> {

    // Dòng phân công của một nhân viên (theo users.id) trên chuyến (unique theo chuyến + nhân viên)
    Optional<ScheduleStaffAssignment> findByMovingScheduleIdAndStaffUserId(Integer movingScheduleId, Long staffUserId);

    // Phân công của các chuyến (kể cả dòng đã hủy), kèm nhân viên, tài khoản và xe lái
    @Query("""
            SELECT a FROM ScheduleStaffAssignment a
            JOIN FETCH a.staff s
            LEFT JOIN FETCH s.user
            LEFT JOIN FETCH a.vehicle
            WHERE a.movingSchedule.id IN :scheduleIds
            ORDER BY a.id ASC
            """)
    List<ScheduleStaffAssignment> findAllWithStaffByScheduleIds(@Param("scheduleIds") Collection<Integer> scheduleIds);

    // Mọi dòng phân công nhân viên của chuyến, kể cả đã hủy (dùng lại dòng cũ vì unique theo chuyến + nhân viên)
    @Query("""
            SELECT a FROM ScheduleStaffAssignment a
            JOIN FETCH a.staff s
            LEFT JOIN FETCH a.vehicle
            WHERE a.movingSchedule.id = :scheduleId
            ORDER BY a.id ASC
            """)
    List<ScheduleStaffAssignment> findAllByMovingScheduleId(@Param("scheduleId") Integer scheduleId);

    /** Mã đơn của các chuyến còn giữ nhân viên (users.id), sớm nhất trước; quy ước "còn giữ" ở {@link TripActivity}. */
    @Query("""
            SELECT b.bookingCode FROM ScheduleStaffAssignment a
            JOIN a.movingSchedule s JOIN s.booking b
            WHERE a.staff.userId = :userId AND a.status = :assigned
              AND b.status IN :activeStatuses AND s.fieldStage <> :releasedStage
            ORDER BY s.scheduledStartAt
            """)
    List<String> findOpenBookingCodesOfUser(@Param("userId") Long userId, @Param("assigned") AssignmentStatus assigned,
                                            @Param("activeStatuses") Collection<BookingStatus> activeStatuses,
                                            @Param("releasedStage") FieldStage releasedStage);

    // Các chuyến (phân công ASSIGNED) của một nhân viên theo tài khoản, mới nhất trước
    @Query("""
            SELECT a FROM ScheduleStaffAssignment a
            JOIN FETCH a.movingSchedule s
            JOIN FETCH s.booking
            WHERE a.staff.userId = :userId AND a.status = :assigned
            ORDER BY s.scheduledStartAt DESC
            """)
    List<ScheduleStaffAssignment> findAllActiveOfUser(@Param("userId") Long userId,
                                                      @Param("assigned") AssignmentStatus assigned);

    /**
     * Nhân viên (staff.id) trong staffIds đang ở một chuyến khác còn giữ người (xem {@link TripActivity}) có khung giờ
     * giao với [start, end). Chạm biên không tính là trùng.
     */
    @Query("""
            SELECT DISTINCT a.staff.id FROM ScheduleStaffAssignment a
            JOIN a.movingSchedule s JOIN s.booking b
            WHERE a.staff.id IN :staffIds
              AND a.status = :assigned
              AND b.status IN :activeStatuses
              AND s.fieldStage <> :releasedStage
              AND s.id <> :excludeScheduleId
              AND s.scheduledStartAt < :end
              AND s.scheduledEndAt > :start
            """)
    List<Long> findConflictingStaffIds(@Param("staffIds") Collection<Long> staffIds,
                                       @Param("start") LocalDateTime start,
                                       @Param("end") LocalDateTime end,
                                       @Param("excludeScheduleId") Integer excludeScheduleId,
                                       @Param("assigned") AssignmentStatus assigned,
                                       @Param("activeStatuses") Collection<BookingStatus> activeStatuses,
                                       @Param("releasedStage") FieldStage releasedStage);

    default List<Long> findConflictingStaffIds(Collection<Long> staffIds, LocalDateTime start,
                                               LocalDateTime end, Integer excludeScheduleId) {
        return findConflictingStaffIds(staffIds, start, end, excludeScheduleId, AssignmentStatus.ASSIGNED,
                TripActivity.ACTIVE_BOOKING_STATUSES, TripActivity.RELEASED_STAGE);
    }

    /** Một nhân viên đang bị một chuyến giữ trong khoảng giờ. */
    interface StaffBusy {
        Long getStaffId();

        LocalDateTime getStartAt();

        LocalDateTime getEndAt();
    }

    /** Mọi nhân viên đang ở chuyến khác giao với [start, end), cùng quy ước với findConflictingStaffIds. */
    @Query("""
            SELECT a.staff.id AS staffId, s.scheduledStartAt AS startAt, s.scheduledEndAt AS endAt
            FROM ScheduleStaffAssignment a
            JOIN a.movingSchedule s JOIN s.booking b
            WHERE a.status = :assigned
              AND b.status IN :activeStatuses
              AND s.fieldStage <> :releasedStage
              AND s.id <> :excludeScheduleId
              AND s.scheduledStartAt < :end
              AND s.scheduledEndAt > :start
            """)
    List<StaffBusy> findBusy(@Param("start") LocalDateTime start,
                             @Param("end") LocalDateTime end,
                             @Param("excludeScheduleId") Integer excludeScheduleId,
                             @Param("assigned") AssignmentStatus assigned,
                             @Param("activeStatuses") Collection<BookingStatus> activeStatuses,
                             @Param("releasedStage") FieldStage releasedStage);

    default List<StaffBusy> findBusy(LocalDateTime start, LocalDateTime end, Integer excludeScheduleId) {
        return findBusy(start, end, excludeScheduleId, AssignmentStatus.ASSIGNED, TripActivity.ACTIVE_BOOKING_STATUSES,
                TripActivity.RELEASED_STAGE);
    }

    /** Mã đơn của các chuyến còn giữ nhân viên (staff.id) này và giao với [start, end). */
    @Query("""
            SELECT DISTINCT b.bookingCode FROM ScheduleStaffAssignment a
            JOIN a.movingSchedule s JOIN s.booking b
            WHERE a.staff.id = :staffId
              AND a.status = :assigned
              AND b.status IN :activeStatuses
              AND s.fieldStage <> :releasedStage
              AND s.scheduledStartAt < :end
              AND s.scheduledEndAt > :start
            """)
    List<String> findActiveBookingCodesOfStaff(@Param("staffId") Long staffId,
                                               @Param("start") LocalDateTime start,
                                               @Param("end") LocalDateTime end,
                                               @Param("assigned") AssignmentStatus assigned,
                                               @Param("activeStatuses") Collection<BookingStatus> activeStatuses,
                                               @Param("releasedStage") FieldStage releasedStage);

    default List<String> findActiveBookingCodesOfStaff(Long staffId, LocalDateTime start, LocalDateTime end) {
        return findActiveBookingCodesOfStaff(staffId, start, end, AssignmentStatus.ASSIGNED,
                TripActivity.ACTIVE_BOOKING_STATUSES, TripActivity.RELEASED_STAGE);
    }

    /** Tài khoản (users.id) có chuyến còn giữ người giao với [start, end) không: phần khảo sát hỏi qua checker. */
    @Query("""
            SELECT COUNT(a) > 0 FROM ScheduleStaffAssignment a
            JOIN a.movingSchedule s JOIN s.booking b
            WHERE a.staff.userId = :userId
              AND a.status = :assigned
              AND b.status IN :activeStatuses
              AND s.fieldStage <> :releasedStage
              AND s.scheduledStartAt < :end
              AND s.scheduledEndAt > :start
            """)
    boolean existsActiveTripOfUser(@Param("userId") Long userId,
                                   @Param("start") LocalDateTime start,
                                   @Param("end") LocalDateTime end,
                                   @Param("assigned") AssignmentStatus assigned,
                                   @Param("activeStatuses") Collection<BookingStatus> activeStatuses,
                                   @Param("releasedStage") FieldStage releasedStage);

    default boolean hasActiveTripOfUser(Long userId, LocalDateTime start, LocalDateTime end) {
        return existsActiveTripOfUser(userId, start, end, AssignmentStatus.ASSIGNED,
                TripActivity.ACTIVE_BOOKING_STATUSES, TripActivity.RELEASED_STAGE);
    }

    /**
     * Phân công của các chuyến khách xác nhận bàn giao trong [from, to), để tính lương: dòng còn ASSIGNED, và dòng bị
     * hủy sau khi chuyến đã bắt đầu làm (bị thay giữa chuyến, updated_at là lúc bị thay). Gỡ trước giờ đi thì không tính.
     */
    @Query("""
            SELECT a FROM ScheduleStaffAssignment a
            JOIN FETCH a.movingSchedule s
            JOIN FETCH s.booking
            WHERE s.handoverConfirmedAt >= :from AND s.handoverConfirmedAt < :to
              AND (a.status = :assigned OR a.updatedAt >= s.actualStartAt)
            ORDER BY s.handoverConfirmedAt, a.id
            """)
    List<ScheduleStaffAssignment> findWorkedInHandedOverTrips(@Param("from") LocalDateTime from,
                                                              @Param("to") LocalDateTime to,
                                                              @Param("assigned") AssignmentStatus assigned);
}
