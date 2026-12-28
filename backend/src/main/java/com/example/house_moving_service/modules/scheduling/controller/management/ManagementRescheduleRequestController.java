package com.example.house_moving_service.modules.scheduling.controller.management;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.scheduling.dto.request.ApproveRescheduleRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.RejectRescheduleRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.RescheduleRequestResponse;
import com.example.house_moving_service.modules.scheduling.service.RescheduleRequestService;
import com.example.house_moving_service.security.access.StaffOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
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

import java.util.List;

@RestController
@RequestMapping("/api/v1/management/reschedule-requests")
@StaffOnly
@RequiredArgsConstructor
@Tag(name = "Management - Reschedule requests", description = "Điều phối xử lý yêu cầu đổi lịch của khách")
@SecurityRequirement(name = "bearerAuth")
public class ManagementRescheduleRequestController {

    private final RescheduleRequestService rescheduleRequestService;

    @GetMapping
    @Operation(summary = "Yêu cầu đổi lịch đang chờ xử lý", description = "Của mọi đơn, gửi trước xếp trước.")
    public ResponseEntity<ApiResponse<List<RescheduleRequestResponse>>> pending() {
        return ResponseEntity.ok(ApiResponse.ok(rescheduleRequestService.getPending()));
    }

    @PatchMapping("/{requestId}/approve")
    @Operation(
            summary = "Duyệt yêu cầu, đổi lịch luôn",
            description = "Giờ đi mới thiếu xe hoặc người → 409 (4010); đội đã xếp bận ở giờ mới thì đơn về chờ xếp lại. Lịch khảo sát "
                    + "mới mà người khảo sát bận → 409, gửi staffId để đổi người. Yêu cầu đã xử lý → 409 (8028)."
    )
    public ResponseEntity<ApiResponse<RescheduleRequestResponse>> approve(
            @PathVariable Integer requestId,
            @RequestBody(required = false) ApproveRescheduleRequest request,
            @AuthenticationPrincipal CustomUserDetails user) {
        Long staffId = request != null ? request.staffId() : null;
        return ResponseEntity.ok(ApiResponse.success("Đã duyệt yêu cầu đổi lịch",
                rescheduleRequestService.approve(requestId, staffId, user.getId())));
    }

    @PatchMapping("/{requestId}/reject")
    @Operation(summary = "Từ chối yêu cầu, giữ lịch cũ", description = "Bắt buộc lý do, khách đọc được.")
    public ResponseEntity<ApiResponse<RescheduleRequestResponse>> reject(
            @PathVariable Integer requestId,
            @Valid @RequestBody RejectRescheduleRequest request,
            @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(ApiResponse.success("Đã từ chối yêu cầu đổi lịch",
                rescheduleRequestService.reject(requestId, request.reason(), user.getId())));
    }
}
