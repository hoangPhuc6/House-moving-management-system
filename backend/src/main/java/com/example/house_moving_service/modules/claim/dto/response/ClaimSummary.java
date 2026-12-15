package com.example.house_moving_service.modules.claim.dto.response;

import com.example.house_moving_service.modules.claim.enums.ClaimStatus;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Số liệu khiếu nại cho dashboard (M11): byStatus và total tính trên khiếu nại gửi trong khoảng thời gian;
 * unresolved = số đang chờ xử lý ở mọi thời điểm; approvedAmount = tổng tiền đền đã duyệt trong khoảng.
 */
@Builder
public record ClaimSummary(
        long total,
        Map<ClaimStatus, Long> byStatus,
        long unresolved,
        BigDecimal approvedAmount
) {
}
