package com.example.house_moving_service.modules.voucher.dto.response;

import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.voucher.enums.DiscountType;
import com.example.house_moving_service.modules.voucher.enums.VoucherCheckResult;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Kết quả khách kiểm mã voucher trước khi đặt đơn. Mã không tồn tại thì chỉ có code, valid, result, message.
 *
 * <p>Số giảm thật tính lúc lập báo giá (theo tổng trước giảm và min_order_value), nên ở đây chỉ trả cách giảm.
 *
 * @param remainingForCustomer số lượt khách này còn dùng được
 * @param remainingTotal       số lượt còn lại của cả chương trình; null = không giới hạn
 */
@Builder
public record VoucherCheckResponse(
        String code,
        boolean valid,
        VoucherCheckResult result,
        String message,
        String name,
        String description,
        DiscountType discountType,
        BigDecimal discountValue,
        BigDecimal maxDiscountAmount,
        BigDecimal minOrderValue,
        ServiceMode serviceMode,
        LocalDateTime endsAt,
        Integer remainingForCustomer,
        Integer remainingTotal
) {
}
