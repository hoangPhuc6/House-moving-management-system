package com.example.house_moving_service.modules.scheduling.repository;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.scheduling.entity.Vehicle;
import com.example.house_moving_service.modules.scheduling.enums.AssignmentStatus;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.enums.VehicleStatus;
import com.example.house_moving_service.modules.scheduling.helper.TripActivity;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface VehicleRepository extends JpaRepository<Vehicle, Integer>, JpaSpecificationExecutor<Vehicle> {

    @EntityGraph(attributePaths = "vehicleType")
    Optional<Vehicle> findWithTypeById(Integer id);

    boolean existsByLicensePlateIgnoreCase(String licensePlate);

    boolean existsByLicensePlateIgnoreCaseAndIdNot(String licensePlate, Integer id);

    long countByVehicleTypeId(Integer vehicleTypeId);

    // Số xe theo từng loại, dùng cho danh sách loại xe
    @Query("SELECT v.vehicleType.id AS vehicleTypeId, COUNT(v) AS total FROM Vehicle v GROUP BY v.vehicleType.id")
    List<VehicleCountByType> countGroupByType();

    interface VehicleCountByType {
        Integer getVehicleTypeId();

        Long getTotal();
    }

    /**
     * Xe ACTIVE rảnh trong [start, end): không ở chuyến nào khác còn giữ xe (cùng điều kiện với
     * ScheduleVehicleAssignmentRepository#findConflictingVehicleIds) và không có lịch nghỉ giao với
     * [fromDate, toDate]; kèm loại xe, xe nhỏ trước.
     */
    @Query("""
            SELECT v FROM Vehicle v JOIN FETCH v.vehicleType t
            WHERE v.status = :activeVehicle
              AND NOT EXISTS (
                  SELECT 1 FROM ScheduleVehicleAssignment a JOIN a.movingSchedule s JOIN s.booking b
                  WHERE a.vehicle = v
                    AND a.status = :assigned
                    AND b.status IN :activeStatuses
                    AND s.fieldStage <> :releasedStage
                    AND s.id <> :excludeScheduleId
                    AND s.scheduledStartAt < :end
                    AND s.scheduledEndAt > :start)
              AND NOT EXISTS (
                  SELECT 1 FROM ResourceDowntime d
                  WHERE d.vehicle = v
                    AND d.fromDate <= :toDate
                    AND d.toDate >= :fromDate)
            ORDER BY t.capacityTons ASC, v.licensePlate ASC
            """)
    List<Vehicle> findAvailable(@Param("start") LocalDateTime start,
                                @Param("end") LocalDateTime end,
                                @Param("fromDate") LocalDate fromDate,
                                @Param("toDate") LocalDate toDate,
                                @Param("excludeScheduleId") Integer excludeScheduleId,
                                @Param("activeVehicle") VehicleStatus activeVehicle,
                                @Param("assigned") AssignmentStatus assigned,
                                @Param("activeStatuses") Collection<BookingStatus> activeStatuses,
                                @Param("releasedStage") FieldStage releasedStage);

    default List<Vehicle> findAvailable(LocalDateTime start, LocalDateTime end, Integer excludeScheduleId) {
        return findAvailable(start, end, TripActivity.firstDay(start), TripActivity.lastDay(end), excludeScheduleId,
                VehicleStatus.ACTIVE, AssignmentStatus.ASSIGNED, TripActivity.ACTIVE_BOOKING_STATUSES,
                TripActivity.RELEASED_STAGE);
    }
}
