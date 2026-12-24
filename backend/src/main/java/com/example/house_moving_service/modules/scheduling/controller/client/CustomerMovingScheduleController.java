package com.example.house_moving_service.modules.scheduling.controller.client;

import com.example.house_moving_service.modules.scheduling.dto.request.CustomerRescheduleMovingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.CustomerRescheduleMovingResponse;
import com.example.house_moving_service.modules.scheduling.service.CustomerRescheduleService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
    private final CustomerRescheduleService customerRescheduleService;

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

    @PatchMapping("/{bookingId}/reschedule")
    @Operation(
            summary = "Khách dời lịch chuyển",
            description = "Miễn phí, từ lúc đặt tới trước khi xe chạy, khi còn ít nhất reschedule_lock_hours trước giờ đi hiện tại "
                    + "(không thì 8025). Giờ mới cũng phải cách bây giờ chừng đó và sau ngày khảo sát đang hẹn (8007). Đã có chuyến "
                    + "thì chuyến dời theo; đội đã xếp bận ở giờ mới thì teamReleased = true, đơn chờ Điều phối xếp lại."
    )
    public ResponseEntity<ApiResponse<CustomerRescheduleMovingResponse>> reschedule(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @Valid @RequestBody CustomerRescheduleMovingRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã dời lịch chuyển",
                customerRescheduleService.reschedule(bookingId, request, userDetails.getId())));
    }
}
