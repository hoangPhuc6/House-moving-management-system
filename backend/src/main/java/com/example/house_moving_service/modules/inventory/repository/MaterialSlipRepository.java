package com.example.house_moving_service.modules.inventory.repository;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlip;
import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;

@Repository
public interface MaterialSlipRepository extends JpaRepository<MaterialSlip, Integer>,
        JpaSpecificationExecutor<MaterialSlip> {

    // Khóa phiếu của đơn (SELECT ... FOR UPDATE), bước đầu của thứ tự khóa M8: phiếu → hàng kho theo id tăng dần.
    // Mỗi đơn có tối đa một phiếu (booking_id UNIQUE)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM MaterialSlip s WHERE s.booking.id = :bookingId")
    Optional<MaterialSlip> findByBookingIdForUpdate(@Param("bookingId") Integer bookingId);

    /** Đơn của phiếu, đọc không nạp entity để người gọi khóa chuyến trước rồi mới khóa phiếu. */
    @Query("SELECT s.booking.id FROM MaterialSlip s WHERE s.id = :id")
    Optional<Integer> findBookingIdById(@Param("id") Integer id);

    // Khóa phiếu theo id, cùng thứ tự khóa như trên
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM MaterialSlip s WHERE s.id = :id")
    Optional<MaterialSlip> findByIdForUpdate(@Param("id") Integer id);

    @Query("SELECT s FROM MaterialSlip s JOIN FETCH s.booking WHERE s.id = :id")
    Optional<MaterialSlip> findWithBookingById(@Param("id") Integer id);

    @Query("SELECT s FROM MaterialSlip s JOIN FETCH s.booking WHERE s.booking.id = :bookingId")
    Optional<MaterialSlip> findWithBookingByBookingId(@Param("bookingId") Integer bookingId);

    boolean existsByBookingId(Integer bookingId);

    boolean existsByBookingIdAndStatus(Integer bookingId, MaterialSlipStatus status);

    // Đơn theo gói và trạng thái mà chưa có phiếu nào; chỉ đọc entity Booking (quan hệ JPA), không qua repository booking
    @Query(value = "SELECT b FROM Booking b WHERE b.serviceMode = :mode AND b.status IN :statuses "
            + "AND NOT EXISTS (SELECT 1 FROM MaterialSlip s WHERE s.booking = b)",
            countQuery = "SELECT count(b) FROM Booking b WHERE b.serviceMode = :mode AND b.status IN :statuses "
                    + "AND NOT EXISTS (SELECT 1 FROM MaterialSlip s WHERE s.booking = b)")
    Page<Booking> findBookingsWithoutSlip(@Param("mode") ServiceMode mode,
                                          @Param("statuses") Collection<BookingStatus> statuses,
                                          Pageable pageable);
}
