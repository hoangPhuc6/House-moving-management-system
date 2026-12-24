package com.example.house_moving_service.modules.payroll.controller.admin;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.payroll.dto.request.SaveSalaryConfigRequest;
import com.example.house_moving_service.modules.payroll.dto.response.SalaryConfigResponse;
import com.example.house_moving_service.modules.payroll.dto.response.StaffSalaryResponse;
import com.example.house_moving_service.modules.payroll.service.SalaryConfigService;
import com.example.house_moving_service.security.access.AdminOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/salary-configs")
@AdminOnly
@RequiredArgsConstructor
@Tag(name = "Admin - Salary configs", description = "Mức lương từng nhân viên")
@SecurityRequirement(name = "bearerAuth")
public class AdminSalaryConfigController {

    private final SalaryConfigService salaryConfigService;

    @GetMapping
    @Operation(summary = "Mức lương của mọi nhân viên, kèm lịch sử")
    public ResponseEntity<ApiResponse<List<StaffSalaryResponse>>> findAll() {
        return ResponseEntity.ok(ApiResponse.success(salaryConfigService.findAll()));
    }

    @PutMapping("/staff/{staffId}")
    @Operation(summary = "Đặt mức lương từ một tháng",
            description = "staffId là staff.id. Cùng tháng thì ghi đè. Từ tháng đó trở đi đã có bảng lương được duyệt → 409 mã 10306.")
    public ResponseEntity<ApiResponse<SalaryConfigResponse>> save(
            @PathVariable Long staffId, @Valid @RequestBody SaveSalaryConfigRequest request,
            @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(ApiResponse.success("Đã lưu mức lương",
                salaryConfigService.save(staffId, request, user.getId())));
    }
}
