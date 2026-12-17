package com.example.house_moving_service.modules.scheduling.repository;

import com.example.house_moving_service.modules.scheduling.entity.VehicleIncident;
import com.example.house_moving_service.modules.scheduling.enums.IncidentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VehicleIncidentRepository extends JpaRepository<VehicleIncident, Integer>,
        JpaSpecificationExecutor<VehicleIncident> {

    // Khóa dòng sự cố đến hết transaction: hai điều phối viên không cùng xử lý một sự cố
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM VehicleIncident i WHERE i.id = :id")
    Optional<VehicleIncident> findByIdForUpdate(@Param("id") Integer id);

    // Id chuyến của sự cố (không nạp entity)
    @Query("SELECT i.movingSchedule.id FROM VehicleIncident i WHERE i.id = :id")
    Optional<Integer> findScheduleIdById(@Param("id") Integer id);

    // Sự cố của chuyến, kèm xe, mới nhất trước
    @Query("""
            SELECT i FROM VehicleIncident i
            JOIN FETCH i.vehicle
            LEFT JOIN FETCH i.replacementVehicle
            LEFT JOIN FETCH i.replacementDriver
            WHERE i.movingSchedule.id = :scheduleId
            ORDER BY i.reportedAt DESC, i.id DESC
            """)
    List<VehicleIncident> findAllOfSchedule(@Param("scheduleId") Integer scheduleId);

    // Còn sự cố chưa xử lý của xe này trên chuyến không (chặn báo trùng)
    boolean existsByMovingScheduleIdAndVehicleIdAndStatus(Integer scheduleId, Integer vehicleId, IncidentStatus status);
}
