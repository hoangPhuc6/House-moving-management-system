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

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Integer>, JpaSpecificationExecutor<Booking> {

    Optional<Booking> findByBookingCode(String bookingCode);

    boolean existsByBookingCode(String bookingCode);

    /** Mã các đơn của tài khoản khách (users.id) đang ở một trong các trạng thái, cũ nhất trước. */
    @Query("SELECT b.bookingCode FROM Booking b WHERE b.customer.userId = :customerUserId AND b.status IN :statuses ORDER BY b.id")
    List<String> findCodesByCustomerUserIdAndStatusIn(@Param("customerUserId") Long customerUserId,
                                                      @Param("statuses") Collection<BookingStatus> statuses);

    @EntityGraph(attributePaths = { "route" })
    // Đơn của tài khoản khách (users.id); bookings.customer_id → customers.id nên so qua customers.user_id
    @Query("SELECT b FROM Booking b WHERE b.customer.userId = :customerUserId")
    Page<Booking> findAllByCustomerUserId(@Param("customerUserId") Long customerUserId, Pageable pageable);

    @EntityGraph(attributePaths = { "route" })
    @Query("SELECT b FROM Booking b WHERE b.customer.userId = :customerUserId AND b.status = :status")
    Page<Booking> findAllByCustomerUserIdAndStatus(
            @Param("customerUserId") Long customerUserId,
            @Param("status") BookingStatus status,
            Pageable pageable);

    @Query("SELECT b FROM Booking b WHERE b.id = :id AND b.customer.userId = :customerUserId")
    Optional<Booking> findByIdAndCustomerUserId(@Param("id") Integer id, @Param("customerUserId") Long customerUserId);

    // Khóa dòng (SELECT ... FOR UPDATE) đến hết transaction để hai thao tác đổi trạng thái không ghi đè nhau
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b WHERE b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Integer id);

    /**
     * Khóa tư vấn (advisory lock) của PostgreSQL theo khóa số, giữ đến hết transaction đang chạy: các lần cấp mã
     * đơn chạy lần lượt, đơn sau chỉ đọc số lớn nhất khi đơn trước đã lưu xong. Luôn trả 1.
     */
    /** Tên chủ tài khoản đặt đơn: bookings.customer_id → customers.user_id → users.full_name. */
    @Query(value = """
            SELECT u.full_name FROM bookings b
            JOIN customers c ON c.id = b.customer_id
            JOIN users u ON u.id = c.user_id
            WHERE b.id = :bookingId
            """, nativeQuery = true)
    Optional<String> findCustomerAccountName(@Param("bookingId") Integer bookingId);

    /** Tài khoản đặt đơn: users.id và họ tên. */
    interface CustomerAccountView {
        Long getUserId();

        String getFullName();
    }

    /**
     * Tài khoản đặt đơn (bookings.customer_id → customers.user_id → users), đọc bằng SQL để không phụ thuộc entity
     * tài khoản: bảng customers có id riêng, khác users.id.
     */
    @Query(value = """
            SELECT u.id AS "userId", u.full_name AS "fullName" FROM bookings b
            JOIN customers c ON c.id = b.customer_id
            JOIN users u ON u.id = c.user_id
            WHERE b.id = :bookingId
            """, nativeQuery = true)
    Optional<CustomerAccountView> findCustomerAccount(@Param("bookingId") Integer bookingId);

    /** Một dòng (id, họ tên) của bảng users. */
    interface UserNameView {
        Long getId();

        String getFullName();
    }

    /** Họ tên các tài khoản theo users.id (đọc bằng SQL, không qua entity tài khoản). */
    @Query(value = "SELECT id AS \"id\", full_name AS \"fullName\" FROM users WHERE id IN (:ids)", nativeQuery = true)
    List<UserNameView> findUserNames(@Param("ids") Collection<Long> ids);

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
