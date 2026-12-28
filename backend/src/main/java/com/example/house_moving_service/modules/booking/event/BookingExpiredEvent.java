package com.example.house_moving_service.modules.booking.event;

/**
 * Phát ra trong transaction chuyển đơn sang EXPIRED (báo giá quá hạn mà chưa đủ cọc).
 * Nơi đang lắng nghe: thanh toán (BookingCancelledPaymentListener: trả lại tiền khách đã chuyển mà chưa đủ cọc).
 */
public record BookingExpiredEvent(Integer bookingId) {
}
