package com.example.house_moving_service.modules.pricing.service.impl;

import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.TruckOnlyOrder;
import com.example.house_moving_service.modules.pricing.dto.request.TruckOnlyEstimateRequest;
import com.example.house_moving_service.modules.pricing.engine.QuotePricingEngine;
import com.example.house_moving_service.modules.pricing.engine.TruckOnlyPricingInputBuilder;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.helper.RouteDistanceHelper;
import com.example.house_moving_service.modules.pricing.service.PriceBookLoader;
import com.example.house_moving_service.modules.pricing.service.TruckOnlyEstimateService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.function.UnaryOperator;

/**
 * Nạp bảng giá, kiểm số giờ thuê, tính km từ tọa độ, dựng đầu vào rồi gọi engine. Chỉ đọc DB, không ghi.
 * Kiểm số giờ thuê trước khi gọi bản đồ để dữ liệu sai không tốn lượt gọi Goong.
 */
@Service
@RequiredArgsConstructor
public class TruckOnlyEstimateServiceImpl implements TruckOnlyEstimateService {

    private final PriceBookLoader priceBookLoader;
    private final RouteDistanceHelper routeDistanceHelper;

    @Override
    public PricingResult estimate(TruckOnlyEstimateRequest request) {
        PriceBook book = priceBookLoader.load();
        TruckOnlyPricingInputBuilder.validateRentalHours(request.rentalHours(), book.settings());

        RouteDistances route = routeDistanceHelper.resolveRouteDistances(request.pickup(), request.dropoff());
        return price(request.toOrder(), route, book, null);
    }

    @Override
    public PricingResult price(TruckOnlyOrder order, RouteDistances route) {
        return price(order, route, priceBookLoader.load(), null);
    }

    @Override
    public PricingResult price(TruckOnlyOrder order, RouteDistances route, UnaryOperator<BigDecimal> discountOf) {
        return price(order, route, priceBookLoader.load(), discountOf);
    }

    private static PricingResult price(TruckOnlyOrder order, RouteDistances route, PriceBook book,
                                       UnaryOperator<BigDecimal> discountOf) {
        PricingInput input = TruckOnlyPricingInputBuilder.build(order, route, book.settings());
        return QuotePricingEngine.price(input, book, discountOf);
    }
}
