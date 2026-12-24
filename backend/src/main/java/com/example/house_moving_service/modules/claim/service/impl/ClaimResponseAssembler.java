package com.example.house_moving_service.modules.claim.service.impl;

import com.example.house_moving_service.modules.claim.dto.response.ClaimAttachmentResponse;
import com.example.house_moving_service.modules.claim.dto.response.ClaimResponse;
import com.example.house_moving_service.modules.claim.entity.Claim;
import com.example.house_moving_service.modules.claim.entity.ClaimAttachment;
import com.example.house_moving_service.modules.claim.enums.ClaimStatus;
import com.example.house_moving_service.modules.claim.repository.ClaimAttachmentRepository;
import com.example.house_moving_service.modules.identity.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import com.example.house_moving_service.modules.payment.dto.response.CompensationPayout;
import com.example.house_moving_service.modules.payment.service.RefundService;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Map khiếu nại → response, nạp tệp đính kèm của cả danh sách bằng một truy vấn. Gọi trong transaction. */
@Component
@RequiredArgsConstructor
class ClaimResponseAssembler {

    private final ClaimAttachmentRepository attachmentRepository;
    private final ClaimAttachmentStorage attachmentStorage;
    private final RefundService refundService;

    ClaimResponse toManagement(Claim claim) {
        return toResponses(List.of(claim), false).get(0);
    }

    ClaimResponse toCustomer(Claim claim) {
        return toResponses(List.of(claim), true).get(0);
    }

    /** customerView = true: ẩn tiền đền / ghi chú xử lý khi chưa có kết quả và ẩn người duyệt. */
    List<ClaimResponse> toResponses(List<Claim> claims, boolean customerView) {
        if (claims.isEmpty()) {
            return List.of();
        }
        Map<Integer, List<ClaimAttachmentResponse>> attachments = attachmentRepository
                .findAllByClaimIdInOrderByIdAsc(claims.stream().map(Claim::getId).toList()).stream()
                .collect(Collectors.groupingBy(a -> a.getClaim().getId(),
                        Collectors.mapping(attachmentStorage::toResponse, Collectors.toList())));
        Map<Integer, CompensationPayout> payouts = refundService.findCompensations(claims.stream()
                .filter(c -> c.getStatus() == ClaimStatus.APPROVED).map(Claim::getId).toList());
        return claims.stream()
                .map(c -> toResponse(c, attachments.getOrDefault(c.getId(), List.of()), payouts.get(c.getId()), customerView))
                .toList();
    }

    ClaimResponse toResponse(Claim claim, List<ClaimAttachmentResponse> attachments, boolean customerView) {
        return toResponse(claim, attachments, null, customerView);
    }

    private ClaimResponse toResponse(Claim claim, List<ClaimAttachmentResponse> attachments, CompensationPayout payout,
                                     boolean customerView) {
        boolean showOutcome = !customerView || claim.getStatus().isResolved();
        User reporter = claim.getReportedBy();
        User approver = customerView ? null : claim.getApprovedBy();
        return ClaimResponse.builder()
                .id(claim.getId())
                .bookingId(claim.getBooking().getId())
                .bookingCode(claim.getBooking().getBookingCode())
                .status(claim.getStatus())
                .description(claim.getDescription())
                .reportedById(reporter != null ? reporter.getId() : null)
                .reportedByName(reporter != null ? reporter.getFullName() : null)
                .agreedAmount(showOutcome ? claim.getAgreedAmount() : null)
                .handlingNote(showOutcome ? claim.getHandlingNote() : null)
                .approvedById(approver != null ? approver.getId() : null)
                .approvedByName(approver != null ? approver.getFullName() : null)
                .createdAt(claim.getCreatedAt())
                .resolvedAt(claim.getResolvedAt())
                .payoutStatus(payout != null ? payout.status() : null)
                .payoutPaidAt(payout != null ? payout.paidAt() : null)
                .attachments(attachments)
                .build();
    }

    List<ClaimAttachmentResponse> attachmentResponses(List<ClaimAttachment> attachments) {
        return attachments.stream().map(attachmentStorage::toResponse).toList();
    }
}
