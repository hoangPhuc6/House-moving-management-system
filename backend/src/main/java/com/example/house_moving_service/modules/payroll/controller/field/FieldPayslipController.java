package com.example.house_moving_service.modules.payroll.controller.field;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollDetailResponse;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollSummaryResponse;
import com.example.house_moving_service.modules.payroll.service.PayslipService;
import com.example.house_moving_service.security.access.MoverOnly;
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
@RequestMapping("/api/v1/field/payslips")
@MoverOnly
@RequiredArgsConstructor
@Tag(name = "Field - Payslips", description = "Nhân viên xem phiếu lương của mình")
@SecurityRequirement(name = "bearerAuth")
public class FieldPayslipController {

    private final PayslipService payslipService;

    @GetMapping
    @Operation(summary = "Phiếu lương của tôi", description = "Chỉ các tháng đã duyệt hoặc đã trả, mới nhất trước.")
    public ResponseEntity<ApiResponse<List<PayrollSummaryResponse>>> getMine(
            @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(ApiResponse.success(payslipService.getMine(user.getId())));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết phiếu lương của tôi", description = "Của người khác hoặc chưa duyệt → 404.")
    public ResponseEntity<ApiResponse<PayrollDetailResponse>> getDetail(
            @PathVariable Integer id, @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(ApiResponse.success(payslipService.getMyDetail(id, user.getId())));
    }
}
