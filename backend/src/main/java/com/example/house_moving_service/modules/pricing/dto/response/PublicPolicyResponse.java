package com.example.house_moving_service.modules.pricing.dto.response;

import java.math.BigDecimal;

/** Các mốc và mức phí khách cần biết, đọc từ cấu hình giá để chữ trên web luôn khớp quy định đang áp dụng. */
public record PublicPolicyResponse(
        BigDecimal depositPercent,
        int rescheduleLockHours,
        BigDecimal customerFaultForfeitPercent,
        int waitFreeMinutes,
        // Giá mỗi giờ chờ sau phần miễn phí; null khi bảng giá chưa có
        BigDecimal waitFeePerHour,
        int quoteValidHours,
        int claimWindowHours,
        BigDecimal serviceRadiusKm,
        BigDecimal freeSurveyRadiusKm
) {
}
