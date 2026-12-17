package com.example.house_moving_service.modules.claim.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.claim.dto.response.ClaimEligibilityResponse;
import com.example.house_moving_service.modules.claim.dto.response.ClaimResponse;
import com.example.house_moving_service.modules.claim.entity.Claim;
import com.example.house_moving_service.modules.claim.entity.ClaimAttachment;
import com.example.house_moving_service.modules.claim.enums.ClaimStatus;
import com.example.house_moving_service.modules.claim.repository.ClaimAttachmentRepository;
import com.example.house_moving_service.modules.claim.repository.ClaimRepository;
import com.example.house_moving_service.modules.claim.service.ClaimService;
import com.example.house_moving_service.modules.claim.util.ClaimAuditAction;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.scheduling.service.MovingScheduleLookupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class ClaimServiceImpl implements ClaimService {

    static final int DESCRIPTION_MAX_LENGTH = 5000;
    static final DateTimeFormatter DEADLINE_FORMAT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    // Khách bổ sung minh chứng khi công ty chưa chốt đề xuất
    static final Set<ClaimStatus> EVIDENCE_STATUSES = EnumSet.of(ClaimStatus.OPEN, ClaimStatus.INVESTIGATING);
    // Đơn đã hủy / hết hạn không có bàn giao nên không khiếu nại được
    static final Set<BookingStatus> CLOSED_BOOKING_STATUSES = EnumSet.of(BookingStatus.CANCELLED, BookingStatus.EXPIRED);

    private final ClaimRepository claimRepository;
    private final ClaimAttachmentRepository attachmentRepository;
    private final ClaimAttachmentStorage attachmentStorage;
    private final ClaimResponseAssembler assembler;
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final MovingScheduleLookupService movingScheduleLookupService;
    private final UserLookupService userLookupService;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public ClaimEligibilityResponse getEligibility(Integer bookingId, Long customerUserId) {
        BookingSnapshot booking = requireOwner(bookingWorkflowService.getSnapshot(bookingId), customerUserId);
        Optional<LocalDateTime> deadline = movingScheduleLookupService.findClaimDeadline(bookingId);
        Integer openClaimId = claimRepository.findFirstByBookingIdAndStatusIn(bookingId, ClaimStatus.UNRESOLVED)
                .map(Claim::getId).orElse(null);
        String reason = null;
        try {
            checkEligible(booking, deadline);
            if (openClaimId != null) {
                reason = ErrorCode.ERR_CLAIM_ALREADY_OPEN.formatMessage(openClaimId);
            }
        } catch (AppException e) {
            reason = e.getMessage();
        }
        return ClaimEligibilityResponse.builder()
                .canClaim(reason == null)
                .reason(reason)
                .deadline(deadline.orElse(null))
                .openClaimId(openClaimId)
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ClaimResponse create(Integer bookingId, String description, List<MultipartFile> files, Long customerUserId) {
        // Khóa đơn: hai lần bấm gửi cùng lúc không tạo hai khiếu nại đang mở
        BookingSnapshot booking = requireOwner(bookingWorkflowService.lockForUpdate(bookingId), customerUserId);
        checkEligible(booking, movingScheduleLookupService.findClaimDeadline(bookingId));
        claimRepository.findFirstByBookingIdAndStatusIn(bookingId, ClaimStatus.UNRESOLVED).ifPresent(open -> {
            throw new AppException(ErrorCode.ERR_CLAIM_ALREADY_OPEN, open.getId());
        });
        String text = description != null ? description.trim() : "";
        if (text.isEmpty()) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "mô tả khiếu nại không được để trống");
        }
        if (text.length() > DESCRIPTION_MAX_LENGTH) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "mô tả khiếu nại tối đa " + DESCRIPTION_MAX_LENGTH + " ký tự");
        }

        Claim claim = claimRepository.saveAndFlush(Claim.builder()
                .booking(bookingWorkflowService.getReference(bookingId))
                .description(text)
                .status(ClaimStatus.OPEN)
                .reportedBy(userLookupService.getUserReference(customerUserId))
                .build());
        List<ClaimAttachment> attachments = attachmentStorage.store(claim, files, 0);

        bookingAuditLogger.log(bookingId, customerUserId, ClaimAuditAction.CLAIM_CREATED,
                "Khiếu nại #" + claim.getId() + " (" + attachments.size() + " tệp): " + abbreviate(text));
        log.info("Claim id: {} created for booking id: {} by user id: {} ({} file(s))",
                claim.getId(), bookingId, customerUserId, attachments.size());
        return assembler.toResponse(claim, assembler.attachmentResponses(attachments), true);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClaimResponse> getMyClaims(Integer bookingId, Long customerUserId) {
        requireOwner(bookingWorkflowService.getSnapshot(bookingId), customerUserId);
        return assembler.toResponses(claimRepository.findAllByBookingIdOrderByCreatedAtDescIdDesc(bookingId), true);
    }

    @Override
    @Transactional(readOnly = true)
    public ClaimResponse getMyClaim(Integer bookingId, Integer claimId, Long customerUserId) {
        requireOwner(bookingWorkflowService.getSnapshot(bookingId), customerUserId);
        Claim claim = claimRepository.findWithDetailsById(claimId)
                .filter(c -> c.getBooking().getId().equals(bookingId))
                .orElseThrow(() -> new AppException(ErrorCode.ERR_CLAIM_NOT_FOUND, claimId));
        return assembler.toCustomer(claim);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ClaimResponse addEvidence(Integer bookingId, Integer claimId, List<MultipartFile> files, Long customerUserId) {
        requireOwner(bookingWorkflowService.getSnapshot(bookingId), customerUserId);
        // Khóa khiếu nại để đếm số tệp đã có cho đúng khi gửi song song
        Claim claim = claimRepository.findByIdForUpdate(claimId)
                .filter(c -> c.getBooking().getId().equals(bookingId))
                .orElseThrow(() -> new AppException(ErrorCode.ERR_CLAIM_NOT_FOUND, claimId));
        if (!EVIDENCE_STATUSES.contains(claim.getStatus())) {
            throw new AppException(ErrorCode.ERR_CLAIM_INVALID_STATUS, claim.getStatus());
        }
        if (files == null || files.stream().allMatch(f -> f == null || f.isEmpty())) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "chưa chọn tệp nào");
        }
        List<ClaimAttachment> added = attachmentStorage.store(claim, files, attachmentRepository.countByClaimId(claimId));
        bookingAuditLogger.log(bookingId, customerUserId, ClaimAuditAction.CLAIM_EVIDENCE_ADDED,
                "Khiếu nại #" + claimId + ": thêm " + added.size() + " tệp");
        log.info("Claim id: {} got {} more file(s) from user id: {}", claimId, added.size(), customerUserId);
        return assembler.toCustomer(claimRepository.findWithDetailsById(claimId).orElseThrow());
    }

    /**
     * Điều kiện gửi khiếu nại (trừ "đang có khiếu nại mở"): đơn trọn gói, chưa hủy, đã xác nhận quyết toán và còn hạn.
     */
    private void checkEligible(BookingSnapshot booking, Optional<LocalDateTime> deadline) {
        if (bookingWorkflowService.getReference(booking.id()).getServiceMode() != ServiceMode.FULL_PACKAGE) {
            throw new AppException(ErrorCode.ERR_CLAIM_NOT_ALLOWED, "chỉ đơn trọn gói (FULL_PACKAGE) được khiếu nại");
        }
        if (CLOSED_BOOKING_STATUSES.contains(booking.status())) {
            throw new AppException(ErrorCode.ERR_CLAIM_NOT_ALLOWED, "đơn đang ở trạng thái " + booking.status());
        }
        if (deadline.isEmpty()) {
            throw new AppException(ErrorCode.ERR_CLAIM_NOT_ALLOWED, "đơn chưa được xác nhận quyết toán");
        }
        if (LocalDateTime.now(clock).isAfter(deadline.get())) {
            throw new AppException(ErrorCode.ERR_CLAIM_WINDOW_CLOSED, deadline.get().format(DEADLINE_FORMAT));
        }
    }

    private static BookingSnapshot requireOwner(BookingSnapshot booking, Long customerUserId) {
        if (booking.customerUserId() == null || !booking.customerUserId().equals(customerUserId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }
        return booking;
    }

    static String abbreviate(String text) {
        return text.length() <= 200 ? text : text.substring(0, 200) + "…";
    }
}
