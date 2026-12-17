package com.example.house_moving_service.modules.feedback.controller.client;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.feedback.dto.request.CreateFeedbackRequest;
import com.example.house_moving_service.modules.feedback.dto.response.FeedbackResponse;
import com.example.house_moving_service.modules.feedback.service.FeedbackService;
import com.example.house_moving_service.security.access.CustomerOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bookings/{bookingId}/feedback")
@CustomerOnly
@RequiredArgsConstructor
@Tag(name = "Booking - Feedback", description = "Khách đánh giá đơn đã hoàn tất")
@SecurityRequirement(name = "bearerAuth")
public class CustomerFeedbackController {

    private final FeedbackService feedbackService;

    @PostMapping
    @Operation(summary = "Đánh giá đơn",
            description = "Đơn phải COMPLETED và là của mình. Mỗi đơn đánh giá đúng một lần (409 nếu đã có), không sửa được. "
                    + "rating 1–5, comment tối đa 2000 ký tự.")
    public ResponseEntity<ApiResponse<FeedbackResponse>> create(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @Valid @RequestBody CreateFeedbackRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Cảm ơn bạn đã đánh giá",
                feedbackService.create(bookingId, request, userDetails.getId())));
    }

    @GetMapping
    @Operation(summary = "Đánh giá của đơn", description = "Chưa đánh giá → 404 (10101).")
    public ResponseEntity<ApiResponse<FeedbackResponse>> getMine(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.ok(feedbackService.getMine(bookingId, userDetails.getId())));
    }
}
