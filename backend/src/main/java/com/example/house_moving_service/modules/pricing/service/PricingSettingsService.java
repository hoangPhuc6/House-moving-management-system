package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.pricing.dto.request.UpdatePricingSettingsRequest;
import com.example.house_moving_service.modules.pricing.dto.response.PricingSettingsResponse;

/** Admin xem và sửa cấu hình giá. */
public interface PricingSettingsService {

    PricingSettingsResponse get();

    /** @param updatedBy id tài khoản Admin đang sửa; null nếu không xác định được */
    PricingSettingsResponse update(UpdatePricingSettingsRequest request, Long updatedBy);
}
