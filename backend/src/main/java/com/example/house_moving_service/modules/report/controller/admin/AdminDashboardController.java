package com.example.house_moving_service.modules.report.controller.admin;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.report.dto.response.DashboardResponse;
import com.example.house_moving_service.modules.report.service.DashboardService;
import com.example.house_moving_service.security.access.AdminOnly;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/admin/dashboard")
@AdminOnly
@RequiredArgsConstructor
@Tag(name = "Admin - Dashboard", description = "Số liệu tổng hợp: đơn, doanh thu, công nợ, dịch vụ, đánh giá, khiếu nại")
@SecurityRequirement(name = "bearerAuth")
public class AdminDashboardController {

    private final DashboardService dashboardService;

    @GetMapping
    @Operation(summary = "Dashboard",
            description = "from / to (yyyy-MM-dd, tính cả hai đầu; mặc định 30 ngày gần nhất, tối đa 366 ngày). Số đơn theo trạng thái "
                    + "(hiện tại và đơn tạo trong khoảng), doanh thu theo phiếu SUCCESS (cọc + thanh toán cuối − hoàn, kèm từng ngày), "
                    + "công nợ hiện tại, top dịch vụ (top, mặc định 5), điểm đánh giá, khiếu nại.")
    public ResponseEntity<ApiResponse<DashboardResponse>> getDashboard(
            @Parameter(description = "Từ ngày, vd 2026-12-01") @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Đến ngày, vd 2026-12-31") @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "Số dịch vụ phổ biến cần lấy (1–20)") @RequestParam(required = false) Integer top) {
        return ResponseEntity.ok(ApiResponse.success(dashboardService.getDashboard(from, to, top)));
    }
}
