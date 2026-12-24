package com.example.house_moving_service.modules.claim.dto.response;

import com.example.house_moving_service.modules.claim.enums.ClaimStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Khiếu nại. Bản cho khách chỉ có agreedAmount / handlingNote khi đã có kết quả (APPROVED / REJECTED) và không có
 * thông tin người duyệt.
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ClaimResponse(
        Integer id,
        Integer bookingId,
        String bookingCode,
        ClaimStatus status,
        String description,
        Long reportedById,
        String reportedByName,
        BigDecimal agreedAmount,
        String handlingNote,
        Long approvedById,
        String approvedByName,
        LocalDateTime createdAt,
        LocalDateTime resolvedAt,
        // Phiếu chi bồi thường: PENDING chờ chuyển, SUCCESS đã chuyển, FAILED Admin hủy phiếu; null = không có khoản chi
        PaymentStatus payoutStatus,
        LocalDateTime payoutPaidAt,
        List<ClaimAttachmentResponse> attachments
) {
}
