package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.scheduling.dto.response.MovingScheduleSnapshot;
import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Tra cứu chuyến vận chuyển dành cho module khác (inventory...) — tách khỏi các service API của scheduling để module
 * khác chỉ phụ thuộc đúng phần cần dùng. Mọi method ném ERR_MOVING_SCHEDULE_NOT_FOUND nếu chuyến không tồn tại
 * (trừ isAssigned).
 */
public interface MovingScheduleLookupService {

    /** Reference (proxy) tới chuyến để gắn quan hệ JPA. */
    MovingSchedule getReference(Integer scheduleId);

    MovingScheduleSnapshot getSnapshot(Integer scheduleId);

    /**
     * Khóa dòng chuyến (SELECT ... FOR UPDATE) đến hết transaction của người gọi rồi trả snapshot, để người gọi kiểm
     * tra trạng thái trước khi ghi (ví dụ xuất / hoàn kho). Phải gọi trong một transaction đang mở.
     */
    MovingScheduleSnapshot lockForUpdate(Integer scheduleId);

    /** Nhân viên (users.id) có phân công chưa CANCELLED trên chuyến không; chuyến không tồn tại thì false. */
    boolean isAssigned(Integer scheduleId, Long userId);

    /**
     * Phí chờ khách của chuyến thuộc đơn (moving_schedules.wait_fee, tính theo các lần chờ đã dừng); đơn chưa có chuyến
     * → 0. Thanh toán cuối (P-07) dùng cho công thức final_amount + wait_fee − cọc. Quyết toán và khách xác nhận đều
     * từ chối khi đồng hồ chờ còn chạy, nên sau khi khách xác nhận số này đã đủ.
     */
    BigDecimal findWaitFee(Integer bookingId);

    /**
     * Khách đã xác nhận quyết toán chưa (moving_schedules.handover_confirmed_at); đơn chưa có chuyến → false.
     * P-07 chỉ mở thanh toán FINAL khi true.
     */
    boolean isHandoverConfirmed(Integer bookingId);

    /** Giờ hẹn bắt đầu của chuyến thuộc đơn; đơn chưa có chuyến → rỗng. Không khóa dòng, chỉ để xem trước. */
    Optional<LocalDateTime> findScheduledStart(Integer bookingId);

    /**
     * Còn trong hạn khiếu nại không: đã xác nhận quyết toán và bây giờ chưa quá handover_confirmed_at +
     * pricing_settings.claim_window_hours. Chưa xác nhận / chưa có chuyến → false. Cho T-05.
     */
    boolean isWithinClaimWindow(Integer bookingId);

    /**
     * Hạn khiếu nại: handover_confirmed_at + pricing_settings.claim_window_hours. Chưa xác nhận quyết toán / chưa có
     * chuyến → rỗng. Cho T-05 hiện hạn cho khách và báo lỗi cụ thể.
     */
    Optional<LocalDateTime> findClaimDeadline(Integer bookingId);
}
