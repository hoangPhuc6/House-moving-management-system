package com.example.house_moving_service.modules.pricing.controller;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.dto.response.PublicPolicyResponse;
import com.example.house_moving_service.modules.pricing.dto.response.PublicPriceTableResponse;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.SystemServiceCode;
import com.example.house_moving_service.modules.pricing.service.PriceBookLoader;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;

@RestController
@RequestMapping("/api/v1/public/policies")
@RequiredArgsConstructor
@Tag(name = "Public - Policies", description = "Quy định đang áp dụng, không cần đăng nhập")
public class PublicPolicyController {

    private final PricingSettingsProvider pricingSettingsProvider;
    private final PriceBookLoader priceBookLoader;

    @GetMapping
    @Operation(summary = "Mức cọc, mốc dời / hủy, phút chờ miễn phí, hạn báo giá, hạn khiếu nại, bán kính")
    public ResponseEntity<ApiResponse<PublicPolicyResponse>> get() {
        PricingSettingsSnapshot s = pricingSettingsProvider.get();
        return ResponseEntity.ok(ApiResponse.success(new PublicPolicyResponse(
                s.depositPercent(), s.rescheduleLockHours(), s.customerFaultForfeitPercent(), s.waitFreeMinutes(),
                priceBookLoader.load().service(SystemServiceCode.WAIT_FEE).map(PriceBook.ServicePrice::price).orElse(null),
                s.quoteValidHours(), s.claimWindowHours(), s.serviceRadiusKm(), s.freeSurveyRadiusKm())));
    }

    @GetMapping("/price-table")
    @Operation(summary = "Bảng giá xe và nhân công trên trang chủ",
            description = "Loại xe đang bật và đã có bậc giá, rẻ trước.")
    public ResponseEntity<ApiResponse<PublicPriceTableResponse>> priceTable() {
        PriceBook book = priceBookLoader.load();
        return ResponseEntity.ok(ApiResponse.success(new PublicPriceTableResponse(
                book.vehicleTypesById().values().stream()
                        .filter(v -> v.active() && !v.tiers().isEmpty())
                        .sorted(Comparator.comparing(PriceBook.VehiclePrice::minFare).thenComparing(PriceBook.VehiclePrice::id))
                        .map(v -> new PublicPriceTableResponse.Vehicle(v.id(), v.name(), v.minFare(), v.maxWorkers(),
                                v.tiers().stream().map(t -> new PublicPriceTableResponse.Tier(t.fromKm(), t.toKm(),
                                        t.pricePerKm())).toList()))
                        .toList(),
                book.service(SystemServiceCode.LABOR).map(PriceBook.ServicePrice::price).orElse(null),
                book.settings().laborIncludedHours())));
    }
}
