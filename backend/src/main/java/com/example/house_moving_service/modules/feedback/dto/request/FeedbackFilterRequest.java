package com.example.house_moving_service.modules.feedback.dto.request;

import com.example.house_moving_service.modules.feedback.enums.FeedbackStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/** Bộ lọc đánh giá cho Admin, mọi field không bắt buộc; keyword theo mã đơn, from / to theo ngày đánh giá. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FeedbackFilterRequest {

    private FeedbackStatus status;

    private Integer rating;

    private String keyword;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate from;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate to;
}
