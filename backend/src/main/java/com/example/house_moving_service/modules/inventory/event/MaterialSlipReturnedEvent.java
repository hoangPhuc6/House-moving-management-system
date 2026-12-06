package com.example.house_moving_service.modules.inventory.event;

/**
 * Phát khi Admin kiểm nhận phiếu vật tư (RETURN_PENDING → RETURNED), trong transaction kiểm nhận. Module thanh toán
 * (P-07) có thể nghe để xét chuyển đơn COMPLETED; hoặc tự hỏi MaterialSlipLookupService#isSlipReturned.
 */
public record MaterialSlipReturnedEvent(Integer bookingId, Integer slipId, Long actorUserId) {
}
