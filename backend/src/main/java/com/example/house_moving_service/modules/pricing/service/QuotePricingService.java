package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges;

import java.math.BigDecimal;
import java.util.function.UnaryOperator;

/**
 * Tính giá cho phần báo giá (M5) theo bảng giá hiện tại. Chỉ tính, không lưu: bên gọi chép
 * {@link PricingResult} vào quotations và quotation_items.
 */
public interface QuotePricingService {

    /** Báo giá đầu: người khảo sát lập, hoặc hệ thống lập cho đơn thuê xe. */
    PricingResult price(PricingInput input);

    /**
     * Như {@link #price(PricingInput)}, số giảm tính từ tổng trước giảm (đơn có voucher: bên gọi tính theo voucher,
     * pricing không biết voucher); {@code input.discountAmount()} bỏ qua. Cọc vẫn tính trên tổng sau giảm.
     */
    PricingResult price(PricingInput input, UnaryOperator<BigDecimal> discountOf);

    /**
     * Bản sửa tại điểm đi hoặc bản quyết toán do trưởng nhóm vận chuyển lập: chỉ khi thay đổi làm đổi số tiền
     * khách phải trả (thêm món, khách khai sai, số vật tư thực dùng khác, đơn thuê xe làm lố giờ).
     *
     * @param previous bản báo giá trước, dựng lại từ quotations và quotation_items
     */
    PricingResult reprice(PricingResult previous, QuoteChanges changes);

    /**
     * Như {@link #reprice(PricingResult, QuoteChanges)}, nhưng số giảm tính lại theo tổng mới thay vì giữ số của bản
     * trước (đơn có voucher). Vẫn giữ giá dòng cũ và cọc đã chốt.
     */
    PricingResult reprice(PricingResult previous, QuoteChanges changes, UnaryOperator<BigDecimal> discountOf);
}
