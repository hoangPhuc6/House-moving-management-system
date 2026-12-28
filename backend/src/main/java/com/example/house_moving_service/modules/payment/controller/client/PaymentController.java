package com.example.house_moving_service.modules.payment.controller.client;

import com.example.house_moving_service.modules.payment.dto.response.ApplyDepositCreditResponse;
import com.example.house_moving_service.modules.payment.dto.response.DepositCreditResponse;
import com.example.house_moving_service.modules.payment.service.DepositCreditService;
import org.springframework.web.bind.annotation.DeleteMapping;
import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.payment.dto.request.CreatePaymentRequest;
import com.example.house_moving_service.modules.payment.dto.request.RefundPayeeRequest;
import com.example.house_moving_service.modules.payment.dto.response.DepositInfoResponse;
import com.example.house_moving_service.modules.payment.dto.response.FinalPaymentInfoResponse;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;
import com.example.house_moving_service.modules.payment.dto.response.RefundPayeeResponse;
import com.example.house_moving_service.modules.payment.service.PaymentService;
import com.example.house_moving_service.modules.payment.service.RefundService;
import com.example.house_moving_service.security.access.CustomerOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/payments")
@Slf4j
@CustomerOnly
@Tag(name = "Payment - Client", description = "APIs thanh toán dịch vụ dành cho Khách hàng")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;
    private final DepositCreditService depositCreditService;
    private final RefundService refundService;

    @PostMapping
    @Operation(summary = "Khởi tạo yêu cầu thanh toán",
            description = "Khách hàng tạo yêu cầu thanh toán tiền đặt cọc (DEPOSIT) hoặc quyết toán (FINAL). Hỗ trợ trả về đường link cổng thanh toán hoặc thông tin chuyển khoản.")
    public ResponseEntity<ApiResponse<PaymentResponse>> createPayment(
            @Valid @RequestBody CreatePaymentRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("REST request to create payment by customer user: {} for booking: {}", userDetails.getId(), request.getBookingId());
        PaymentResponse response = paymentService.createPayment(request, userDetails.getId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Khởi tạo yêu cầu thanh toán thành công", response));
    }

    @GetMapping("/bookings/{bookingId}")
    @Operation(summary = "Xem lịch sử thanh toán theo đơn hàng",
            description = "Lấy danh sách tất cả các đợt thanh toán của một đơn hàng thuộc quyền sở hữu của khách hàng hiện tại (chống IDOR).")
    public ResponseEntity<ApiResponse<List<PaymentResponse>>> getPaymentsByBooking(
            @Parameter(description = "Mã định danh ID của đơn hàng", required = true)
            @PathVariable Integer bookingId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("REST request to get payments for booking id: {} by customer user: {}", bookingId, userDetails.getId());
        List<PaymentResponse> response = paymentService.getPaymentsByBookingId(bookingId, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/bookings/{bookingId}/deposit-info")
    @Operation(summary = "Thông tin chuyển cọc qua QR",
            description = "Số tiền cọc của báo giá chờ cọc, nội dung chuyển khoản (mã đơn bỏ dấu gạch, ví dụ BK20260001) và link ảnh QR. "
                    + "Khách chuyển cọc là chấp nhận báo giá, không cần bấm chấp nhận; SePay báo về thì đơn tự chuyển QUOTED_PENDING_SCHEDULE. "
                    + "Đã chuyển thiếu thì depositAmount và QR là số còn thiếu, receivedAmount là số đã nhận. "
                    + "Đơn không còn chờ cọc → 400 mã 7004.")
    public ResponseEntity<ApiResponse<DepositInfoResponse>> getDepositInfo(
            @Parameter(description = "Mã định danh ID của đơn hàng", required = true)
            @PathVariable Integer bookingId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("REST request to get deposit info for booking id: {} by customer user: {}", bookingId, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.ok(paymentService.getDepositInfo(bookingId, userDetails.getId())));
    }

    @PostMapping("/bookings/{bookingId}/deposit/confirm-received")
    @Operation(summary = "Chốt cọc bằng tiền đã chuyển trước",
            description = "Dùng khi depositAmount = 0 vì lần chuyển trước đã đủ cọc của báo giá mới. Khách bấm là đồng ý báo giá, "
                    + "đơn sang QUOTED_PENDING_SCHEDULE. Chưa đủ → 7005; đơn không chờ cọc → 7004.")
    public ResponseEntity<ApiResponse<Void>> confirmReceivedDeposit(
            @PathVariable Integer bookingId, @AuthenticationPrincipal CustomUserDetails userDetails) {
        depositCreditService.confirmReceived(bookingId, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.success("Đã chốt cọc"));
    }

    @GetMapping("/deposit-credits")
    @Operation(summary = "Cọc bảo lưu của tôi",
            description = "Các khoản cọc bảo lưu còn hạn (3 tháng kể từ ngày hủy đơn cũ), sắp hết hạn trước.")
    public ResponseEntity<ApiResponse<List<DepositCreditResponse>>> getDepositCredits(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(depositCreditService.findUsable(userDetails.getId())));
    }

    @PostMapping("/bookings/{bookingId}/deposit-credits/apply")
    @Operation(summary = "Dùng cọc bảo lưu cho đơn",
            description = "Dùng mọi khoản bảo lưu còn hạn. Đủ cọc → đơn chốt luôn (confirmed = true). Chưa đủ → khách chuyển phần "
                    + "còn thiếu (remaining), deposit-info trả đúng số đó. Đơn không chờ cọc → 7004; không có khoản nào → 7010.")
    public ResponseEntity<ApiResponse<ApplyDepositCreditResponse>> applyDepositCredits(
            @PathVariable Integer bookingId, @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã dùng cọc bảo lưu",
                depositCreditService.apply(bookingId, userDetails.getId())));
    }

    @DeleteMapping("/bookings/{bookingId}/deposit-credits/apply")
    @Operation(summary = "Thôi dùng cọc bảo lưu cho đơn", description = "Chỉ khi đơn chưa chốt cọc.")
    public ResponseEntity<ApiResponse<Void>> releaseDepositCredits(
            @PathVariable Integer bookingId, @AuthenticationPrincipal CustomUserDetails userDetails) {
        depositCreditService.release(bookingId, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.success("Đã bỏ dùng cọc bảo lưu"));
    }

    @GetMapping("/bookings/{bookingId}/final-info")
    @Operation(summary = "Thông tin thanh toán cuối",
            description = "Số còn phải trả = giá chốt + phí chờ − cọc đã thu − đã thanh toán cuối, kèm nội dung chuyển khoản và link ảnh QR. "
                    + "Chỉ mở (open = true, có QR) khi khách đã xác nhận quyết toán. SePay báo tiền về thì tự xác nhận, chuyển thiếu thì QR đổi sang số còn lại, dư thì lập phiếu hoàn; "
                    + "thu đủ và vật tư đã trả kho thì đơn tự chuyển COMPLETED.")
    public ResponseEntity<ApiResponse<FinalPaymentInfoResponse>> getFinalPaymentInfo(
            @Parameter(description = "Mã định danh ID của đơn hàng", required = true)
            @PathVariable Integer bookingId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("REST request to get final payment info for booking id: {} by customer user: {}", bookingId, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.ok(paymentService.getFinalPaymentInfo(bookingId, userDetails.getId())));
    }

    @GetMapping("/refund-payee")
    @Operation(summary = "Tài khoản nhận tiền hoàn đã dùng lần gần nhất",
            description = "Để điền sẵn lúc hủy đơn. Chưa từng nhập thì data là null.")
    public ResponseEntity<ApiResponse<RefundPayeeResponse>> getLastRefundPayee(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(refundService.findLastPayee(userDetails.getId()).orElse(null)));
    }

    @PutMapping("/{id}/payee")
    @Operation(summary = "Nhập / sửa tài khoản nhận tiền hoàn",
            description = "Chỉ phiếu REFUND đang PENDING của đơn mình. Admin đã xác nhận chuyển thì không sửa được nữa (7002).")
    public ResponseEntity<ApiResponse<PaymentResponse>> updateRefundPayee(
            @PathVariable Integer id,
            @Valid @RequestBody RefundPayeeRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã lưu tài khoản nhận tiền",
                refundService.updatePayeeByCustomer(id, request, userDetails.getId())));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết một giao dịch thanh toán",
            description = "Tra cứu chi tiết một giao dịch thanh toán của khách hàng hiện tại. Kiểm tra quyền sở hữu đơn hàng tương ứng.")
    public ResponseEntity<ApiResponse<PaymentResponse>> getPaymentDetail(
            @Parameter(description = "Mã định danh ID của giao dịch thanh toán", required = true)
            @PathVariable Integer id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("REST request to get payment detail for id: {} by customer user: {}", id, userDetails.getId());
        PaymentResponse response = paymentService.getPaymentDetail(id, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PatchMapping("/{id}/cancel")
    @Operation(summary = "Hủy yêu cầu thanh toán đang chờ",
            description = "Khách hàng hủy yêu cầu thanh toán khi giao dịch còn ở trạng thái PENDING (ví dụ muốn đổi phương thức thanh toán khác).")
    public ResponseEntity<ApiResponse<PaymentResponse>> cancelPayment(
            @Parameter(description = "Mã định danh ID của giao dịch thanh toán", required = true)
            @PathVariable Integer id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("REST request to cancel payment id: {} by customer user: {}", id, userDetails.getId());
        PaymentResponse response = paymentService.cancelPayment(id, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.success("Hủy yêu cầu thanh toán thành công", response));
    }
}

