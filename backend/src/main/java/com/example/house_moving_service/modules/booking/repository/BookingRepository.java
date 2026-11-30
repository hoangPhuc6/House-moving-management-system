package com.example.house_moving_service.modules.booking.repository;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Integer>, JpaSpecificationExecutor<Booking> {

    Optional<Booking> findByBookingCode(String bookingCode);

    boolean existsByBookingCode(String bookingCode);

    @EntityGraph(attributePaths = { "route" })
    @Query("SELECT b FROM Booking b WHERE b.customer.id = :customerId")
    Page<Booking> findAllByCustomerId(@Param("customerId") Long customerId, Pageable pageable);

    @EntityGraph(attributePaths = { "route" })
    @Query("SELECT b FROM Booking b WHERE b.customer.id = :customerId AND b.status = :status")
    Page<Booking> findAllByCustomerIdAndStatus(
            @Param("customerId") Long customerId,
            @Param("status") BookingStatus status,
            Pageable pageable);

    @Query("SELECT b FROM Booking b WHERE b.id = :id AND b.customer.id = :customerId")
    Optional<Booking> findByIdAndCustomerId(@Param("id") Integer id, @Param("customerId") Long customerId);

    // Khóa dòng (SELECT ... FOR UPDATE) đến hết transaction để hai thao tác đổi trạng thái không ghi đè nhau
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b WHERE b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Integer id);

    /**
     * Khóa tư vấn (advisory lock) của PostgreSQL theo khóa số, giữ đến hết transaction đang chạy: các lần cấp mã
     * đơn chạy lần lượt, đơn sau chỉ đọc số lớn nhất khi đơn trước đã lưu xong. Luôn trả 1.
     */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(:key)) AS locked", nativeQuery = true)
    Integer lockAdvisory(@Param("key") long key);

    /**
     * Số thứ tự lớn nhất của các mã đơn có tiền tố cho trước (ví dụ "BK-2026-" → 37 nếu đã có "BK-2026-0037");
     * so theo số chứ không theo chuỗi (10000 lớn hơn 9999); bỏ qua mã không đúng dạng. Chưa có mã nào → 0.
     */
    @Query(value = """
            SELECT COALESCE(MAX(CAST(SUBSTRING(booking_code FROM :prefixLength + 1) AS integer)), 0)
            FROM bookings
            WHERE booking_code LIKE CONCAT(:prefix, '%')
              AND SUBSTRING(booking_code FROM :prefixLength + 1) ~ '^[0-9]{1,9}$'
            """, nativeQuery = true)
    int findMaxCodeSequence(@Param("prefix") String prefix, @Param("prefixLength") int prefixLength);
}
