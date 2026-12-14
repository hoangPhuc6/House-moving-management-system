package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.payment.dto.request.ConfirmPaymentRequest;
import com.example.house_moving_service.modules.payment.dto.request.CreatePaymentRequest;
import com.example.house_moving_service.modules.payment.dto.request.PaymentFilterRequest;
import com.example.house_moving_service.modules.payment.dto.response.BookingCollectionResponse;
import com.example.house_moving_service.modules.payment.dto.response.FinalPaymentInfoResponse;
import com.example.house_moving_service.modules.payment.dto.response.ReceivableResponse;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;
import com.example.house_moving_service.modules.payment.dto.response.PaymentSummaryResponse;
import org.springframework.data.domain.Pageable;

import java.util.List;

/**
 * Service xử lý các nghiệp vụ quản lý thanh toán dành cho Quản trị viên & Điều phối viên / Kế toán.
 */
public interface PaymentManagementService {

    /**
     * Tìm kiếm và lọc danh sách giao dịch thanh toán toàn hệ thống với phân trang đa tiêu chí.
     */
    PageResponse<PaymentSummaryResponse> searchPayments(PaymentFilterRequest filter, Pageable pageable);

    /**
     * Xem thông tin chi tiết một giao dịch thanh toán bất kỳ theo ID.
     */
    PaymentResponse getPaymentDetail(Integer id);

    /**
     * Lấy toàn bộ danh sách giao dịch thanh toán của một đơn hàng cụ thể.
     */
    List<PaymentResponse> getPaymentsByBookingId(Integer bookingId);

    /**
     * Thanh toán cuối của đơn (P-07): số phải trả = final_amount + wait_fee − cọc đã thu, đã thu, còn lại, đã mở chưa,
     * còn chờ phiếu vật tư không.
     */
    FinalPaymentInfoResponse getFinalPaymentInfo(Integer bookingId);

    /**
     * Công nợ (P-09): đơn PENDING_PAYMENT_OR_CLAIM đã có giá chốt mà còn phải thu > 0 (cùng công thức P-07). Nợ lâu
     * nhất lên trước. keyword lọc theo mã đơn, tên hoặc số điện thoại liên hệ (không phân biệt hoa thường).
     */
    PageResponse<ReceivableResponse> searchReceivables(String keyword, Pageable pageable);

    /** Tổng đã thu của đơn (P-09): cọc, thanh toán cuối, đã hoàn, thực giữ. Đơn không tồn tại → ERR_BOOKING_NOT_FOUND. */
    BookingCollectionResponse getCollection(Integer bookingId);

    /**
     * Xác nhận giao dịch thanh toán thủ công (CASH, BANK_TRANSFER) thành công. Phiếu FINAL: chỉ khi đã mở thanh toán
     * cuối và đơn chưa thu đủ; thu đủ thì đơn chuyển COMPLETED nếu phiếu vật tư đã trả kho (TRUCK_ONLY không cần).
     */
    PaymentResponse confirmPayment(Integer id, ConfirmPaymentRequest request, Long staffId);

    /**
     * Từ chối hoặc đánh dấu giao dịch thanh toán thất bại (FAILED).
     */
    PaymentResponse rejectPayment(Integer id, String reason, Long staffId);

    /**
     * Lập phiếu thu thanh toán thủ công / thanh toán trực tiếp tại quầy từ khách hàng. FINAL: phải đã mở thanh toán
     * cuối, không vượt số còn phải thu.
     */
    PaymentResponse recordManualPayment(CreatePaymentRequest request, Long staffId);

    /**
     * Khởi tạo giao dịch hoàn tiền (REFUND) cho khách hàng.
     */
    PaymentResponse createRefund(CreatePaymentRequest request, Long staffId);
}

