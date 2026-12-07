package com.example.house_moving_service.modules.pricing.service.impl;

import com.example.house_moving_service.modules.pricing.engine.QuotePricingEngine;
import com.example.house_moving_service.modules.pricing.engine.QuoteRepricer;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges;
import com.example.house_moving_service.modules.pricing.service.PriceBookLoader;
import com.example.house_moving_service.modules.pricing.service.QuotePricingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.function.UnaryOperator;

/** Nạp bảng giá hiện tại rồi gọi engine; chỉ đọc DB (bảng giá), không ghi. */
@Service
@RequiredArgsConstructor
public class QuotePricingServiceImpl implements QuotePricingService {

    private final PriceBookLoader priceBookLoader;

    @Override
    public PricingResult price(PricingInput input) {
        return QuotePricingEngine.price(input, priceBookLoader.load());
    }

    @Override
    public PricingResult price(PricingInput input, UnaryOperator<BigDecimal> discountOf) {
        return QuotePricingEngine.price(input, priceBookLoader.load(), discountOf);
    }

    @Override
    public PricingResult reprice(PricingResult previous, QuoteChanges changes) {
        return QuoteRepricer.reprice(previous, changes, priceBookLoader.load());
    }

    @Override
    public PricingResult reprice(PricingResult previous, QuoteChanges changes, UnaryOperator<BigDecimal> discountOf) {
        return QuoteRepricer.reprice(previous, changes, priceBookLoader.load(), discountOf);
    }
}
