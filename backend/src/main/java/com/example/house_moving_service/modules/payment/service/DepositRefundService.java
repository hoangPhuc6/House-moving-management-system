package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.modules.booking.enums.CancelMode;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;

import java.util.List;

/**
 * Hoàn / giữ cọc khi đơn bị hủy (P-08), chạy trong transaction hủy đơn (nghe BookingCancelledEvent).
 * <ul>
 *   <li>Cọc đã thu (DEPOSIT SUCCESS) xử lý theo cancel_mode: REFUND_FULL hoàn hết, REFUND_PARTIAL giữ
 *       customer_fault_forfeit_percent %, FORFEIT mất cọc. Có tiền hoàn thì tạo phiếu REFUND PENDING; Admin chuyển
 *       tiền cho khách rồi xác nhận phiếu (SUCCESS) qua API xác nhận thanh toán.</li>
 *   <li>Phiếu DEPOSIT còn PENDING chuyển CANCELLED. Phiếu PENDING do SePay ghi (tiền đã vào tài khoản nhưng chưa được
 *       nhận làm cọc) thì hoàn đủ số đó, không áp cancel_mode vì chưa phải là cọc.</li>
 * </ul>
 * Đơn đã có phiếu REFUND (chưa FAILED / CANCELLED) thì không tạo thêm.
 */
public interface DepositRefundService {

    /** @return các phiếu REFUND vừa tạo (rỗng nếu không có gì để hoàn) */
    List<PaymentResponse> settleOnCancel(Integer bookingId, CancelMode cancelMode, Long actorUserId, String reason);

    /** Báo giá hết hạn mà khách mới chuyển một phần cọc: hủy các phiếu chờ, lập một phiếu REFUND trả lại đủ số đó. */
    void returnOnExpire(Integer bookingId);
}
