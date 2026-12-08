package com.example.house_moving_service.modules.voucher.repository;

import com.example.house_moving_service.modules.voucher.entity.Voucher;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Truy cập bảng vouchers. Các hàm đếm lượt đọc thẳng bảng bookings: lượt đã dùng = đơn có voucher_id này
 * và status khác CANCELLED / EXPIRED (đơn hủy, hết hạn tự trả lượt).
 */
public interface VoucherRepository extends JpaRepository<Voucher, Integer>, JpaSpecificationExecutor<Voucher> {

    Optional<Voucher> findByCode(String code);

    Optional<Voucher> findByCodeIgnoreCase(String code);

    Optional<Voucher> findByCodeAndIsActiveTrue(String code);

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, Integer id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Voucher v WHERE UPPER(v.code) = UPPER(:code)")
    Optional<Voucher> findByCodeWithLock(@Param("code") String code);

    @Query(value = """
            SELECT COUNT(*) FROM bookings
            WHERE voucher_id = :voucherId AND status NOT IN ('CANCELLED', 'EXPIRED')""", nativeQuery = true)
    long countUsed(@Param("voucherId") Integer voucherId);

    @Query(value = """
            SELECT COUNT(*) FROM bookings b
            JOIN customers c ON c.id = b.customer_id
            WHERE b.voucher_id = :voucherId AND c.user_id = :userId
              AND b.status NOT IN ('CANCELLED', 'EXPIRED')""", nativeQuery = true)
    long countUsedByCustomerUser(@Param("voucherId") Integer voucherId, @Param("userId") Long userId);

    @Query(value = """
            SELECT voucher_id AS voucherId, COUNT(*) AS used FROM bookings
            WHERE voucher_id IN (:voucherIds) AND status NOT IN ('CANCELLED', 'EXPIRED')
            GROUP BY voucher_id""", nativeQuery = true)
    List<VoucherUsageCount> countUsedByVoucherIds(@Param("voucherIds") Collection<Integer> voucherIds);

    /** Một dòng kết quả đếm lượt theo voucher. */
    interface VoucherUsageCount {
        Integer getVoucherId();

        Long getUsed();
    }
}
