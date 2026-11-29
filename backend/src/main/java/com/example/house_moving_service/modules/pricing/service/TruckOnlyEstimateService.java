package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.pricing.dto.request.TruckOnlyEstimateRequest;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;

/** Giá đơn chỉ thuê xe để khách xem ngay lúc đặt; không lưu gì. */
public interface TruckOnlyEstimateService {

    PricingResult estimate(TruckOnlyEstimateRequest request);
}
