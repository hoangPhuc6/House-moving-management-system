package com.example.house_moving_service.modules.feedback.service.impl;

import com.example.house_moving_service.modules.feedback.dto.response.FeedbackResponse;
import com.example.house_moving_service.modules.feedback.dto.response.FeedbackSummary;
import com.example.house_moving_service.modules.feedback.entity.BookingFeedback;
import com.example.house_moving_service.modules.feedback.repository.BookingFeedbackRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
class FeedbackMapper {

    /** Bản đầy đủ cho khách (của mình) và Admin. Đơn, khách phải đã được fetch hoặc còn trong transaction. */
    FeedbackResponse toResponse(BookingFeedback feedback) {
        String name = fullName(feedback.getCustomer());
        return FeedbackResponse.builder()
                .id(feedback.getId())
                .bookingId(feedback.getBooking().getId())
                .bookingCode(feedback.getBooking().getBookingCode())
                .rating(feedback.getRating())
                .comment(feedback.getComment())
                .status(feedback.getStatus())
                .customerId(feedback.getCustomer() != null ? feedback.getCustomer().getId() : null)
                .customerName(name)
                .customerDisplayName(displayName(name))
                .createdAt(feedback.getCreatedAt())
                .build();
    }

    /** Bản công khai: không có đơn, trạng thái, họ tên đầy đủ. */
    FeedbackResponse toPublic(BookingFeedback feedback) {
        return FeedbackResponse.builder()
                .id(feedback.getId())
                .rating(feedback.getRating())
                .comment(feedback.getComment())
                .customerDisplayName(displayName(fullName(feedback.getCustomer())))
                .createdAt(feedback.getCreatedAt())
                .build();
    }

    /** Gộp số đánh giá theo điểm thành tóm tắt; đủ 5 mức điểm (0 khi không có). */
    static FeedbackSummary summarize(List<BookingFeedbackRepository.RatingCount> rows, long hidden) {
        Map<Integer, Long> byRating = new LinkedHashMap<>();
        for (int rating = 1; rating <= 5; rating++) {
            byRating.put(rating, 0L);
        }
        long total = 0;
        long points = 0;
        for (BookingFeedbackRepository.RatingCount row : rows) {
            byRating.merge(row.getRating(), row.getTotal(), Long::sum);
            total += row.getTotal();
            points += (long) row.getRating() * row.getTotal();
        }
        BigDecimal average = total == 0 ? null
                : BigDecimal.valueOf(points).divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
        return FeedbackSummary.builder()
                .total(total)
                .averageRating(average)
                .byRating(byRating)
                .hidden(hidden)
                .build();
    }

    private static String fullName(Customer customer) {
        return customer != null && customer.getUser() != null ? customer.getUser().getFullName() : null;
    }

    /** "Nguyễn Văn An" → "An N."; một chữ giữ nguyên; không có tên → "Khách hàng". */
    static String displayName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "Khách hàng";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0];
        }
        return parts[parts.length - 1] + " " + parts[0].charAt(0) + ".";
    }
}
