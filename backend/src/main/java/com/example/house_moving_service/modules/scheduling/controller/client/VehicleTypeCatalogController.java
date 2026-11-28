package com.example.house_moving_service.modules.scheduling.controller.client;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleTypeCatalogResponse;
import com.example.house_moving_service.modules.scheduling.service.VehicleTypeCatalogService;
import com.example.house_moving_service.security.access.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/vehicle-types")
@AuthenticatedUser
@RequiredArgsConstructor
@Tag(name = "Vehicle Types Catalog", description = "Bảng giá loại xe cho người dùng đã đăng nhập")
@SecurityRequirement(name = "bearerAuth")
public class VehicleTypeCatalogController {

    private final VehicleTypeCatalogService vehicleTypeCatalogService;

    @GetMapping
    @Operation(summary = "Loại xe đang hoạt động kèm bậc giá",
            description = "Sắp theo tải trọng tăng dần. Mỗi loại kèm minFare, outOfAreaPricePerKm, maxWorkers và "
                    + "các bậc giá theo km (bậc cuối toKm = null). Loại xe chưa có bậc giá không hiện.")
    public ResponseEntity<ApiResponse<List<VehicleTypeCatalogResponse>>> getActiveCatalog() {
        return ResponseEntity.ok(ApiResponse.success(vehicleTypeCatalogService.getActiveCatalog()));
    }
}
