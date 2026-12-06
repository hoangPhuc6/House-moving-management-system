package com.example.house_moving_service.modules.booking.repository;

import com.example.house_moving_service.modules.booking.entity.BookingVoucher;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * Truy cập bảng booking_vouchers.
 *
 * @deprecated Schema mới bỏ bảng booking_vouchers: voucher áp trên báo giá (quotations.voucher_id). Phần đặt
 * đơn không còn đọc / ghi; còn giữ vì luồng voucher của phần báo giá đang dùng, xóa khi phần đó chuyển xong.
 */
@Deprecated
public interface BookingVoucherRepository extends JpaRepository<BookingVoucher, Integer> {

    @Query("SELECT COUNT(bv) FROM BookingVoucher bv WHERE bv.voucher.id = :voucherId")
    long countByVoucherId(@Param("voucherId") Integer voucherId);

    @Query("SELECT COUNT(bv) FROM BookingVoucher bv WHERE bv.voucher.id = :voucherId AND bv.booking.customer.userId = :customerId")
    long countByVoucherIdAndBooking_CustomerId(@Param("voucherId") Integer voucherId,
            @Param("customerId") Long customerId);

    List<BookingVoucher> findAllByBookingId(Integer bookingId);
}
