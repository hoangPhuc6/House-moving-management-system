package com.example.house_moving_service.modules.claim.controller.management;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.claim.dto.request.ClaimFilterRequest;
import com.example.house_moving_service.modules.claim.dto.request.ClaimNoteRequest;
import com.example.house_moving_service.modules.claim.dto.request.ProposeClaimRequest;
import com.example.house_moving_service.modules.claim.dto.response.ClaimResponse;
import com.example.house_moving_service.modules.claim.service.ClaimManagementService;
import com.example.house_moving_service.security.access.StaffOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/management/claims")
@StaffOnly
@RequiredArgsConstructor
@Tag(name = "Management - Claims", description = "Điều phối xác minh khiếu nại và đề xuất tiền đền")
@SecurityRequirement(name = "bearerAuth")
public class ManagementClaimController {

    private final ClaimManagementService claimManagementService;

    @GetMapping
    @Operation(summary = "Danh sách khiếu nại",
            description = "Lọc theo status, bookingId, keyword (mã đơn), from / to (ngày gửi). Mặc định mới nhất trước.")
    public ResponseEntity<ApiResponse<PageResponse<ClaimResponse>>> search(
            @ParameterObject ClaimFilterRequest filter,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(claimManagementService.search(filter, pageable)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết khiếu nại", description = "Kèm ảnh / video minh chứng (URL có hạn).")
    public ResponseEntity<ApiResponse<ClaimResponse>> getById(
            @Parameter(description = "ID khiếu nại", required = true) @PathVariable Integer id) {
        return ResponseEntity.ok(ApiResponse.success(claimManagementService.getById(id)));
    }

    @PatchMapping("/{id}/investigate")
    @Operation(summary = "Nhận xử lý", description = "OPEN → INVESTIGATING.")
    public ResponseEntity<ApiResponse<ClaimResponse>> investigate(
            @Parameter(description = "ID khiếu nại", required = true) @PathVariable Integer id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã nhận xử lý khiếu nại",
                claimManagementService.startInvestigation(id, userDetails.getId())));
    }

    @PatchMapping("/{id}/propose")
    @Operation(summary = "Đề xuất tiền đền",
            description = "INVESTIGATING → PENDING_APPROVAL, chờ Admin duyệt. agreedAmount ≥ 0 (0 = công nhận nhưng không đền tiền), "
                    + "handlingNote = căn cứ (ảnh lúc bốc / giao, biên bản...).")
    public ResponseEntity<ApiResponse<ClaimResponse>> propose(
            @Parameter(description = "ID khiếu nại", required = true) @PathVariable Integer id,
            @Valid @RequestBody ProposeClaimRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã gửi đề xuất cho Admin duyệt",
                claimManagementService.propose(id, request, userDetails.getId())));
    }

    @PatchMapping("/{id}/reject")
    @Operation(summary = "Từ chối khiếu nại không hợp lệ",
            description = "OPEN / INVESTIGATING → REJECTED; note (lý do) bắt buộc, khách xem được.")
    public ResponseEntity<ApiResponse<ClaimResponse>> reject(
            @Parameter(description = "ID khiếu nại", required = true) @PathVariable Integer id,
            @Valid @RequestBody ClaimNoteRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã từ chối khiếu nại",
                claimManagementService.reject(id, request.getNote(), userDetails.getId())));
    }
}
