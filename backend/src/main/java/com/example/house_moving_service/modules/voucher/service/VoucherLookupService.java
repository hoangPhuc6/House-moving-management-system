package com.example.house_moving_service.modules.voucher.service;

import com.example.house_moving_service.modules.voucher.dto.VoucherDiscountRule;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Tra cứu voucher cho phần báo giá (M5): lấy cách tính số giảm của voucher khách đã giữ trên đơn.
 *
 * <p>Lúc lập báo giá không kiểm lại hạn dùng, is_active hay lượt (đã kiểm lúc đặt đơn, khách đã giữ mã);
 * chỉ kiểm min_order_value, trong {@link #discountFor}.
 */
public interface VoucherLookupService {

    /** Cách tính của voucher; rỗng nếu id null hoặc voucher không còn. */
    Optional<VoucherDiscountRule> findRule(Integer voucherId);

    /**
     * Hàm thuần: số giảm trên tổng trước giảm {@code amount}, làm tròn theo đồng, không vượt {@code amount};
     * không đạt min_order_value thì trả 0 (không báo lỗi).
     */
    BigDecimal discountFor(VoucherDiscountRule rule, BigDecimal amount);
}
