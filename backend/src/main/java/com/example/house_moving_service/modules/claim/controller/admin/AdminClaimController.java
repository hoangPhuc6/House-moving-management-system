package com.example.house_moving_service.modules.claim.controller.admin;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.claim.dto.request.ClaimNoteRequest;
import com.example.house_moving_service.modules.claim.dto.response.ClaimResponse;
import com.example.house_moving_service.modules.claim.service.ClaimManagementService;
import com.example.house_moving_service.security.access.AdminOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/claims")
@AdminOnly
@RequiredArgsConstructor
@Tag(name = "Admin - Claims", description = "Admin duyệt đề xuất tiền đền khiếu nại")
@SecurityRequirement(name = "bearerAuth")
public class AdminClaimController {

    private final ClaimManagementService claimManagementService;

    @PatchMapping("/{id}/approve")
    @Operation(summary = "Duyệt tiền đền",
            description = "PENDING_APPROVAL → APPROVED với số tiền Điều phối đề xuất; ghi approved_by, resolved_at. note không bắt buộc. "
                    + "Muốn đổi số tiền thì trả lại (return). Body có thể bỏ trống.")
    public ResponseEntity<ApiResponse<ClaimResponse>> approve(
            @Parameter(description = "ID khiếu nại", required = true) @PathVariable Integer id,
            @Valid @RequestBody(required = false) ClaimNoteRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã duyệt khiếu nại",
                claimManagementService.approve(id, request != null ? request.getNote() : null, userDetails.getId())));
    }

    @PatchMapping("/{id}/return")
    @Operation(summary = "Trả lại để xác minh thêm",
            description = "PENDING_APPROVAL → INVESTIGATING, xóa số tiền đề xuất; note (lý do trả lại) bắt buộc.")
    public ResponseEntity<ApiResponse<ClaimResponse>> returnToInvestigation(
            @Parameter(description = "ID khiếu nại", required = true) @PathVariable Integer id,
            @Valid @RequestBody ClaimNoteRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã trả lại đề xuất",
                claimManagementService.returnToInvestigation(id, request.getNote(), userDetails.getId())));
    }

    @PatchMapping("/{id}/reject")
    @Operation(summary = "Từ chối đề xuất", description = "PENDING_APPROVAL → REJECTED; note (lý do) bắt buộc, khách xem được.")
    public ResponseEntity<ApiResponse<ClaimResponse>> reject(
            @Parameter(description = "ID khiếu nại", required = true) @PathVariable Integer id,
            @Valid @RequestBody ClaimNoteRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã từ chối khiếu nại",
                claimManagementService.rejectProposal(id, request.getNote(), userDetails.getId())));
    }
}
