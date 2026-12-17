package com.example.house_moving_service.modules.pricing.service.impl;

import com.example.house_moving_service.modules.pricing.engine.QuotePricingEngine;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.service.PriceBookLoader;
import com.example.house_moving_service.modules.pricing.service.QuotePreviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Nạp bảng giá hiện tại rồi gọi engine; chỉ đọc DB (bảng giá), không ghi. */
@Service
@RequiredArgsConstructor
public class QuotePreviewServiceImpl implements QuotePreviewService {

    private final PriceBookLoader priceBookLoader;

    @Override
    public PricingResult preview(PricingInput input) {
        return QuotePricingEngine.price(input, priceBookLoader.load());
    }
}
