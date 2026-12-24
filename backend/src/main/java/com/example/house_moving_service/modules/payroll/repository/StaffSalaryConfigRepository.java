package com.example.house_moving_service.modules.payroll.repository;

import com.example.house_moving_service.modules.payroll.entity.StaffSalaryConfig;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface StaffSalaryConfigRepository extends JpaRepository<StaffSalaryConfig, Integer> {

    /** Mọi mức lương, mới nhất trước. */
    @EntityGraph(attributePaths = "staff")
    List<StaffSalaryConfig> findAllByOrderByEffectiveMonthDesc();

    Optional<StaffSalaryConfig> findByStaffIdAndEffectiveMonth(Long staffId, LocalDate effectiveMonth);

    /** Mức đang áp dụng cho tháng. */
    Optional<StaffSalaryConfig> findFirstByStaffIdAndEffectiveMonthLessThanEqualOrderByEffectiveMonthDesc(
            Long staffId, LocalDate month);
}
