package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.scheduling.dto.response.CustomerMovingHistoryResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.ManagementMovingHistoryResponse;

/**
 * Đọc chuyến vận chuyển (mỗi đơn tối đa một chuyến) và sự cố xe của một đơn. Phía khách chỉ chủ đơn xem được
 * (ERR_BOOKING_FORBIDDEN), không thấy ghi chú tự do hay id nhân viên. Đơn không tồn tại → ERR_BOOKING_NOT_FOUND.
 * Đơn chưa xếp lịch thì trip = null.
 */
public interface MovingHistoryService {

    CustomerMovingHistoryResponse getCustomerHistory(Integer bookingId, Long customerUserId);

    // Đầy đủ cho ADMIN / COORDINATOR: nhật ký gốc, mọi phân công và xe (kể cả đã hủy), mọi sự cố xe
    ManagementMovingHistoryResponse getManagementHistory(Integer bookingId);
}
