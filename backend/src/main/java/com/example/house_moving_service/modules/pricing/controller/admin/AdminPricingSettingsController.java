package com.example.house_moving_service.modules.pricing.controller.admin;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.pricing.dto.request.UpdatePricingSettingsRequest;
import com.example.house_moving_service.modules.pricing.dto.response.PricingSettingsResponse;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsService;
import com.example.house_moving_service.security.access.AdminOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/pricing-settings")
@AdminOnly
@RequiredArgsConstructor
@Tag(name = "Admin - Pricing Settings", description = "Cấu hình quy tắc giá (bãi xe, bán kính, cọc, giờ nhân công, thời hạn...)")
@SecurityRequirement(name = "bearerAuth")
public class AdminPricingSettingsController {

    private final PricingSettingsService pricingSettingsService;

    @GetMapping
    @Operation(summary = "Xem cấu hình giá")
    public ResponseEntity<ApiResponse<PricingSettingsResponse>> get() {
        return ResponseEntity.ok(ApiResponse.success(pricingSettingsService.get()));
    }

    @PutMapping
    @Operation(summary = "Sửa cấu hình giá", description = "Ghi đè toàn bộ, trường nào cũng bắt buộc. "
            + "Ghi lại người sửa (updatedBy) và thời điểm sửa (updatedAt).")
    public ResponseEntity<ApiResponse<PricingSettingsResponse>> update(
            @Valid @RequestBody UpdatePricingSettingsRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        Long userId = userDetails != null ? userDetails.getId() : null;
        return ResponseEntity.ok(ApiResponse.success("Cập nhật cấu hình giá thành công",
                pricingSettingsService.update(request, userId)));
    }
}
