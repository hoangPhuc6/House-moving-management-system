package com.example.house_moving_service.modules.booking.event;

import com.example.house_moving_service.modules.booking.enums.CancelMode;

/**
 * Phát ra trong transaction hủy đơn (khách hủy, Điều phối / Admin hủy, Điều phối từ chối đơn thuê xe). Module khác lắng
 * nghe để dọn dữ liệu liên quan mà booking không phải phụ thuộc ngược vào các module đó.
 * Nơi đang lắng nghe: khảo sát (BookingCancelledSurveyListener), xếp lịch (BookingCancelledMovingListener),
 * kho (BookingCancelledInventoryListener).
 * TODO(M9): lắng nghe để tạo dòng hoàn cọc (REFUND, PENDING) theo cancelMode; cọc còn PENDING (chưa xác nhận) thì
 *  chuyển CANCELLED, nếu thực tế đã nhận tiền thì hoàn lại.
 *
 * @param cancelMode loại hủy để hoàn / giữ cọc; null = đơn chưa cọc
 */
public record BookingCancelledEvent(Integer bookingId, Long actorUserId, String reason, CancelMode cancelMode) {

    /** Hủy đơn chưa cọc (không có loại hủy). */
    public BookingCancelledEvent(Integer bookingId, Long actorUserId, String reason) {
        this(bookingId, actorUserId, reason, null);
    }
}
