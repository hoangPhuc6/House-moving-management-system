package com.example.house_moving_service.modules.pricing.controller;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.service.QuotePreviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/pricing")
@RequiredArgsConstructor
@Tag(name = "Pricing - Preview", description = "Tính thử báo giá cho người lập báo giá, không lưu")
@SecurityRequirement(name = "bearerAuth")
public class QuotePreviewController {

    private final QuotePreviewService quotePreviewService;

    // Nhân viên (người khảo sát, trưởng nhóm) và điều phối viên lập báo giá; Admin xem trước để kiểm tra bảng giá.
    // Ghi thẳng tên vai trò theo schema mới, không dùng enum RoleCode (đang chờ phần tài khoản cập nhật).
    @PostMapping("/preview")
    @PreAuthorize("hasAnyRole('STAFF', 'COORDINATOR', 'ADMIN')")
    @Operation(summary = "Xem trước báo giá",
            description = "Nhận số liệu đã chốt (km, xe, số người, giờ, lầu, hẻm, vật tư, dịch vụ thêm, khoản ngoài bảng giá), "
                    + "tính theo bảng giá hiện tại, trả các dòng báo giá, tổng, cọc và căn cứ báo giá. Không lưu gì. "
                    + "Dữ liệu sai trả 400 kèm mã lỗi (3001, 3007–3017).")
    public ResponseEntity<ApiResponse<PricingResult>> preview(@RequestBody PricingInput input) {
        return ResponseEntity.ok(ApiResponse.success(quotePreviewService.preview(input)));
    }
}
