package com.example.house_moving_service.modules.feedback.controller.client;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.feedback.dto.response.FeedbackResponse;
import com.example.house_moving_service.modules.feedback.dto.response.FeedbackSummary;
import com.example.house_moving_service.modules.feedback.service.FeedbackService;
import com.example.house_moving_service.security.access.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/feedback")
@AuthenticatedUser
@RequiredArgsConstructor
@Tag(name = "Feedback", description = "Đánh giá công khai của khách")
@SecurityRequirement(name = "bearerAuth")
public class FeedbackController {

    private final FeedbackService feedbackService;

    @GetMapping
    @Operation(summary = "Đánh giá công khai", description = "Chỉ đánh giá VISIBLE, mới nhất trước; tên khách rút gọn (vd \"An N.\").")
    public ResponseEntity<ApiResponse<PageResponse<FeedbackResponse>>> list(
            @ParameterObject @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.ok(feedbackService.listPublic(pageable)));
    }

    @GetMapping("/summary")
    @Operation(summary = "Điểm đánh giá trung bình", description = "Trên các đánh giá VISIBLE: tổng số, điểm trung bình, số đánh giá từng mức 1–5.")
    public ResponseEntity<ApiResponse<FeedbackSummary>> summary() {
        return ResponseEntity.ok(ApiResponse.ok(feedbackService.publicSummary()));
    }
}
