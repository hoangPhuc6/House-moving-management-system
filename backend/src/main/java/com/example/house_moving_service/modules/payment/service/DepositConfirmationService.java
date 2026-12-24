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
     * Nhận được khi đơn đang SURVEYED_PENDING_CONFIRM, có báo giá chờ cọc và số tiền ≥ deposit_required. Không đủ điều
     * kiện (đơn đã EXPIRED / hủy, chuyển thiếu...): strict thì báo ERR_DEPOSIT_NOT_ACCEPTABLE, không thì lưu phiếu
     * DEPOSIT PENDING kèm lý do để Admin quyết định (xác nhận hoặc từ chối rồi hoàn tiền).
     */
    PaymentResponse confirmDeposit(DepositReceipt receipt);

    /**
     * Chốt cọc chỉ bằng các khoản bảo lưu khách đã chọn cho đơn (tổng ≥ deposit_required), không có tiền mới. Không đủ
     * điều kiện → ERR_DEPOSIT_NOT_ACCEPTABLE.
     */
    void confirmByCredit(Integer bookingId, Long customerUserId);

    /**
     * Admin xác nhận một phiếu DEPOSIT đang PENDING (ví dụ khách chuyển thiếu mà Admin đồng ý nhận). Không kiểm số
     * tiền vì Admin đã quyết định; đơn phải còn chờ cọc, không thì ERR_DEPOSIT_NOT_ACCEPTABLE.
     */
    PaymentResponse approvePendingDeposit(Payment payment, Long staffId);
}
