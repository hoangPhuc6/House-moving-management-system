package com.example.house_moving_service.modules.feedback.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.feedback.dto.request.CreateFeedbackRequest;
import com.example.house_moving_service.modules.feedback.dto.response.FeedbackResponse;
import com.example.house_moving_service.modules.feedback.dto.response.FeedbackSummary;
import org.springframework.data.domain.Pageable;

/** Khách đánh giá đơn của mình và mọi người xem đánh giá công khai. */
public interface FeedbackService {

    /**
     * Đánh giá một lần cho đơn COMPLETED của chính mình (ERR_FEEDBACK_NOT_ALLOWED / ERR_BOOKING_FORBIDDEN); đã đánh giá
     * → ERR_FEEDBACK_EXISTS. Không sửa được sau khi gửi.
     */
    FeedbackResponse create(Integer bookingId, CreateFeedbackRequest request, Long customerUserId);

    /** Đánh giá của đơn mình; chưa đánh giá → ERR_FEEDBACK_NOT_FOUND. */
    FeedbackResponse getMine(Integer bookingId, Long customerUserId);

    /** Đánh giá VISIBLE, mới nhất trước, tên khách rút gọn. */
    PageResponse<FeedbackResponse> listPublic(Pageable pageable);

    /** Điểm trung bình và phân bố điểm của các đánh giá VISIBLE. */
    FeedbackSummary publicSummary();
}
