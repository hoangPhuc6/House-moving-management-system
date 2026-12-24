package com.example.house_moving_service.modules.payroll.controller.admin;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.payroll.dto.request.AddAdjustmentRequest;
import com.example.house_moving_service.modules.payroll.dto.request.GeneratePayrollRequest;
import com.example.house_moving_service.modules.payroll.dto.request.UpdatePayrollTripRequest;
import com.example.house_moving_service.modules.payroll.dto.request.UpdateUnpaidDaysRequest;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollDetailResponse;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollMonthResponse;
import com.example.house_moving_service.modules.payroll.service.PayrollService;
import com.example.house_moving_service.security.access.AdminOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;

@RestController
@RequestMapping("/api/v1/admin/payrolls")
@AdminOnly
@RequiredArgsConstructor
@Tag(name = "Admin - Payrolls", description = "Bảng lương nhân viên theo tháng")
@SecurityRequirement(name = "bearerAuth")
public class AdminPayrollController {

    private final PayrollService payrollService;

    @GetMapping
    @Operation(summary = "Bảng lương cả tháng", description = "month dạng yyyy-MM. ended = false thì chưa duyệt được.")
    public ResponseEntity<ApiResponse<PayrollMonthResponse>> getMonth(@RequestParam YearMonth month) {
        return ResponseEntity.ok(ApiResponse.success(payrollService.getMonth(month)));
    }

    @PostMapping("/generate")
    @Operation(summary = "Lập / tính lại bảng lương tháng",
            description = "Lấy các chuyến khách xác nhận bàn giao trong tháng. Bảng nháp được tính lại (giữ ngày nghỉ, khoản "
                    + "cộng / trừ và giờ công Admin đã sửa tay); bảng đã duyệt / đã trả giữ nguyên.")
    public ResponseEntity<ApiResponse<PayrollMonthResponse>> generate(
            @Valid @RequestBody GeneratePayrollRequest request, @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(ApiResponse.success("Đã tính bảng lương",
                payrollService.generate(request.getMonth(), user.getId())));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết bảng lương một nhân viên")
    public ResponseEntity<ApiResponse<PayrollDetailResponse>> getDetail(@PathVariable Integer id) {
        return ResponseEntity.ok(ApiResponse.success(payrollService.getDetail(id)));
    }

    @PatchMapping("/{id}/unpaid-days")
    @Operation(summary = "Nhập số ngày nghỉ không lương", description = "Lương cơ bản và mức công đã gồm cùng giảm theo ngày công.")
    public ResponseEntity<ApiResponse<PayrollDetailResponse>> updateUnpaidDays(
            @PathVariable Integer id, @Valid @RequestBody UpdateUnpaidDaysRequest request) {
        return ResponseEntity.ok(ApiResponse.success(payrollService.updateUnpaidDays(id, request)));
    }

    @PutMapping("/{id}/trips/{tripId}")
    @Operation(summary = "Nhập giờ công một chuyến", description = "Bắt buộc với người bị thay giữa chuyến (needsReview = true).")
    public ResponseEntity<ApiResponse<PayrollDetailResponse>> updateTrip(
            @PathVariable Integer id, @PathVariable Integer tripId, @Valid @RequestBody UpdatePayrollTripRequest request) {
        return ResponseEntity.ok(ApiResponse.success(payrollService.updateTrip(id, tripId, request)));
    }

    @PostMapping("/{id}/adjustments")
    @Operation(summary = "Thêm khoản thưởng / khấu trừ",
            description = "BONUS cộng; ADVANCE, DAMAGE, INSURANCE, TAX trừ. DAMAGE tối đa 30% lương sau bảo hiểm và thuế (10305).")
    public ResponseEntity<ApiResponse<PayrollDetailResponse>> addAdjustment(
            @PathVariable Integer id, @Valid @RequestBody AddAdjustmentRequest request,
            @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(payrollService.addAdjustment(id, request, user.getId())));
    }

    @DeleteMapping("/{id}/adjustments/{adjustmentId}")
    @Operation(summary = "Xóa khoản thưởng / khấu trừ")
    public ResponseEntity<ApiResponse<PayrollDetailResponse>> removeAdjustment(
            @PathVariable Integer id, @PathVariable Integer adjustmentId) {
        return ResponseEntity.ok(ApiResponse.success(payrollService.removeAdjustment(id, adjustmentId)));
    }

    @PatchMapping("/{id}/approve")
    @Operation(summary = "Duyệt, khóa số", description = "Chỉ khi tháng đã hết, không còn chuyến chờ nhập giờ, số liệu không đổi (10304).")
    public ResponseEntity<ApiResponse<PayrollDetailResponse>> approve(
            @PathVariable Integer id, @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(ApiResponse.success("Đã duyệt bảng lương", payrollService.approve(id, user.getId())));
    }

    @PatchMapping("/{id}/reopen")
    @Operation(summary = "Mở lại bảng đã duyệt để sửa")
    public ResponseEntity<ApiResponse<PayrollDetailResponse>> reopen(
            @PathVariable Integer id, @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(ApiResponse.success("Đã mở lại bảng lương", payrollService.reopen(id, user.getId())));
    }

    @PatchMapping("/{id}/pay")
    @Operation(summary = "Ghi nhận đã trả lương")
    public ResponseEntity<ApiResponse<PayrollDetailResponse>> markPaid(
            @PathVariable Integer id, @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(ApiResponse.success("Đã ghi nhận trả lương", payrollService.markPaid(id, user.getId())));
    }
}
