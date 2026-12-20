package com.example.house_moving_service.modules.scheduling.controller.field;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.scheduling.dto.request.AdvanceFieldStageRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateSettlementRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.FieldStageResponse;
import com.example.house_moving_service.modules.scheduling.service.FieldSettlementService;
import com.example.house_moving_service.modules.scheduling.service.FieldStageService;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/field/moving-schedules/{scheduleId}")
@MoverOnly
@RequiredArgsConstructor
@Tag(name = "Field - Stage & settlement", description = "Leader chuyển bước hiện trường và gửi quyết toán sau khi giao")
@SecurityRequirement(name = "bearerAuth")
public class FieldStageController {

    private final FieldStageService fieldStageService;
    private final FieldSettlementService fieldSettlementService;

    @PatchMapping("/stage")
    @Operation(
            summary = "Chuyển bước hiện trường",
            description = "Chỉ Leader (403 mã 8004). Bước hợp lệ: MATERIALS_PICKED → WORKING (NOT_STARTED → WORKING chỉ "
                    + "khi đơn không có phiếu vật tư), WORKING → MOVING, MOVING → ARRIVED; sai bước → 8002. Sang WORKING: "
                    + "ghi giờ bắt đầu làm thực tế, đơn ASSIGNED → IN_TRANSIT; còn bản phát sinh chờ khách → 8015. "
                    + "Bắt đầu sớm hơn giờ hẹn quá giới hạn (mặc định 60 phút) → 8005. "
                    + "Đồng hồ chờ đang chạy → 8016. Thay cho API start / complete cũ."
    )
    public ResponseEntity<ApiResponse<FieldStageResponse>> advance(
            @Parameter(description = "ID chuyến vận chuyển", required = true) @PathVariable Integer scheduleId,
            @Valid @RequestBody AdvanceFieldStageRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã chuyển bước",
                fieldStageService.advance(scheduleId, request.getTo(), userDetails.getId())));
    }

    @PostMapping("/settlement")
    @Operation(
            summary = "Gửi quyết toán sau khi giao",
            description = "Chỉ Leader, khi đã tới nơi (field_stage ARRIVED, sai → 8002). Đồng hồ chờ phải dừng (8016); "
                    + "đơn trọn gói phải ghi tình trạng lúc giao cho mọi món đồ (8018). Giờ hệ thống ghi tính từ lúc bắt "
                    + "đầu làm; nhập giờ khác số này phải có hoursReason. Tiền đổi → version mới SENT chờ khách xác nhận; "
                    + "không đổi → trả bản đang hiệu lực (đó là số quyết toán)."
    )
    public ResponseEntity<ApiResponse<QuotationResponse>> sendSettlement(
            @Parameter(description = "ID chuyến vận chuyển", required = true) @PathVariable Integer scheduleId,
            @Valid @RequestBody(required = false) CreateSettlementRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã gửi quyết toán cho khách",
                fieldSettlementService.send(scheduleId, request, userDetails.getId())));
    }
}
