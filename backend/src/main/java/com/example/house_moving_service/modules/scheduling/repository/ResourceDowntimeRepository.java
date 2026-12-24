package com.example.house_moving_service.modules.scheduling.repository;

import com.example.house_moving_service.modules.scheduling.entity.ResourceDowntime;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Mọi hàm "giao với khoảng ngày" so theo cả hai đầu: fromDate <= toDate truyền vào và toDate >= fromDate truyền vào. */
@Repository
public interface ResourceDowntimeRepository extends JpaRepository<ResourceDowntime, Integer>,
        JpaSpecificationExecutor<ResourceDowntime> {

    @EntityGraph(attributePaths = {"vehicle", "staff"})
    Optional<ResourceDowntime> findWithResourceById(Integer id);

    /** Xe trong vehicleIds có lịch nghỉ giao với [fromDate, toDate]. */
    @Query("""
            SELECT DISTINCT d.vehicle.id FROM ResourceDowntime d
            WHERE d.vehicle.id IN :vehicleIds AND d.fromDate <= :toDate AND d.toDate >= :fromDate
            """)
    List<Integer> findDownVehicleIds(@Param("vehicleIds") Collection<Integer> vehicleIds,
                                     @Param("fromDate") LocalDate fromDate,
                                     @Param("toDate") LocalDate toDate);

    /** Nhân viên (staff.id) trong staffIds có lịch nghỉ giao với [fromDate, toDate]. */
    @Query("""
            SELECT DISTINCT d.staff.id FROM ResourceDowntime d
            WHERE d.staff.id IN :staffIds AND d.fromDate <= :toDate AND d.toDate >= :fromDate
            """)
    List<Long> findDownStaffIds(@Param("staffIds") Collection<Long> staffIds,
                                @Param("fromDate") LocalDate fromDate,
                                @Param("toDate") LocalDate toDate);

    /** Tài khoản (users.id) có lịch nghỉ giao với [fromDate, toDate] không. */
    @Query("""
            SELECT COUNT(d) > 0 FROM ResourceDowntime d
            WHERE d.staff.userId = :userId AND d.fromDate <= :toDate AND d.toDate >= :fromDate
            """)
    boolean existsForStaffUser(@Param("userId") Long userId,
                               @Param("fromDate") LocalDate fromDate,
                               @Param("toDate") LocalDate toDate);

    /** Lịch nghỉ của một nhân viên (staff.id) giao với [fromDate, toDate], sớm nhất trước. */
    @Query("""
            SELECT d FROM ResourceDowntime d
            WHERE d.staff.id = :staffId AND d.fromDate <= :toDate AND d.toDate >= :fromDate
            ORDER BY d.fromDate, d.id
            """)
    List<ResourceDowntime> findAllOfStaff(@Param("staffId") Long staffId,
                                          @Param("fromDate") LocalDate fromDate,
                                          @Param("toDate") LocalDate toDate);
}
