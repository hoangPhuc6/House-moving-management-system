package com.example.house_moving_service.modules.scheduling.controller.management;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.scheduling.dto.request.ResolveVehicleIncidentRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.VehicleIncidentFilterRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleIncidentResponse;
import com.example.house_moving_service.modules.scheduling.service.VehicleIncidentService;
import com.example.house_moving_service.security.access.StaffOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/management/vehicle-incidents")
@StaffOnly
@RequiredArgsConstructor
@Tag(name = "Management - Vehicle incidents", description = "Điều phối xem và xử lý sự cố xe: thay xe, thay tài xế, cho xe nghỉ sửa")
@SecurityRequirement(name = "bearerAuth")
public class ManagementVehicleIncidentController {

    private final VehicleIncidentService vehicleIncidentService;

    @GetMapping
    @Operation(summary = "Danh sách sự cố xe", description = "Lọc theo status (REPORTED / RESOLVED), kind, vehicleId, scheduleId, "
            + "from / to (ngày báo). Mặc định mới nhất trước.")
    public ResponseEntity<ApiResponse<PageResponse<VehicleIncidentResponse>>> search(
            @ParameterObject VehicleIncidentFilterRequest filter,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(vehicleIncidentService.search(filter, pageable)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết sự cố xe")
    public ResponseEntity<ApiResponse<VehicleIncidentResponse>> getById(
            @Parameter(description = "ID sự cố", required = true) @PathVariable Integer id) {
        return ResponseEntity.ok(ApiResponse.success(vehicleIncidentService.getById(id)));
    }

    @PatchMapping("/{id}/resolve")
    @Operation(
            summary = "Xử lý sự cố xe",
            description = "Sự cố phải REPORTED. Mọi trường không bắt buộc (body rỗng = sửa tại chỗ): replacementVehicleId gỡ xe hỏng "
                    + "khỏi chuyến, thêm xe thay và chuyển tài xế sang; replacementDriverUserId (users.id, role STAFF, có bằng còn hạn) "
                    + "thay tài xế của xe, nhận cờ Leader nếu người cũ là Leader; repairUntil tạo lịch nghỉ REPAIR cho xe hỏng từ hôm "
                    + "nay. Xe / người thay phải rảnh trong phần còn lại của chuyến (409 nếu trùng)."
    )
    public ResponseEntity<ApiResponse<VehicleIncidentResponse>> resolve(
            @Parameter(description = "ID sự cố", required = true) @PathVariable Integer id,
            @Valid @RequestBody(required = false) ResolveVehicleIncidentRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        ResolveVehicleIncidentRequest body = request != null ? request : new ResolveVehicleIncidentRequest();
        return ResponseEntity.ok(ApiResponse.success("Đã xử lý sự cố xe",
                vehicleIncidentService.resolve(id, body, userDetails.getId())));
    }
}
