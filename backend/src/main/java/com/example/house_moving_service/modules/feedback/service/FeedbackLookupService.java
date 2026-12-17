package com.example.house_moving_service.modules.feedback.service;

import com.example.house_moving_service.modules.feedback.dto.response.FeedbackSummary;

import java.time.LocalDateTime;

/** Tra cứu đánh giá cho module khác (dashboard M11). */
public interface FeedbackLookupService {

    /** Mọi đánh giá (cả HIDDEN) tạo trong [from, to); hidden = số đánh giá đang ẩn trong khoảng đó. */
    FeedbackSummary summarize(LocalDateTime from, LocalDateTime to);
}
