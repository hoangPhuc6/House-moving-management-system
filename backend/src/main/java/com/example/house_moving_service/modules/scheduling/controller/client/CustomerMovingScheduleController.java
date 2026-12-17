package com.example.house_moving_service.modules.scheduling.controller.client;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.CustomerMovingHistoryResponse;
import com.example.house_moving_service.modules.scheduling.service.MovingHistoryService;
import com.example.house_moving_service.security.access.CustomerOnly;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bookings")
@CustomerOnly
@RequiredArgsConstructor
@Tag(name = "Booking - Moving", description = "Khách hàng theo dõi chuyến vận chuyển của đơn mình")
@SecurityRequirement(name = "bearerAuth")
public class CustomerMovingScheduleController {

    private final MovingHistoryService movingHistoryService;

    @GetMapping("/{bookingId}/moving-history")
    @Operation(
            summary = "Lịch sử vận chuyển của đơn",
            description = "Chuyến của đơn (null nếu chưa xếp lịch): bước hiện trường (fieldStage), giờ hẹn / thực tế, delayMinutes, "
                    + "thời gian chờ và phí chờ, biển số xe, họ tên và số điện thoại Leader; các sự cố xe của chuyến (không có mô tả nội bộ). "
                    + "Khi đơn đang IN_TRANSIT, frontend gọi lại mỗi 30–60 giây."
    )
    public ResponseEntity<ApiResponse<CustomerMovingHistoryResponse>> getHistory(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(movingHistoryService.getCustomerHistory(bookingId, userDetails.getId())));
    }
}
