package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.quotation.dto.response.TripNeeds;
import com.example.house_moving_service.modules.scheduling.dto.response.TripCapacity;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Khung giờ còn nhận thêm đơn được không. Khác với màn xếp đội (chỉ xem xe, người đã gán), ở đây đơn đã cọc chưa xếp
 * đội cũng tính là đang giữ xe và người. Chỉ đọc, không giữ chỗ: lúc gán vẫn kiểm lại từng xe, từng người.
 */
public interface TripCapacityService {

    /** Khung giờ [start, end). */
    record Window(LocalDateTime start, LocalDateTime end) {
    }

    /**
     * Chỗ còn của từng khung, cùng thứ tự với windows.
     *
     * @param excludeBookingId đơn đang xét: bỏ phần xe và người của chính nó; null = không bỏ đơn nào
     */
    List<TripCapacity> capacityOf(List<Window> windows, Integer excludeBookingId);

    /** Những gì còn thiếu nếu chuyến đi lúc start, rỗng = đủ. */
    List<String> findShortages(LocalDateTime start, TripNeeds needs, Integer excludeBookingId);

    /** Như trên cho nhiều giờ đi, cùng thứ tự với starts. */
    List<List<String>> findShortages(List<LocalDateTime> starts, TripNeeds needs, Integer excludeBookingId);
}
