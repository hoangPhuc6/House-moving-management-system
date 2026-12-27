package com.example.house_moving_service.modules.scheduling.repository;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleVehicleAssignment;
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

@Repository
public interface ScheduleVehicleAssignmentRepository extends JpaRepository<ScheduleVehicleAssignment, Integer> {

    // Xe của các chuyến (kể cả dòng đã hủy), kèm loại xe
    @Query("""
            SELECT a FROM ScheduleVehicleAssignment a
            JOIN FETCH a.vehicle v
            JOIN FETCH v.vehicleType
            WHERE a.movingSchedule.id IN :scheduleIds
            ORDER BY a.id ASC
            """)
    List<ScheduleVehicleAssignment> findAllWithVehicleByScheduleIds(@Param("scheduleIds") Collection<Integer> scheduleIds);

    // Mọi dòng phân công xe của chuyến, kể cả đã hủy (dùng lại dòng cũ vì unique theo chuyến + xe), kèm xe và loại xe
    @Query("""
            SELECT a FROM ScheduleVehicleAssignment a
            JOIN FETCH a.vehicle v
            JOIN FETCH v.vehicleType
            WHERE a.movingSchedule.id = :scheduleId
            ORDER BY a.id ASC
            """)
    List<ScheduleVehicleAssignment> findAllByMovingScheduleId(@Param("scheduleId") Integer scheduleId);

    /**
     * Xe trong vehicleIds đang ở một chuyến khác còn giữ xe (xem {@link TripActivity}) có khung giờ giao với
     * [start, end). Chạm biên không tính là trùng.
     */
    @Query("""
            SELECT DISTINCT a.vehicle.id FROM ScheduleVehicleAssignment a
            JOIN a.movingSchedule s JOIN s.booking b
            WHERE a.vehicle.id IN :vehicleIds
              AND a.status = :assigned
              AND b.status IN :activeStatuses
              AND s.fieldStage <> :releasedStage
              AND s.id <> :excludeScheduleId
              AND s.scheduledStartAt < :end
              AND s.scheduledEndAt > :start
            """)
    List<Integer> findConflictingVehicleIds(@Param("vehicleIds") Collection<Integer> vehicleIds,
                                            @Param("start") LocalDateTime start,
                                            @Param("end") LocalDateTime end,
                                            @Param("excludeScheduleId") Integer excludeScheduleId,
                                            @Param("assigned") AssignmentStatus assigned,
                                            @Param("activeStatuses") Collection<BookingStatus> activeStatuses,
                                            @Param("releasedStage") FieldStage releasedStage);

    default List<Integer> findConflictingVehicleIds(Collection<Integer> vehicleIds, LocalDateTime start,
                                                    LocalDateTime end, Integer excludeScheduleId) {
        return findConflictingVehicleIds(vehicleIds, start, end, excludeScheduleId, AssignmentStatus.ASSIGNED,
                TripActivity.ACTIVE_BOOKING_STATUSES, TripActivity.RELEASED_STAGE);
    }

    /** Một xe đang bị một chuyến giữ trong khoảng giờ. */
    interface VehicleBusy {
        Integer getVehicleTypeId();

        Integer getVehicleId();

        LocalDateTime getStartAt();

        LocalDateTime getEndAt();
    }

    /** Mọi xe đang bị chuyến khác giữ giao với [start, end), cùng quy ước với findConflictingVehicleIds. */
    @Query("""
            SELECT v.vehicleType.id AS vehicleTypeId, v.id AS vehicleId, s.scheduledStartAt AS startAt, s.scheduledEndAt AS endAt
            FROM ScheduleVehicleAssignment a
            JOIN a.vehicle v JOIN a.movingSchedule s JOIN s.booking b
            WHERE a.status = :assigned
              AND b.status IN :activeStatuses
              AND s.fieldStage <> :releasedStage
              AND s.id <> :excludeScheduleId
              AND s.scheduledStartAt < :end
              AND s.scheduledEndAt > :start
            """)
    List<VehicleBusy> findBusy(@Param("start") LocalDateTime start,
                               @Param("end") LocalDateTime end,
                               @Param("excludeScheduleId") Integer excludeScheduleId,
                               @Param("assigned") AssignmentStatus assigned,
                               @Param("activeStatuses") Collection<BookingStatus> activeStatuses,
                               @Param("releasedStage") FieldStage releasedStage);

    default List<VehicleBusy> findBusy(LocalDateTime start, LocalDateTime end, Integer excludeScheduleId) {
        return findBusy(start, end, excludeScheduleId, AssignmentStatus.ASSIGNED, TripActivity.ACTIVE_BOOKING_STATUSES,
                TripActivity.RELEASED_STAGE);
    }

    /** Mã đơn của các chuyến còn giữ xe này và giao với [start, end) (để báo lỗi cụ thể). */
    @Query("""
            SELECT DISTINCT b.bookingCode FROM ScheduleVehicleAssignment a
            JOIN a.movingSchedule s JOIN s.booking b
            WHERE a.vehicle.id = :vehicleId
              AND a.status = :assigned
              AND b.status IN :activeStatuses
              AND s.fieldStage <> :releasedStage
              AND s.scheduledStartAt < :end
              AND s.scheduledEndAt > :start
            """)
    List<String> findActiveBookingCodesOfVehicle(@Param("vehicleId") Integer vehicleId,
                                                 @Param("start") LocalDateTime start,
                                                 @Param("end") LocalDateTime end,
                                                 @Param("assigned") AssignmentStatus assigned,
                                                 @Param("activeStatuses") Collection<BookingStatus> activeStatuses,
                                                 @Param("releasedStage") FieldStage releasedStage);

    default List<String> findActiveBookingCodesOfVehicle(Integer vehicleId, LocalDateTime start, LocalDateTime end) {
        return findActiveBookingCodesOfVehicle(vehicleId, start, end, AssignmentStatus.ASSIGNED,
                TripActivity.ACTIVE_BOOKING_STATUSES, TripActivity.RELEASED_STAGE);
    }

    /** Xe còn nằm trong một chuyến chưa xong nào đó (bất kể giờ): chặn ngừng dùng xe. */
    @Query("""
            SELECT COUNT(a) > 0 FROM ScheduleVehicleAssignment a
            JOIN a.movingSchedule s JOIN s.booking b
            WHERE a.vehicle.id = :vehicleId
              AND a.status = :assigned
              AND b.status IN :activeStatuses
              AND s.fieldStage <> :releasedStage
            """)
    boolean existsActiveTrip(@Param("vehicleId") Integer vehicleId,
                             @Param("assigned") AssignmentStatus assigned,
                             @Param("activeStatuses") Collection<BookingStatus> activeStatuses,
                             @Param("releasedStage") FieldStage releasedStage);

    default boolean hasActiveTrip(Integer vehicleId) {
        return existsActiveTrip(vehicleId, AssignmentStatus.ASSIGNED,
                TripActivity.ACTIVE_BOOKING_STATUSES, TripActivity.RELEASED_STAGE);
    }
}
