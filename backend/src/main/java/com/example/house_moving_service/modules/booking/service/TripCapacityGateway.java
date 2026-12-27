package com.example.house_moving_service.modules.booking.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Điểm mở rộng để booking hỏi khung giờ còn đủ xe và người không, khi Điều phối duyệt đơn thuê xe (scheduling cài đặt,
 * vì scheduling đã phụ thuộc booking).
 */
public interface TripCapacityGateway {

    /**
     * Những gì còn thiếu trong [start, end), rỗng = đủ. Chỉ đọc, không giữ chỗ: tới lúc xếp đội vẫn kiểm lại.
     *
     * @param vehicles số xe cần theo id loại xe
     * @param workers  số người bốc vác khách thuê, đã gồm tài xế; mỗi xe luôn cần 1 tài xế
     */
    List<String> findShortages(LocalDateTime start, LocalDateTime end, Map<Integer, Integer> vehicles, int workers);
}
