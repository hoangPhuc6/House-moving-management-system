package com.example.house_moving_service.modules.claim.controller.client;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.claim.dto.response.ClaimEligibilityResponse;
import com.example.house_moving_service.modules.claim.dto.response.ClaimResponse;
import com.example.house_moving_service.modules.claim.service.ClaimService;
import com.example.house_moving_service.security.access.CustomerOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/bookings/{bookingId}/claims")
@CustomerOnly
@RequiredArgsConstructor
@Tag(name = "Booking - Claims", description = "Khách khiếu nại hư hỏng / mất đồ sau khi bàn giao (đơn trọn gói)")
@SecurityRequirement(name = "bearerAuth")
public class CustomerClaimController {

    private final ClaimService claimService;

    @GetMapping("/eligibility")
    @Operation(summary = "Có khiếu nại được không",
            description = "canClaim, lý do nếu không được, hạn khiếu nại (xác nhận quyết toán + claim_window_hours, mặc định 48 giờ), "
                    + "khiếu nại đang xử lý của đơn.")
    public ResponseEntity<ApiResponse<ClaimEligibilityResponse>> eligibility(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(claimService.getEligibility(bookingId, userDetails.getId())));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Gửi khiếu nại",
            description = "Field multipart: description (bắt buộc, tối đa 5000 ký tự), files (không bắt buộc, nhiều tệp, tối đa 10; "
                    + "ảnh JPEG / PNG / WEBP / HEIC ≤ 10MB, video MP4 / MOV ≤ 50MB, cả request ≤ 55MB). Chỉ đơn FULL_PACKAGE, đã xác nhận "
                    + "quyết toán, còn hạn khiếu nại (10003); đơn đang có khiếu nại chưa xử lý xong → 409 (10004). Tiền đền không trừ vào "
                    + "số phải thanh toán của đơn.")
    public ResponseEntity<ApiResponse<ClaimResponse>> create(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @RequestParam("description") String description,
            @RequestParam(value = "files", required = false) List<MultipartFile> files,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Đã gửi khiếu nại",
                claimService.create(bookingId, description, files, userDetails.getId())));
    }

    @GetMapping
    @Operation(summary = "Các khiếu nại của đơn",
            description = "Mới nhất trước. Số tiền đền và ghi chú xử lý chỉ hiện khi khiếu nại đã APPROVED / REJECTED.")
    public ResponseEntity<ApiResponse<List<ClaimResponse>>> list(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(claimService.getMyClaims(bookingId, userDetails.getId())));
    }

    @GetMapping("/{claimId}")
    @Operation(summary = "Chi tiết khiếu nại")
    public ResponseEntity<ApiResponse<ClaimResponse>> get(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @Parameter(description = "ID khiếu nại", required = true) @PathVariable Integer claimId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(claimService.getMyClaim(bookingId, claimId, userDetails.getId())));
    }

    @PostMapping(value = "/{claimId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Bổ sung minh chứng",
            description = "Khi khiếu nại còn OPEN / INVESTIGATING. Field multipart files (một hoặc nhiều tệp); tổng tối đa 10 tệp mỗi khiếu nại.")
    public ResponseEntity<ApiResponse<ClaimResponse>> addEvidence(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @Parameter(description = "ID khiếu nại", required = true) @PathVariable Integer claimId,
            @RequestParam("files") List<MultipartFile> files,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Đã bổ sung minh chứng",
                claimService.addEvidence(bookingId, claimId, files, userDetails.getId())));
    }
}
