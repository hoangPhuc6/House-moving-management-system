package com.example.house_moving_service.modules.pricing.controller;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.pricing.dto.request.TruckOnlyEstimateRequest;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.service.TruckOnlyEstimateService;
import com.example.house_moving_service.security.access.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/pricing/truck-only")
@RequiredArgsConstructor
@Tag(name = "Pricing - Thuê xe", description = "Giá đơn chỉ thuê xe cho khách xem ngay lúc đặt, không lưu")
@SecurityRequirement(name = "bearerAuth")
public class TruckOnlyEstimateController {

    private final TruckOnlyEstimateService truckOnlyEstimateService;

    @PostMapping("/estimate")
    @AuthenticatedUser
    @Operation(summary = "Xem giá đơn thuê xe",
            description = "Nhận tọa độ 2 điểm, xe, số người bốc vác (chưa tính tài xế; 0 = chỉ thuê xe, tiền lái nằm trong tiền xe) số giờ thuê và vật tư đóng gói mua kèm (bán đứt, chỉ nhóm PACKING, không bắt buộc); tự tính km, tính theo bảng giá hiện tại. "
                    + "Số giờ tính từ lúc bắt đầu bốc ở điểm đi tới lúc dỡ xong ở điểm đến, gồm cả thời gian xe chạy; "
                    + "giờ thuê vượt số giờ đã gồm trong giá nhân công thì có dòng giờ thêm. Không lưu gì. "
                    + "Số giờ thuê sai trả 400 mã 3018; dữ liệu khác sai trả 400 (3001, 3007–3017).")
    public ResponseEntity<ApiResponse<PricingResult>> estimate(@RequestBody TruckOnlyEstimateRequest request) {
        return ResponseEntity.ok(ApiResponse.success(truckOnlyEstimateService.estimate(request)));
    }
}
