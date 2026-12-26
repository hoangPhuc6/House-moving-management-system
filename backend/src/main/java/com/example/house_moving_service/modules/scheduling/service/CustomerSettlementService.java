package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.scheduling.dto.response.SettlementResponse;

/**
 * Khách xem và xác nhận quyết toán của đơn mình. Xác nhận một lần: có bản quyết toán đang chờ thì chấp nhận luôn bản đó,
 * ghi handover_confirmed_at, chuyến → HANDED_OVER, đơn → PENDING_PAYMENT_OR_CLAIM. Không đồng ý thì khách từ chối bản
 * quyết toán qua API báo giá; bản hiệu lực cũ vẫn giữ, Leader gửi lại.
 * Mọi hàm: đơn của người khác → ERR_BOOKING_FORBIDDEN; đơn chưa có chuyến → ERR_MOVING_SCHEDULE_NOT_FOUND.
 */
public interface CustomerSettlementService {

    SettlementResponse get(Integer bookingId, Long customerUserId);

    /**
     * Chuyến chưa ở ARRIVED → ERR_MOVING_INVALID_STATUS; Leader chưa gửi quyết toán → ERR_SETTLEMENT_NOT_SENT; khách
     * đã từ chối bản quyết toán mới nhất (chưa gửi lại) → ERR_SETTLEMENT_REJECTED; đồng hồ chờ còn chạy →
     * ERR_MOVING_WAIT_RUNNING.
     */
    SettlementResponse confirm(Integer bookingId, Long customerUserId);

    /**
     * Admin xác nhận thay khách đã nhận đồ nhưng không vào ứng dụng: cùng điều kiện như {@link #confirm}, không kiểm chủ
     * đơn. Người gọi đã bắt buộc lý do; nhật ký ghi tên Admin và lý do.
     */
    SettlementResponse confirmOnBehalf(Integer bookingId, String reason, Long adminUserId);
}
