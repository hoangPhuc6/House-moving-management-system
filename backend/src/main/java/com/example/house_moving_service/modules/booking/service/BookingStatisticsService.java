package com.example.house_moving_service.modules.booking.service;

import com.example.house_moving_service.modules.booking.dto.response.ServiceUsage;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Số liệu đơn hàng chỉ đọc cho dashboard (M11). Mọi khoảng thời gian là [from, to) theo bookings.created_at. */
public interface BookingStatisticsService {

    /** Số đơn hiện tại theo từng trạng thái (mọi đơn, đủ mọi trạng thái, 0 khi không có). */
    Map<BookingStatus, Long> countByStatus();

    /** Số đơn tạo trong khoảng, theo trạng thái hiện tại của đơn (đủ mọi trạng thái). */
    Map<BookingStatus, Long> countCreatedByStatus(LocalDateTime from, LocalDateTime to);

    /**
     * Dịch vụ được chọn nhiều nhất trên các đơn tạo trong khoảng (bỏ đơn CANCELLED / EXPIRED), xếp theo số đơn giảm dần,
     * tối đa limit dòng.
     */
    List<ServiceUsage> topServices(LocalDateTime from, LocalDateTime to, int limit);
}
