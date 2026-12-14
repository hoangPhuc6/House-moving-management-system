package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.modules.payment.dto.request.CreatePaymentRequest;
import com.example.house_moving_service.modules.payment.dto.response.DepositInfoResponse;
import com.example.house_moving_service.modules.payment.dto.response.FinalPaymentInfoResponse;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;

import java.util.List;

/**
 * Service xử lý các nghiệp vụ thanh toán dành cho Khách hàng (Client).
 */
public interface PaymentService {

    /**
     * Khởi tạo giao dịch thanh toán mới (đặt cọc, từng phần hoặc quyết toán).
     *
     * @param request Thông tin yêu cầu thanh toán
     * @param userId  ID của tài khoản khách hàng thực hiện
     * @return Thông tin giao dịch thanh toán (kèm link URL nếu là cổng online)
     */
    PaymentResponse createPayment(CreatePaymentRequest request, Long userId);

    /**
     * Lấy toàn bộ lịch sử thanh toán của một đơn hàng thuộc quyền sở hữu của khách hàng.
     *
     * @param bookingId ID của đơn hàng
     * @param userId    ID của tài khoản khách hàng
     * @return Danh sách các giao dịch thanh toán của đơn
     */
    List<PaymentResponse> getPaymentsByBookingId(Integer bookingId, Long userId);

    /**
     * Xem thông tin chi tiết một giao dịch thanh toán cụ thể của khách hàng.
     *
     * @param id     ID của giao dịch thanh toán
     * @param userId ID của tài khoản khách hàng
     * @return Chi tiết giao dịch thanh toán
     */
    PaymentResponse getPaymentDetail(Integer id, Long userId);

    /**
     * Khách hàng hủy một yêu cầu thanh toán khi giao dịch còn ở trạng thái PENDING.
     *
     * @param id     ID của giao dịch thanh toán
     * @param userId ID của tài khoản khách hàng
     * @return Chi tiết giao dịch thanh toán sau khi hủy
     */
    PaymentResponse cancelPayment(Integer id, Long userId);

    /**
     * Thông tin chuyển cọc qua QR cho chủ đơn (P-06): số cọc của báo giá chờ cọc, nội dung chuyển khoản (mã đơn bỏ
     * dấu gạch), link ảnh QR. Khách chuyển tiền là chấp nhận báo giá, SePay báo về thì hệ thống tự xác nhận.
     * Đơn không ở SURVEYED_PENDING_CONFIRM hoặc không có báo giá chờ cọc → ERR_DEPOSIT_NOT_AVAILABLE.
     */
    DepositInfoResponse getDepositInfo(Integer bookingId, Long userId);

    /**
     * Thanh toán cuối của chủ đơn (P-07): số còn phải trả = final_amount + wait_fee − cọc đã thu − đã thanh toán cuối,
     * kèm QR khi đã mở (khách đã xác nhận quyết toán). Tiền SePay báo về được ghi chờ Admin xác nhận.
     */
    FinalPaymentInfoResponse getFinalPaymentInfo(Integer bookingId, Long userId);
}

