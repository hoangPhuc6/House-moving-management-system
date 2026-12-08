package com.example.house_moving_service.modules.voucher.controller.admin;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.voucher.dto.request.SaveVoucherRequest;
import com.example.house_moving_service.modules.voucher.dto.request.UpdateVoucherActiveRequest;
import com.example.house_moving_service.modules.voucher.dto.request.VoucherFilterRequest;
import com.example.house_moving_service.modules.voucher.dto.response.VoucherResponse;
import com.example.house_moving_service.modules.voucher.service.VoucherAdminService;
import com.example.house_moving_service.security.access.AdminOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/vouchers")
@AdminOnly
@RequiredArgsConstructor
@Tag(name = "Admin - Vouchers", description = "APIs quản lý voucher khuyến mãi dành cho Quản trị viên")
public class AdminVoucherController {

    private final VoucherAdminService voucherAdminService;

    @GetMapping
    @Operation(summary = "Danh sách voucher",
            description = "Lọc không bắt buộc: keyword (một phần mã hoặc tên), isActive, period (UPCOMING / RUNNING / "
                    + "ENDED so với thời điểm hiện tại). Mỗi dòng có usedCount = số đơn đang giữ voucher, không tính "
                    + "đơn CANCELLED / EXPIRED.")
    public ResponseEntity<ApiResponse<PageResponse<VoucherResponse>>> search(
            @ParameterObject VoucherFilterRequest filter,
            @ParameterObject @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(voucherAdminService.search(filter, pageable)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết voucher kèm số lượt đã dùng")
    public ResponseEntity<ApiResponse<VoucherResponse>> getById(@PathVariable Integer id) {
        return ResponseEntity.ok(ApiResponse.success(voucherAdminService.getById(id)));
    }

    @PostMapping
    @Operation(summary = "Tạo voucher",
            description = "Mã được đổi sang chữ in hoa, dài 3–30 ký tự gồm chữ, số, '-', '_', không trùng (409 mã 3021). "
                    + "PERCENTAGE: mức giảm 1–100, có thể kèm trần giảm; FIXED_AMOUNT: số tiền giảm, không có trần. "
                    + "Ngày kết thúc phải sau ngày bắt đầu. Để trống: minOrderValue = 0, serviceMode = cả hai gói, "
                    + "usageLimitTotal = không giới hạn, usageLimitPerCustomer = 1. Voucher mới ở trạng thái bật.")
    public ResponseEntity<ApiResponse<VoucherResponse>> create(
            @Valid @RequestBody SaveVoucherRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        VoucherResponse response = voucherAdminService.create(request, userDetails.getId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Tạo voucher thành công", response));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Sửa voucher (ghi đè toàn bộ)",
            description = "Voucher chưa có lượt dùng sửa được mọi trường. Đã có lượt dùng (locked = true) thì chỉ sửa "
                    + "tên, mô tả, ngày kết thúc, giới hạn lượt; đổi mã, kiểu giảm, mức giảm, trần giảm, đơn tối thiểu, "
                    + "gói áp dụng hoặc ngày bắt đầu → 409 mã 3023. Giới hạn tổng lượt không được nhỏ hơn số lượt đã dùng. "
                    + "Không bật / tắt qua API này.")
    public ResponseEntity<ApiResponse<VoucherResponse>> update(
            @PathVariable Integer id,
            @Valid @RequestBody SaveVoucherRequest request) {
        VoucherResponse response = voucherAdminService.update(id, request);
        return ResponseEntity.ok(ApiResponse.success("Cập nhật voucher thành công", response));
    }

    @PatchMapping("/{id}/active")
    @Operation(summary = "Bật / tắt voucher",
            description = "Tắt thì khách không nhập được mã nữa; đơn đã giữ voucher vẫn được giảm khi lập báo giá.")
    public ResponseEntity<ApiResponse<VoucherResponse>> setActive(
            @PathVariable Integer id,
            @Valid @RequestBody UpdateVoucherActiveRequest request) {
        VoucherResponse response = voucherAdminService.setActive(id, request.getIsActive());
        return ResponseEntity.ok(ApiResponse.success("Đổi trạng thái voucher thành công", response));
    }
}
