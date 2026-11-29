package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;

/** Tính thử báo giá theo bảng giá hiện tại để người lập xem trước; không lưu gì. */
public interface QuotePreviewService {

    PricingResult preview(PricingInput input);
}
