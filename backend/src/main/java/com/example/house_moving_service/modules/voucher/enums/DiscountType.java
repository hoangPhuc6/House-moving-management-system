package com.example.house_moving_service.modules.voucher.enums;

/**
 * Kiểu giảm giá của voucher.
 *
 * @deprecated Cần-làm giao phần đặt đơn xóa module voucher: schema mới không còn bảng vouchers, booking_vouchers
 * (giảm giá nằm trên báo giá). Phần đặt đơn đã thôi dùng. Còn giữ vì luồng voucher của báo giá (QuoteServiceImpl)
 * và engine giá cũ (PricingEngine) đang gọi; xóa cùng lúc phần báo giá chuyển sang QuotePricingService.
 */
@Deprecated(forRemoval = true)
public enum DiscountType {
    PERCENTAGE,
    FIXED_AMOUNT;

    public static DiscountType fromString(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim().toUpperCase();
        if ("PERCENT".equals(normalized) || "PERCENTAGE".equals(normalized)) {
            return PERCENTAGE;
        }
        if ("FIXED".equals(normalized) || "FIXED_AMOUNT".equals(normalized)) {
            return FIXED_AMOUNT;
        }
        return DiscountType.valueOf(normalized);
    }
}

