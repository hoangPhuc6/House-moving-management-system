package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;

/**
 * Cửa đọc cấu hình giá cho các module khác (đặt chỗ, khảo sát, báo giá, vận chuyển, thanh toán, khiếu nại...).
 * Module khác chỉ cần inject interface này, không đọc thẳng bảng pricing_settings.
 */
public interface PricingSettingsProvider {

    /** Cấu hình hiện tại, luôn đọc giá trị mới nhất trong DB. */
    PricingSettingsSnapshot get();
}
