package com.example.house_moving_service.modules.identity.repository;

import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StaffRepository extends JpaRepository<Staff, Long> {

    Optional<Staff> findByUserId(Long userId);

    // Nhân viên hợp lệ = hồ sơ staff ACTIVE + tài khoản đang hoạt động + có role cần kiểm tra (tra theo users.id)
    @Query("""
            SELECT COUNT(s) > 0 FROM Staff s JOIN s.user u JOIN u.roles r
            WHERE s.userId = :userId
              AND s.workStatus = com.example.house_moving_service.modules.identity.enums.StaffWorkStatus.ACTIVE
              AND u.isActive = true AND r.code = :roleCode
            """)
    boolean existsActiveByUserIdAndRole(@Param("userId") Long userId, @Param("roleCode") RoleCode roleCode);

    @Query("""
            SELECT DISTINCT s FROM Staff s JOIN FETCH s.user u JOIN u.roles r LEFT JOIN FETCH s.skills
            WHERE s.workStatus = com.example.house_moving_service.modules.identity.enums.StaffWorkStatus.ACTIVE
              AND u.isActive = true AND r.code = :roleCode
            ORDER BY s.fullName
            """)
    List<Staff> findAllActiveByRole(@Param("roleCode") RoleCode roleCode);

    boolean existsByStaffCode(String staffCode);

    /** Khóa tư vấn đến hết transaction để hai lần cấp mã nhân viên chạy lần lượt. Luôn trả 1. */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(8301)) AS locked", nativeQuery = true)
    Integer lockStaffCodeSequence();

    /** Số lớn nhất trong các mã dạng NV-xxx; chưa có thì 0. */
    @Query(value = """
            SELECT COALESCE(MAX(CAST(SUBSTRING(staff_code FROM 4) AS integer)), 0) FROM staff
            WHERE staff_code ~ '^NV-[0-9]{1,9}$'
            """, nativeQuery = true)
    int findMaxStaffCodeNumber();
}
