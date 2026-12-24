package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.modules.payment.dto.request.RefundPayeeRequest;
import com.example.house_moving_service.modules.payment.dto.response.CancelPreviewResponse;
import com.example.house_moving_service.modules.payment.dto.response.CompensationPayout;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;
import com.example.house_moving_service.modules.payment.dto.response.RefundPayeeResponse;
import com.example.house_moving_service.modules.payment.entity.Payment;
import com.example.house_moving_service.modules.payment.enums.RefundReason;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** Tiền trả lại cho khách: lập phiếu chờ chuyển, tài khoản nhận, giới hạn số được hoàn. */
public interface RefundService {

    /** Lập phiếu REFUND chờ Admin chuyển tiền, ghi nhật ký đơn. */
    Payment createPending(Integer bookingId, BigDecimal amount, RefundReason reason, String note, Long actorUserId);

    /** Khiếu nại vừa được duyệt đền: lập phiếu chi bồi thường (mỗi khiếu nại một phiếu). */
    void createCompensation(Integer bookingId, Integer claimId, BigDecimal amount, Long actorUserId);

    /** Tình trạng phiếu chi của các khiếu nại; khiếu nại không có phiếu thì không có trong map. */
    Map<Integer, CompensationPayout> findCompensations(Collection<Integer> claimIds);

    /**
     * Khách đã trả dư overpaid cho đơn: hoàn phần tiền mặt, phần trả bằng cọc bảo lưu thì trả lại thành khoản bảo lưu.
     * Gọi lại nhiều lần chỉ lập phiếu cho phần chưa lập.
     */
    void settleOverpaid(Integer bookingId, BigDecimal overpaid, Long actorUserId);

    /**
     * Số còn hoàn tay được cho đơn = tiền thật đã nhận − cọc đã bảo lưu − các phiếu hoàn đang chờ hoặc đã chuyển (không
     * tính bồi thường), không âm.
     */
    BigDecimal refundable(Integer bookingId);

    /** Khách nhập / sửa tài khoản nhận tiền của phiếu hoàn chưa chuyển, chỉ phiếu của đơn mình. */
    PaymentResponse updatePayeeByCustomer(Integer paymentId, RefundPayeeRequest request, Long customerUserId);

    /** Nhân viên nhập giúp khách (khách đọc qua điện thoại). */
    PaymentResponse updatePayeeByStaff(Integer paymentId, RefundPayeeRequest request, Long staffUserId);

    /** Tài khoản khách dùng nhận tiền lần gần nhất, để điền sẵn. */
    Optional<RefundPayeeResponse> findLastPayee(Long customerUserId);

    /** Xem trước tiền cọc nếu Điều phối hủy đơn bây giờ. */
    CancelPreviewResponse previewCancel(Integer bookingId);
}
