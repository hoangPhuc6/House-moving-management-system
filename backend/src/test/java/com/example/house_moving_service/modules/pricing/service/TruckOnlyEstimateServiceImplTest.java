package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.pricing.dto.GeoPoint;
import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.request.TruckOnlyEstimateRequest;
import com.example.house_moving_service.modules.pricing.engine.SampleOrder;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.helper.RouteDistanceHelper;
import com.example.house_moving_service.modules.pricing.service.impl.TruckOnlyEstimateServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Giá khách xem ở bước chọn (estimate) và giá lúc đặt đơn (price) phải ra cùng một kết quả. */
class TruckOnlyEstimateServiceImplTest {

    @Test
    @DisplayName("estimate (tự tính km) và price (km truyền vào) cùng đầu vào → cùng kết quả, kể cả dòng vật tư")
    void estimateAndPriceAgree() {
        PriceBookLoader loader = mock(PriceBookLoader.class);
        RouteDistanceHelper helper = mock(RouteDistanceHelper.class);
        RouteDistances route = RouteDistances.builder()
                .distanceKm(new BigDecimal("14")).depotToPickupKm(new BigDecimal("6"))
                .depotToDropoffKm(new BigDecimal("24")).serviceRadiusKm(new BigDecimal("20")).outOfServiceArea(true)
                .build();
        when(loader.load()).thenReturn(SampleOrder.priceBook());
        when(helper.resolveRouteDistances(any(), any())).thenReturn(route);
        TruckOnlyEstimateService service = new TruckOnlyEstimateServiceImpl(loader, helper);

        TruckOnlyEstimateRequest request = TruckOnlyEstimateRequest.builder()
                .pickup(new GeoPoint(new BigDecimal("10.77"), new BigDecimal("106.70")))
                .dropoff(new GeoPoint(new BigDecimal("10.82"), new BigDecimal("106.63")))
                .vehicles(List.of(new VehicleItem(SampleOrder.TWO_TON_ID, 1)))
                .workers(3)
                .rentalHours(new BigDecimal("4"))
                .materials(List.of(new ServiceItem(SampleOrder.CARTON_MEDIUM_ID, new BigDecimal("20"))))
                .build();

        PricingResult estimate = service.estimate(request);
        PricingResult atBooking = service.price(request.toOrder(), route);

        assertThat(atBooking.lines()).isEqualTo(estimate.lines());
        assertThat(atBooking.finalAmount()).isEqualByComparingTo(estimate.finalAmount());
        assertThat(atBooking.depositRequired()).isEqualByComparingTo(estimate.depositRequired());
    }
}
