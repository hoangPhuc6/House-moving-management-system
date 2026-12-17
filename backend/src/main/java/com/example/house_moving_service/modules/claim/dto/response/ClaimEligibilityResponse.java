package com.example.house_moving_service.modules.claim.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.time.LocalDateTime;

/**
 * Khách có gửi khiếu nại cho đơn được không. canClaim = false thì reason nói lý do; deadline = lúc hết hạn khiếu nại
 * (null khi chưa xác nhận quyết toán); openClaimId = khiếu nại đang xử lý của đơn (nếu có).
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ClaimEligibilityResponse(
        boolean canClaim,
        String reason,
        LocalDateTime deadline,
        Integer openClaimId
) {
}
