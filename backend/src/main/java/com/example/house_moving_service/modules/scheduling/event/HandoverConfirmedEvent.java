package com.example.house_moving_service.modules.scheduling.event;

/**
 * Phát khi khách xác nhận quyết toán (ghi moving_schedules.handover_confirmed_at, đơn → PENDING_PAYMENT_OR_CLAIM),
 * trong transaction xác nhận. Thanh toán (P-07) nghe để chuyển đơn COMPLETED ngay khi cọc đã đủ trả hết và không còn
 * chờ phiếu vật tư.
 */
public record HandoverConfirmedEvent(Integer bookingId, Long actorUserId) {
}
