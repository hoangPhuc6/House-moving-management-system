package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.modules.payment.dto.request.DepositReceipt;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;
import com.example.house_moving_service.modules.payment.entity.Payment;

/**
 * Xác nhận cọc (P-06), dùng chung cho webhook SePay và Admin xác nhận tay. Trong một transaction: phiếu DEPOSIT
 * SUCCESS, báo giá chờ cọc → ACCEPTED, ghi bookings.final_amount, đơn → QUOTED_PENDING_SCHEDULE.
 */
public interface DepositConfirmationService {

    /**
     * Ghi một khoản cọc đã nhận. Đơn được khóa dòng trong lúc xử lý; transactionCode đã có thì trả phiếu cũ, không
     * ghi lại (SePay gửi lại webhook).
     * Nhận được khi đơn đang SURVEYED_PENDING_CONFIRM, có báo giá chờ cọc và số tiền, cộng các lần chuyển trước còn chờ
     * và cọc bảo lưu đang dùng, ≥ deposit_required. Chuyển thiếu: lưu phiếu PENDING chờ khách chuyển nốt, lần chuyển làm
     * đủ tổng sẽ chốt cọc cho cả các phiếu trước. Không nhận được (đơn đã EXPIRED / hủy...): lưu PENDING kèm lý do để
     * Admin quyết định. strict thì cả hai trường hợp đều báo ERR_DEPOSIT_NOT_ACCEPTABLE, không lưu phiếu.
     */
    PaymentResponse confirmDeposit(DepositReceipt receipt);

    /**
     * Chốt cọc bằng các khoản bảo lưu khách đã chọn và tiền khách đã chuyển trước còn chờ (tổng ≥ deposit_required),
     * không có tiền mới. Không đủ điều kiện → ERR_DEPOSIT_NOT_ACCEPTABLE.
     */
    void confirmByCredit(Integer bookingId, Long customerUserId);

    /**
     * Admin xác nhận một phiếu DEPOSIT đang PENDING (ví dụ khách chuyển thiếu mà Admin đồng ý nhận), kèm các lần
     * chuyển khác của đơn còn chờ. Không kiểm số tiền vì Admin đã quyết định; đơn phải còn chờ cọc, không thì ERR_DEPOSIT_NOT_ACCEPTABLE.
     */
    PaymentResponse approvePendingDeposit(Payment payment, Long staffId);
}
