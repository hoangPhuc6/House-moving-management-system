package com.example.house_moving_service.modules.booking.service;

import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import com.example.house_moving_service.modules.booking.enums.ActorRole;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;

/**
 * Ghi nhật ký hoạt động của đơn (booking_audit_logs), dùng chung cho mọi module. Vai trò người thao tác tự suy từ
 * tài khoản (xem {@link #resolveActorRole}); không có người thao tác thì là SYSTEM.
 */
public interface BookingAuditLogger {

    /** Ghi một thao tác không đổi trạng thái đơn, ví dụ phân người khảo sát, gửi báo giá. */
    BookingAuditLog log(Integer bookingId, Long actorUserId, String action, String detail);

    /** Ghi một thao tác có đổi trạng thái đơn, kèm trạng thái cũ và mới. */
    BookingAuditLog logStatusChange(Integer bookingId, Long actorUserId, String action, String detail,
                                    BookingStatus oldStatus, BookingStatus newStatus);

    /**
     * Vai trò của người thao tác: null → SYSTEM; có tài khoản thì lấy theo vai trò trong DB, nhiều vai trò thì ưu tiên
     * ADMIN &gt; COORDINATOR &gt; STAFF &gt; CUSTOMER. Tên vai trò cũ được chuyển: DISPATCHER → COORDINATOR,
     * MOVER → STAFF. Tài khoản không có vai trò nào thì coi là CUSTOMER.
     */
    ActorRole resolveActorRole(Long actorUserId);
}
