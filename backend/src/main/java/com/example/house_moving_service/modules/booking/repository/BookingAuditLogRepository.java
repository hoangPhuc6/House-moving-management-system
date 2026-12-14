package com.example.house_moving_service.modules.booking.repository;

import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BookingAuditLogRepository extends JpaRepository<BookingAuditLog, Integer> {

    // Dòng thời gian của đơn theo thứ tự ghi. Không nạp sẵn người thao tác: entity tài khoản còn theo schema cũ,
    // chỉ nạp khi cần hiển thị tên
    List<BookingAuditLog> findAllByBookingIdOrderByCreatedAtAscIdAsc(Integer bookingId);

    /**
     * Mã vai trò (roles.code) của một tài khoản, đọc thẳng bằng SQL để không phụ thuộc enum vai trò trong code
     * (phần tài khoản còn đổi tên vai trò).
     */
    @Query(value = "SELECT r.code FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE ur.user_id = :userId",
            nativeQuery = true)
    List<String> findRoleCodesByUserId(@Param("userId") Long userId);
}
