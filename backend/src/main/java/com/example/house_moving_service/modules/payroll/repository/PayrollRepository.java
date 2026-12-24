package com.example.house_moving_service.modules.payroll.repository;

import com.example.house_moving_service.modules.payroll.entity.Payroll;
import com.example.house_moving_service.modules.payroll.enums.PayrollStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface PayrollRepository extends JpaRepository<Payroll, Integer> {

    /**
     * Khóa tư vấn đến hết transaction: các thao tác ghi lương (lập, sửa, duyệt, đổi mức lương) chạy lần lượt, để không
     * duyệt nhầm số đang được sửa. Gọi trước khi đọc bảng lương. Luôn trả 1.
     */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(8401)) AS locked", nativeQuery = true)
    Integer lockPayrolls();

    @EntityGraph(attributePaths = "staff")
    List<Payroll> findAllByPeriodMonthOrderByStaffStaffCodeAsc(LocalDate periodMonth);

    List<Payroll> findAllByStaffIdAndStatusAndPeriodMonthGreaterThanEqual(Long staffId, PayrollStatus status,
                                                                          LocalDate fromMonth);

    /** Bảng đã khóa số (đã duyệt / đã trả) mới nhất từ tháng fromMonth trở đi. */
    Optional<Payroll> findFirstByStaffIdAndStatusNotAndPeriodMonthGreaterThanEqualOrderByPeriodMonthDesc(
            Long staffId, PayrollStatus status, LocalDate fromMonth);

    /** Phiếu lương của tài khoản (users.id), không gồm bảng còn nháp, tháng mới nhất trước. */
    @EntityGraph(attributePaths = "staff")
    List<Payroll> findAllByStaffUserIdAndStatusNotOrderByPeriodMonthDesc(Long userId, PayrollStatus status);

    @EntityGraph(attributePaths = "staff")
    Optional<Payroll> findByIdAndStaffUserIdAndStatusNot(Integer id, Long userId, PayrollStatus status);
}
