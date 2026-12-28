package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.modules.payment.dto.request.FinalTransfer;
import com.example.house_moving_service.modules.payment.dto.response.FinalPaymentInfoResponse;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;
import com.example.house_moving_service.modules.payment.entity.Payment;
import com.example.house_moving_service.modules.payment.enums.PaymentMethod;

import java.math.BigDecimal;

/**
 * Thanh toán cuối (P-07). Số phải trả = bookings.final_amount + moving_schedules.wait_fee − cọc đã thu. Chỉ mở khi
 * đơn PENDING_PAYMENT_OR_CLAIM và khách đã xác nhận quyết toán (handover_confirmed_at). SePay báo
 * tiền về thì tự xác nhận; tiền mặt do Admin ghi thu.
 * Đơn → COMPLETED khi đã thu đủ và phiếu vật tư RETURNED (TRUCK_ONLY, hoặc đơn không xuất vật tư, thì không cần phiếu).
 * Mọi thao tác ghi khóa dòng đơn trước.
 */
public interface FinalPaymentService {

    /** Số phải trả, đã thu, còn lại, điều kiện hoàn tất; kèm QR cho số còn lại khi đã mở. */
    FinalPaymentInfoResponse getInfo(Integer bookingId);

    /**
     * Admin ghi thu (tiền mặt hoặc thấy tiền vào mà SePay chưa báo): phiếu FINAL SUCCESS. Chưa mở →
     * ERR_FINAL_PAYMENT_NOT_OPEN; đã thu đủ → ERR_FINAL_PAYMENT_ALREADY_PAID; vượt số còn lại →
     * ERR_FINAL_PAYMENT_EXCEEDED. Thu đủ thì xét chuyển đơn COMPLETED.
     */
    PaymentResponse recordFinal(Integer bookingId, BigDecimal amount, PaymentMethod method, String note, Long staffId);

    /**
     * Admin xác nhận một phiếu FINAL đang PENDING (khách tạo, hoặc webhook ghi). Không giới hạn số tiền vì tiền đã
     * vào; nhưng đơn đã thu đủ thì từ chối (ERR_FINAL_PAYMENT_ALREADY_PAID) để không xác nhận trùng.
     */
    PaymentResponse approvePendingFinal(Payment payment, Long staffId);

    /**
     * Webhook: đơn còn nợ thì phiếu FINAL SUCCESS và xét chuyển đơn COMPLETED. Chuyển thiếu thì khách chuyển tiếp số còn
     * lại, chuyển dư thì lập phiếu hoàn phần dư. Đơn đã thu đủ (chuyển trùng) hoặc chưa mở thanh toán thì lưu PENDING kèm
     * lý do chờ Admin. Mã giao dịch đã có thì trả phiếu cũ.
     */
    PaymentResponse recordTransfer(FinalTransfer transfer);

    /**
     * Chuyển đơn COMPLETED nếu đủ điều kiện (thu đủ, phiếu vật tư đã trả hoặc không cần); không đủ thì bỏ qua.
     * Gọi khi phiếu vật tư được kiểm nhận và khi khách xác nhận quyết toán.
     *
     * @return true nếu đơn vừa chuyển COMPLETED
     */
    boolean tryComplete(Integer bookingId, Long actorUserId);
}
