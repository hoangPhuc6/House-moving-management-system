package com.example.house_moving_service.modules.booking.service;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Điểm mở rộng để booking hỏi giờ chạy của chuyến mà không phụ thuộc module scheduling (scheduling đã phụ thuộc
 * booking): scheduling cài đặt.
 */
public interface TripScheduleGateway {

    /**
     * Khóa dòng chuyến của đơn (FOR UPDATE) tới hết transaction rồi trả giờ hẹn bắt đầu; đơn chưa có chuyến thì rỗng.
     * Hủy đơn gọi trước khi khóa đơn, giữ thứ tự khóa chuyến → đơn như các thao tác của Leader.
     */
    Optional<LocalDateTime> lockScheduledStart(Integer bookingId);
}
