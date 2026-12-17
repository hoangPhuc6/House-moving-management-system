package com.example.house_moving_service.modules.feedback.controller.admin;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.feedback.dto.request.FeedbackFilterRequest;
import com.example.house_moving_service.modules.feedback.dto.request.UpdateFeedbackStatusRequest;
import com.example.house_moving_service.modules.feedback.dto.response.FeedbackResponse;
import com.example.house_moving_service.modules.feedback.service.FeedbackAdminService;
import com.example.house_moving_service.security.access.AdminOnly;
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
@RequestMapping("/api/v1/admin/feedback")
@AdminOnly
@RequiredArgsConstructor
@Tag(name = "Admin - Feedback", description = "Admin xem và ẩn / hiện đánh giá")
@SecurityRequirement(name = "bearerAuth")
public class AdminFeedbackController {

    private final FeedbackAdminService feedbackAdminService;

    @GetMapping
    @Operation(summary = "Danh sách đánh giá",
            description = "Mọi đánh giá (cả HIDDEN). Lọc theo status, rating, keyword (mã đơn), from / to (ngày đánh giá).")
    public ResponseEntity<ApiResponse<PageResponse<FeedbackResponse>>> search(
            @ParameterObject FeedbackFilterRequest filter,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(feedbackAdminService.search(filter, pageable)));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Ẩn / hiện đánh giá", description = "status VISIBLE hoặc HIDDEN. Đánh giá ẩn không hiện công khai nhưng vẫn tính trong dashboard.")
    public ResponseEntity<ApiResponse<FeedbackResponse>> updateStatus(
            @Parameter(description = "ID đánh giá", required = true) @PathVariable Integer id,
            @Valid @RequestBody UpdateFeedbackStatusRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã cập nhật đánh giá",
                feedbackAdminService.updateStatus(id, request.getStatus(), userDetails.getId())));
    }
}
