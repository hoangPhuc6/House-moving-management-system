package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.TruckOnlyOrder;
import com.example.house_moving_service.modules.pricing.dto.request.TruckOnlyEstimateRequest;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;

import java.math.BigDecimal;
import java.util.function.UnaryOperator;

/** Giá đơn chỉ thuê xe để khách xem ngay lúc đặt; không lưu gì. */
public interface TruckOnlyEstimateService {

    PricingResult estimate(TruckOnlyEstimateRequest request);

    /**
     * Giá một đơn thuê xe khi đã có km (phần đặt đơn tự tính km để ghi lộ trình). Cùng cách tính với
     * {@link #estimate}, nên giá lúc đặt khớp giá khách đã xem.
     */
    PricingResult price(TruckOnlyOrder order, RouteDistances route);

    /**
     * Như {@link #price(TruckOnlyOrder, RouteDistances)}, số giảm tính từ tổng trước giảm (đơn có voucher: bên gọi
     * đưa cách tính theo voucher). {@code discountOf} null = không giảm.
     */
    PricingResult price(TruckOnlyOrder order, RouteDistances route, UnaryOperator<BigDecimal> discountOf);
}
