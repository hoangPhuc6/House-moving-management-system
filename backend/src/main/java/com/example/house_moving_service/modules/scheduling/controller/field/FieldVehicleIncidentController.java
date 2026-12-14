package com.example.house_moving_service.modules.scheduling.controller.field;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.scheduling.dto.request.ReportVehicleIncidentRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleIncidentResponse;
import com.example.house_moving_service.modules.scheduling.service.VehicleIncidentService;
import com.example.house_moving_service.security.access.MoverOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/field/moving-schedules/{scheduleId}/vehicle-incidents")
@MoverOnly
@RequiredArgsConstructor
@Tag(name = "Field - Vehicle incidents", description = "Nhân viên trên chuyến báo sự cố xe")
@SecurityRequirement(name = "bearerAuth")
public class FieldVehicleIncidentController {

    private final VehicleIncidentService vehicleIncidentService;

    @PostMapping
    @Operation(
            summary = "Báo sự cố xe",
            description = "Bất kỳ ai được phân công trên chuyến. vehicleId phải là xe đang chạy chuyến; kind: ENGINE / TIRE / "
                    + "ELECTRIC / BRAKE / ACCIDENT / OTHER. Đơn phải ASSIGNED / IN_TRANSIT và chưa bàn giao. Xe đã có sự cố "
                    + "chưa xử lý trên chuyến → 400 (8102). Ghi nhật ký chuyến và nhật ký đơn."
    )
    public ResponseEntity<ApiResponse<VehicleIncidentResponse>> report(
            @Parameter(description = "ID chuyến vận chuyển", required = true) @PathVariable Integer scheduleId,
            @Valid @RequestBody ReportVehicleIncidentRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Đã báo sự cố xe",
                vehicleIncidentService.report(scheduleId, request, userDetails.getId())));
    }

    @GetMapping
    @Operation(summary = "Sự cố xe của chuyến", description = "Mới nhất trước, kèm cách đã xử lý (xe / tài xế thay, ngày sửa xong).")
    public ResponseEntity<ApiResponse<List<VehicleIncidentResponse>>> getOfSchedule(
            @Parameter(description = "ID chuyến vận chuyển", required = true) @PathVariable Integer scheduleId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(vehicleIncidentService.getOfSchedule(scheduleId, userDetails.getId())));
    }
}
