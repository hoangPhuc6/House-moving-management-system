package com.example.house_moving_service.modules.inventory.repository;

import com.example.house_moving_service.modules.inventory.entity.MaterialSlip;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface MaterialSlipRepository extends JpaRepository<MaterialSlip, Integer> {

    // Khóa phiếu của đơn (SELECT ... FOR UPDATE), bước đầu của thứ tự khóa M8: phiếu → hàng kho theo id tăng dần.
    // Mỗi đơn có tối đa một phiếu (booking_id UNIQUE)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM MaterialSlip s WHERE s.booking.id = :bookingId")
    Optional<MaterialSlip> findByBookingIdForUpdate(@Param("bookingId") Integer bookingId);
}
