package com.example.house_moving_service.modules.scheduling.controller.field;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.WaitStatusResponse;
import com.example.house_moving_service.modules.scheduling.service.FieldWaitService;
import com.example.house_moving_service.security.access.MoverOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/field/moving-schedules/{scheduleId}/wait")
@MoverOnly
@RequiredArgsConstructor
@Tag(name = "Field - Wait", description = "Leader chuyến bấm đồng hồ chờ khách, hệ thống tính phí chờ")
@SecurityRequirement(name = "bearerAuth")
public class FieldWaitController {

    private final FieldWaitService fieldWaitService;

    @GetMapping
    @Operation(
            summary = "Xem đồng hồ chờ và phí chờ",
            description = "Chỉ Leader của chuyến (403 mã 8004). Trả đồng hồ có đang chạy, số phút lần đang chạy, tổng "
                    + "phút đã chờ, phí chờ đã tính và số phút miễn phí (tính trên tổng các lần chờ)."
    )
    public ResponseEntity<ApiResponse<WaitStatusResponse>> get(
            @Parameter(description = "ID chuyến vận chuyển", required = true) @PathVariable Integer scheduleId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(fieldWaitService.get(scheduleId, userDetails.getId())));
    }

    @PostMapping("/start")
    @Operation(
            summary = "Bắt đầu chờ khách",
            description = "Chỉ Leader. Đơn ASSIGNED / IN_TRANSIT (sai → 8006); chờ ở điểm đi (field_stage NOT_STARTED / "
                    + "MATERIALS_PICKED) hoặc điểm đến (ARRIVED), sai bước → 8002. Đồng hồ đang chạy → 8016."
    )
    public ResponseEntity<ApiResponse<WaitStatusResponse>> start(
            @Parameter(description = "ID chuyến vận chuyển", required = true) @PathVariable Integer scheduleId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã bắt đầu chờ khách",
                fieldWaitService.start(scheduleId, userDetails.getId())));
    }

    @PostMapping("/stop")
    @Operation(
            summary = "Dừng chờ khách",
            description = "Chỉ Leader; dừng được ở mọi bước. Cộng số phút (làm tròn xuống) vào tổng và tính lại phí chờ: "
                    + "(tổng phút − phút miễn phí) × giá WAIT_FEE / 60. Đồng hồ chưa chạy → 8017."
    )
    public ResponseEntity<ApiResponse<WaitStatusResponse>> stop(
            @Parameter(description = "ID chuyến vận chuyển", required = true) @PathVariable Integer scheduleId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã dừng chờ khách",
                fieldWaitService.stop(scheduleId, userDetails.getId())));
    }
}
