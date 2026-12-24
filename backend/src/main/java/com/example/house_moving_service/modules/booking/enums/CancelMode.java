package com.example.house_moving_service.modules.booking.enums;

/**
 * Cách xử lý tiền cọc khi đơn bị hủy (bookings.cancel_mode). Để trống khi đơn hủy lúc chưa cọc.
 * Phần tiền hoàn (dòng payments loại REFUND) do phần thanh toán làm.
 */
public enum CancelMode {
    /** Hoàn toàn bộ cọc: hủy còn ≥ reschedule_lock_hours trước giờ đi, hoặc công ty hủy. */
    REFUND_FULL,
    /** Hoàn một phần: khách khai sai mà không đồng ý giá mới, giữ lại customer_fault_forfeit_percent % cọc. */
    REFUND_PARTIAL,
    /** Mất cọc: khách hủy dưới reschedule_lock_hours trước giờ đi. */
    FORFEIT,
    /** Hủy sát giờ nhưng khách chọn bảo lưu cọc cho đơn sau (hạn 3 tháng) thay vì mất cọc. */
    HOLD
}
