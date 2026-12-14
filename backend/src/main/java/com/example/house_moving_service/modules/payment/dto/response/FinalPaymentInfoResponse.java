package com.example.house_moving_service.modules.payment.dto.response;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Thanh toán cuối của đơn (P-07): amountDue = finalAmount + waitFee − depositPaid; remaining = amountDue − finalPaid
 * (không âm). Đơn COMPLETED khi remaining = 0 và phiếu vật tư đã trả kho (slipRequired = false thì không cần).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FinalPaymentInfoResponse {

    private Integer bookingId;

    private String bookingCode;

    private BookingStatus bookingStatus;

    /** Giá chốt (bookings.final_amount, báo giá ACCEPTED cuối cùng). */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal finalAmount;

    /** Phí chờ khách (moving_schedules.wait_fee). */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal waitFee;

    /** Cọc đã thu thực tế (tổng phiếu DEPOSIT SUCCESS). */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal depositPaid;

    /** finalAmount + waitFee − depositPaid; âm nghĩa là cọc nhiều hơn số phải trả. */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal amountDue;

    /** Đã thu thanh toán cuối (tổng phiếu FINAL SUCCESS). */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal finalPaid;

    /** Còn phải thu, không âm. */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal remaining;

    /** Đã mở thanh toán cuối: đơn PENDING_PAYMENT_OR_CLAIM và khách đã xác nhận quyết toán. */
    private boolean open;

    /** Lý do chưa mở; null khi open. */
    private String closedReason;

    /** Đơn cần trả phiếu vật tư mới COMPLETED được (TRUCK_ONLY hoặc đơn không xuất vật tư thì false). */
    private boolean slipRequired;

    private boolean slipReturned;

    /** Nội dung chuyển khoản, ví dụ BK20260001. */
    private String paymentCode;

    private String bankCode;

    private String accountNumber;

    private String accountName;

    /** Link ảnh QR cho số còn phải thu; null khi chưa mở, đã thu đủ hoặc chưa cấu hình tài khoản nhận. */
    private String qrUrl;
}
