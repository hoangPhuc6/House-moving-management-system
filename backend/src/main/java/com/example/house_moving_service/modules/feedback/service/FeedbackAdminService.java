package com.example.house_moving_service.modules.feedback.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.feedback.dto.request.FeedbackFilterRequest;
import com.example.house_moving_service.modules.feedback.dto.response.FeedbackResponse;
import com.example.house_moving_service.modules.feedback.enums.FeedbackStatus;
import org.springframework.data.domain.Pageable;

/** Admin xem mọi đánh giá và ẩn / hiện. */
public interface FeedbackAdminService {

    PageResponse<FeedbackResponse> search(FeedbackFilterRequest filter, Pageable pageable);

    /** Đổi VISIBLE ↔ HIDDEN, ghi booking_audit_logs. Không tồn tại → ERR_FEEDBACK_NOT_FOUND. */
    FeedbackResponse updateStatus(Integer id, FeedbackStatus status, Long adminUserId);
}
