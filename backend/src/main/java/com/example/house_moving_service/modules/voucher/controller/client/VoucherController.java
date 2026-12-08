package com.example.house_moving_service.modules.voucher.controller.client;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.voucher.dto.response.VoucherCheckResponse;
import com.example.house_moving_service.modules.voucher.service.VoucherCheckService;
import com.example.house_moving_service.security.access.CustomerOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/vouchers")
@CustomerOnly
@RequiredArgsConstructor
@Tag(name = "Customer - Vouchers", description = "Khách kiểm tra mã voucher trước khi đặt đơn")
public class VoucherController {

    private final VoucherCheckService voucherCheckService;

    @GetMapping("/check")
    @Operation(summary = "Kiểm tra mã voucher",
            description = "Luôn trả 200. valid = false kèm result: NOT_FOUND, INACTIVE, NOT_STARTED, ENDED, "
                    + "WRONG_SERVICE_MODE, TOTAL_LIMIT_REACHED, CUSTOMER_LIMIT_REACHED và message để hiện cho khách. "
                    + "serviceMode (FULL_PACKAGE / TRUCK_ONLY) không bắt buộc; không truyền thì bỏ qua bước kiểm gói. "
                    + "Chỉ kiểm, không giữ lượt: lượt chỉ bị trừ khi đặt đơn thành công.")
    public ResponseEntity<ApiResponse<VoucherCheckResponse>> check(
            @RequestParam String code,
            @RequestParam(required = false) ServiceMode serviceMode,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success(
                voucherCheckService.check(code, serviceMode, userDetails.getId())));
    }
}
