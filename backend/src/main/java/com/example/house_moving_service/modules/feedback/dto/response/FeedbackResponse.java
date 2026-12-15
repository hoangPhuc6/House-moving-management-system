package com.example.house_moving_service.modules.feedback.dto.response;

import com.example.house_moving_service.modules.feedback.enums.FeedbackStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.time.LocalDateTime;

/**
 * Đánh giá. Danh sách công khai chỉ có id, rating, comment, customerDisplayName (tên đã rút gọn), createdAt; bản cho
 * khách / Admin có thêm đơn, trạng thái và (Admin) họ tên đầy đủ.
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FeedbackResponse(
        Integer id,
        Integer bookingId,
        String bookingCode,
        Integer rating,
        String comment,
        FeedbackStatus status,
        Long customerId,
        String customerName,
        String customerDisplayName,
        LocalDateTime createdAt
) {
}
