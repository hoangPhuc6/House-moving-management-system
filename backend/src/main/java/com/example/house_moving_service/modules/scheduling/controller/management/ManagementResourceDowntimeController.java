package com.example.house_moving_service.modules.scheduling.controller.management;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateResourceDowntimeRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.ResourceDowntimeFilterRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.UpdateResourceDowntimeRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.ResourceDowntimeResponse;
import com.example.house_moving_service.modules.scheduling.service.ResourceDowntimeService;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/management/resource-downtimes")
@StaffOnly
@RequiredArgsConstructor
@Tag(name = "Management - Resource downtimes", description = "Lịch nghỉ: xe bảo dưỡng / sửa chữa / đăng kiểm, nhân viên nghỉ phép / ốm")
@SecurityRequirement(name = "bearerAuth")
public class ManagementResourceDowntimeController {

    private final ResourceDowntimeService downtimeService;

    @PostMapping
    @Operation(
            summary = "Tạo lịch nghỉ",
            description = "target VEHICLE + vehicleId (MAINTENANCE / REPAIR / INSPECTION / OTHER) hoặc STAFF + staffUserId = users.id "
                    + "(LEAVE / SICK / OTHER). Ngày tính cả hai đầu, tối đa 366 ngày. Xe / người còn ở chuyến chưa bàn giao "
                    + "trùng ngày → 409 (8303) kèm mã đơn."
    )
    public ResponseEntity<ApiResponse<ResourceDowntimeResponse>> create(
            @Valid @RequestBody CreateResourceDowntimeRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Tạo lịch nghỉ thành công",
                downtimeService.create(request, userDetails.getId())));
    }

    @GetMapping
    @Operation(summary = "Danh sách lịch nghỉ", description = "Lọc theo target, reason, vehicleId, staffUserId, from / to "
            + "(lịch nghỉ giao với khoảng ngày). Mặc định ngày bắt đầu mới nhất trước.")
    public ResponseEntity<ApiResponse<PageResponse<ResourceDowntimeResponse>>> search(
            @ParameterObject ResourceDowntimeFilterRequest filter,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(downtimeService.search(filter, pageable)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết lịch nghỉ")
    public ResponseEntity<ApiResponse<ResourceDowntimeResponse>> getById(
            @Parameter(description = "ID lịch nghỉ", required = true) @PathVariable Integer id) {
        return ResponseEntity.ok(ApiResponse.success(downtimeService.getById(id)));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Sửa lịch nghỉ", description = "Đổi lý do, khoảng ngày, ghi chú; kiểm tra trùng chuyến như khi tạo.")
    public ResponseEntity<ApiResponse<ResourceDowntimeResponse>> update(
            @Parameter(description = "ID lịch nghỉ", required = true) @PathVariable Integer id,
            @Valid @RequestBody UpdateResourceDowntimeRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Cập nhật lịch nghỉ thành công", downtimeService.update(id, request)));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Xóa lịch nghỉ")
    public ResponseEntity<ApiResponse<Void>> delete(
            @Parameter(description = "ID lịch nghỉ", required = true) @PathVariable Integer id) {
        downtimeService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Xóa lịch nghỉ thành công"));
    }
}
