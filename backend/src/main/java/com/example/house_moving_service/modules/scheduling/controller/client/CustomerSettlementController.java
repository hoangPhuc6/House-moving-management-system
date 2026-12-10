package com.example.house_moving_service.modules.scheduling.controller.client;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.SettlementResponse;
import com.example.house_moving_service.modules.scheduling.service.CustomerSettlementService;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bookings/{bookingId}/settlement")
@CustomerOnly
@RequiredArgsConstructor
@Tag(name = "Booking - Settlement", description = "Khách xem và xác nhận quyết toán sau khi giao")
@SecurityRequirement(name = "bearerAuth")
public class CustomerSettlementController {

    private final CustomerSettlementService customerSettlementService;

    @GetMapping
    @Operation(
            summary = "Xem quyết toán",
            description = "Bản quyết toán chờ khách (nếu có) hoặc bản đang hiệu lực, phí chờ, cọc, số còn phải trả "
                    + "(finalAmount + waitFee − depositAmount), Leader đã gửi chưa, khách đã xác nhận chưa. "
                    + "Đơn của người khác → 403 (4004)."
    )
    public ResponseEntity<ApiResponse<SettlementResponse>> get(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(customerSettlementService.get(bookingId, userDetails.getId())));
    }

    @PostMapping("/confirm")
    @Operation(
            summary = "Xác nhận quyết toán",
            description = "Một lần: có bản quyết toán chờ khách thì chấp nhận luôn bản đó; ghi mốc xác nhận bàn giao, đơn "
                    + "→ PENDING_PAYMENT_OR_CLAIM, bắt đầu tính hạn khiếu nại. Chuyến chưa tới nơi → 8002; Leader chưa "
                    + "gửi quyết toán → 8019; đã từ chối bản quyết toán mới nhất → 8020 (chờ Leader gửi lại); đồng hồ chờ "
                    + "còn chạy → 8016. Không đồng ý thì từ chối bản quyết toán qua API báo giá, Leader gửi lại."
    )
    public ResponseEntity<ApiResponse<SettlementResponse>> confirm(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã xác nhận quyết toán",
                customerSettlementService.confirm(bookingId, userDetails.getId())));
    }
}
