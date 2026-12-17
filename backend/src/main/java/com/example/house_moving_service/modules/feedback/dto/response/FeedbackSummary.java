package com.example.house_moving_service.modules.feedback.dto.response;

import lombok.Builder;

import java.math.BigDecimal;
import java.util.Map;

/** Điểm trung bình (2 chữ số thập phân, null khi chưa có đánh giá), số đánh giá và số đánh giá theo từng điểm 1–5. */
@Builder
public record FeedbackSummary(
        long total,
        BigDecimal averageRating,
        Map<Integer, Long> byRating,
        long hidden
) {
}
