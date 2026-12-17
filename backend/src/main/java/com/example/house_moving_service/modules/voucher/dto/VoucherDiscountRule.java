package com.example.house_moving_service.modules.voucher.dto;

import com.example.house_moving_service.modules.voucher.enums.DiscountType;
import lombok.Builder;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Cách tính số giảm của một voucher, trả cho module khác qua
 * {@link com.example.house_moving_service.modules.voucher.service.VoucherLookupService}.
 *
 * @param discountValue     PERCENTAGE: 1–100; FIXED_AMOUNT: số tiền giảm
 * @param maxDiscountAmount trần giảm cho PERCENTAGE; null = không trần
 * @param minOrderValue     so với tổng trước giảm; không đạt thì giảm 0
 */
@Builder
public record VoucherDiscountRule(
        String code,
        DiscountType discountType,
        BigDecimal discountValue,
        BigDecimal maxDiscountAmount,
        BigDecimal minOrderValue
) {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    /**
     * Số giảm trên tổng trước giảm {@code amount}, làm tròn theo đồng như engine giá; không vượt {@code amount}.
     * PERCENTAGE → min(amount × discount_value / 100, max_discount_amount); FIXED_AMOUNT → min(discount_value, amount).
     */
    public BigDecimal discountFor(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || !meetsMinOrder(amount)) {
            return BigDecimal.ZERO;
        }
        BigDecimal discount = switch (discountType) {
            case PERCENTAGE -> {
                BigDecimal raw = amount.multiply(discountValue).divide(HUNDRED, 2, RoundingMode.HALF_UP);
                yield maxDiscountAmount == null ? raw : raw.min(maxDiscountAmount);
            }
            case FIXED_AMOUNT -> discountValue;
        };
        return discount.min(amount).max(BigDecimal.ZERO).setScale(0, RoundingMode.HALF_UP);
    }

    /** Tổng trước giảm đạt giá trị tối thiểu (min_order_value null coi như 0). */
    public boolean meetsMinOrder(BigDecimal amount) {
        return minOrderValue == null || (amount != null && amount.compareTo(minOrderValue) >= 0);
    }
}
