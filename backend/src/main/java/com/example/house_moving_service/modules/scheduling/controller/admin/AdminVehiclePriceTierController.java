package com.example.house_moving_service.modules.scheduling.controller.admin;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.scheduling.dto.request.ReplaceVehiclePriceTiersRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.VehiclePriceTierResponse;
import com.example.house_moving_service.modules.scheduling.service.VehiclePriceTierService;
import com.example.house_moving_service.security.access.AdminOnly;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/vehicle-types/{vehicleTypeId}/price-tiers")
@AdminOnly
@RequiredArgsConstructor
@Tag(name = "Admin - Vehicle Price Tiers", description = "Bậc giá theo km của từng loại xe, đọc và ghi cả bộ")
@SecurityRequirement(name = "bearerAuth")
public class AdminVehiclePriceTierController {

    private final VehiclePriceTierService vehiclePriceTierService;

    @GetMapping
    @Operation(summary = "Tất cả bậc giá của loại xe", description = "Sắp theo fromKm tăng dần. toKm = null là bậc cuối (từ fromKm trở lên).")
    public ResponseEntity<ApiResponse<List<VehiclePriceTierResponse>>> getAll(@PathVariable Integer vehicleTypeId) {
        return ResponseEntity.ok(ApiResponse.success(vehiclePriceTierService.getAll(vehicleTypeId)));
    }

    @PutMapping
    @Operation(summary = "Ghi đè toàn bộ bậc giá của loại xe",
            description = "Gửi cả bộ bậc mới. Bậc đầu từ 0 km; bậc sau bắt đầu đúng ở toKm của bậc trước; "
                    + "chỉ bậc cuối để trống toKm; đơn giá > 0; không trùng fromKm. "
                    + "Sai một quy tắc thì không lưu gì, bộ bậc cũ giữ nguyên.")
    public ResponseEntity<ApiResponse<List<VehiclePriceTierResponse>>> replaceAll(
            @PathVariable Integer vehicleTypeId,
            @Valid @RequestBody ReplaceVehiclePriceTiersRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Cập nhật bậc giá thành công",
                vehiclePriceTierService.replaceAll(vehicleTypeId, request)));
    }
}
