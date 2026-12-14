package com.example.house_moving_service.modules.payment.repository;

import com.example.house_moving_service.modules.payment.entity.Payment;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Integer>, JpaSpecificationExecutor<Payment> {

    List<Payment> findAllByBookingId(Integer bookingId);

    List<Payment> findAllByBookingIdOrderByCreatedAtDesc(Integer bookingId);

    Optional<Payment> findByTransactionCode(String transactionCode);

    /** Tổng tiền các phiếu của đơn theo loại và trạng thái; không có phiếu nào thì 0. */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p "
            + "WHERE p.booking.id = :bookingId AND p.paymentType = :type AND p.status = :status")
    BigDecimal sumAmount(@Param("bookingId") Integer bookingId, @Param("type") PaymentType type,
                         @Param("status") PaymentStatus status);
}
