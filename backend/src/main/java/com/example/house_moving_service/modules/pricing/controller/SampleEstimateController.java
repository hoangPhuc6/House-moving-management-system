package com.example.house_moving_service.modules.pricing.controller;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.pricing.dto.response.SampleEstimatesResponse;
import com.example.house_moving_service.modules.pricing.service.SampleEstimateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

/** Vùng công khai (AccessZones.PUBLIC): không cần đăng nhập, chỉ GET. */
@RestController
@RequestMapping("/api/v1/public/pricing")
@RequiredArgsConstructor
@Tag(name = "Pricing - Trang chủ", description = "Giá ước lượng công khai cho trang chủ, không cần đăng nhập, không lưu")
public class SampleEstimateController {

    private final SampleEstimateService sampleEstimateService;

    @GetMapping("/sample-estimates")
    @Operation(summary = "Giá ước lượng trên trang chủ",
            description = "Tính theo bảng giá hiện tại với bộ giả định cố định ở backend: giá tạm tính theo quãng đường km "
                    + "(1 xe 2 tấn, 3 người, 3 giờ, 10 thùng carton vừa) và giá 3 gói mẫu (10 km). "
                    + "Trong bán kính phục vụ, chưa tính phí ngoài vùng. Không lưu gì. km ≤ 0 hoặc > 300 trả 400 mã 3001.")
    public ResponseEntity<ApiResponse<SampleEstimatesResponse>> sampleEstimates(@RequestParam BigDecimal km) {
        return ResponseEntity.ok(ApiResponse.success(sampleEstimateService.estimate(km)));
    }
}
