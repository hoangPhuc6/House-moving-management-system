package com.example.house_moving_service.modules.inventory.controller.field;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.inventory.dto.request.ReturnMaterialSlipRequest;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipResponse;
import com.example.house_moving_service.modules.inventory.service.FieldMaterialSlipService;
import com.example.house_moving_service.security.access.MoverOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/field")
@MoverOnly
@RequiredArgsConstructor
@Tag(name = "Field - Material slips", description = "Leader chuyến xem phiếu vật tư, nhận hàng và khai số trả")
@SecurityRequirement(name = "bearerAuth")
public class FieldMaterialSlipController {

    private final FieldMaterialSlipService fieldMaterialSlipService;

    @GetMapping("/moving-schedules/{scheduleId}/material-slip")
    @Operation(
            summary = "Xem phiếu vật tư của chuyến",
            description = "Chỉ Leader của chuyến (403 mã 9019)."
    )
    public ResponseEntity<ApiResponse<MaterialSlipResponse>> getBySchedule(
            @Parameter(description = "ID chuyến vận chuyển", required = true) @PathVariable Integer scheduleId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(
                fieldMaterialSlipService.getBySchedule(scheduleId, userDetails.getId())));
    }

    @PatchMapping("/material-slips/{id}/receive")
    @Operation(
            summary = "Nhận vật tư (PREPARED → RECEIVED)",
            description = "Chỉ Leader của chuyến. Không ghi sổ kho (tồn đã trừ lúc lập phiếu). Chuyến chuyển field_stage "
                    + "sang MATERIALS_PICKED trong cùng transaction."
    )
    public ResponseEntity<ApiResponse<MaterialSlipResponse>> receive(
            @Parameter(description = "ID phiếu vật tư", required = true) @PathVariable Integer id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã nhận vật tư",
                fieldMaterialSlipService.receive(id, userDetails.getId())));
    }

    @PatchMapping("/material-slips/{id}/return")
    @Operation(
            summary = "Khai số trả (RECEIVED → RETURN_PENDING)",
            description = "Chỉ Leader của chuyến. Khai returned cho đủ mọi dòng, 0 ≤ returned ≤ issued, chỉ tính hàng còn "
                    + "dùng được. Vật tư: phần chênh là đã dùng; dụng cụ: phần chênh là hư / mất, khi đó bắt buộc ghi "
                    + "biên bản vào note (mã 9018). note được nối thêm vào ghi chú phiếu, không ghi đè. Chưa nhập lại "
                    + "kho, chờ Admin kiểm nhận."
    )
    public ResponseEntity<ApiResponse<MaterialSlipResponse>> declareReturn(
            @Parameter(description = "ID phiếu vật tư", required = true) @PathVariable Integer id,
            @Valid @RequestBody ReturnMaterialSlipRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã khai số trả vật tư",
                fieldMaterialSlipService.declareReturn(id, request, userDetails.getId())));
    }
}
