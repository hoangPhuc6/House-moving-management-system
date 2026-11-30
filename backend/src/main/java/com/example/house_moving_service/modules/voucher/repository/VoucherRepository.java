package com.example.house_moving_service.modules.voucher.repository;

import com.example.house_moving_service.modules.voucher.entity.Voucher;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Truy cập bảng vouchers.
 *
 * @deprecated Cần-làm giao phần đặt đơn xóa module voucher: schema mới không còn bảng vouchers, booking_vouchers
 * (giảm giá nằm trên báo giá). Phần đặt đơn đã thôi dùng. Còn giữ vì luồng voucher của báo giá (QuoteServiceImpl)
 * và engine giá cũ (PricingEngine) đang gọi; xóa cùng lúc phần báo giá chuyển sang QuotePricingService.
 */
@Deprecated(forRemoval = true)
public interface VoucherRepository extends JpaRepository<Voucher, Integer> {

    Optional<Voucher> findByCode(String code);

    Optional<Voucher> findByCodeIgnoreCase(String code);

    Optional<Voucher> findByCodeAndIsActiveTrue(String code);

    boolean existsByCode(String code);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT v FROM Voucher v WHERE UPPER(v.code) = UPPER(:code)")
    Optional<Voucher> findByCodeWithLock(@org.springframework.data.repository.query.Param("code") String code);
}
