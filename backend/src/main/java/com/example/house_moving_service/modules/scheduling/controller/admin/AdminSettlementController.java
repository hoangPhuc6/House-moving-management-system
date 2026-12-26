package com.example.house_moving_service.modules.scheduling.controller.admin;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.scheduling.dto.request.ConfirmSettlementOnBehalfRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.SettlementResponse;
import com.example.house_moving_service.modules.scheduling.service.CustomerSettlementService;
import com.example.house_moving_service.security.access.AdminOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/bookings/{bookingId}/settlement")
@AdminOnly
@RequiredArgsConstructor
@Tag(name = "Admin - Settlement", description = "Xác nhận quyết toán thay khách")
@SecurityRequirement(name = "bearerAuth")
public class AdminSettlementController {

    private final CustomerSettlementService customerSettlementService;

    @PostMapping("/confirm")
    @Operation(
            summary = "Admin xác nhận quyết toán thay khách",
            description = "Khách đã nhận đồ nhưng không vào được ứng dụng để xác nhận. Cùng điều kiện với khách tự xác nhận "
                    + "(8002, 8016, 8019, 8020: khách đã từ chối thì không xác nhận thay được). Lý do bắt buộc, ghi vào nhật ký đơn. "
                    + "Hạn khiếu nại tính từ lúc này."
    )
    public ResponseEntity<ApiResponse<SettlementResponse>> confirm(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @Valid @RequestBody ConfirmSettlementOnBehalfRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã xác nhận quyết toán thay khách",
                customerSettlementService.confirmOnBehalf(bookingId, request.getReason(), userDetails.getId())));
    }
}
