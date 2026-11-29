package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges;

/**
 * Tính giá cho phần báo giá (M5) theo bảng giá hiện tại. Chỉ tính, không lưu: bên gọi chép
 * {@link PricingResult} vào quotations và quotation_items.
 */
public interface QuotePricingService {

    /** Báo giá đầu: người khảo sát lập, hoặc hệ thống lập cho đơn thuê xe. */
    PricingResult price(PricingInput input);

    /**
     * Bản sửa tại điểm đi hoặc bản quyết toán do trưởng nhóm vận chuyển lập: chỉ khi thay đổi làm đổi số tiền
     * khách phải trả (thêm món, khách khai sai, số vật tư thực dùng khác, đơn thuê xe làm lố giờ).
     *
     * @param previous bản báo giá trước, dựng lại từ quotations và quotation_items
     */
    PricingResult reprice(PricingResult previous, QuoteChanges changes);
}
