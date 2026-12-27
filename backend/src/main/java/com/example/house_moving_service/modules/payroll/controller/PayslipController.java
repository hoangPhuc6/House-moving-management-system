package com.example.house_moving_service.modules.payroll.controller;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollDetailResponse;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollSummaryResponse;
import com.example.house_moving_service.modules.payroll.service.PayslipService;
import com.example.house_moving_service.security.access.EmployeeOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/payslips")
@EmployeeOnly
@RequiredArgsConstructor
@Tag(name = "Payslips", description = "Nhân viên vận chuyển và Điều phối xem phiếu lương của mình")
@SecurityRequirement(name = "bearerAuth")
public class PayslipController {

    private final PayslipService payslipService;

    @GetMapping
    @Operation(summary = "Phiếu lương của tôi", description = "Chỉ các tháng đã duyệt hoặc đã trả, mới nhất trước.")
    public ResponseEntity<ApiResponse<List<PayrollSummaryResponse>>> getMine(
            @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(ApiResponse.success(payslipService.getMine(user.getId())));
    }

    @GetMapping("/estimate")
    @Operation(summary = "Lương tạm tính tháng này", description = "Các chuyến đã bàn giao tới hiện tại và lương cơ bản "
            + "tính như làm đủ ngày công cả tháng. Chưa gồm thưởng, khấu trừ, ngày nghỉ không lương. Chưa có mức lương → data rỗng.")
    public ResponseEntity<ApiResponse<PayrollDetailResponse>> estimate(@AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(ApiResponse.success(payslipService.estimateMine(user.getId()).orElse(null)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết phiếu lương của tôi", description = "Của người khác hoặc chưa duyệt → 404.")
    public ResponseEntity<ApiResponse<PayrollDetailResponse>> getDetail(
            @PathVariable Integer id, @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(ApiResponse.success(payslipService.getMyDetail(id, user.getId())));
    }
}
