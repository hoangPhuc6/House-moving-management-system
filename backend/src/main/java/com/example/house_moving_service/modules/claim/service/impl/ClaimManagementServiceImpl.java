package com.example.house_moving_service.modules.claim.service.impl;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.claim.dto.request.ClaimFilterRequest;
import com.example.house_moving_service.modules.claim.dto.request.ProposeClaimRequest;
import com.example.house_moving_service.modules.claim.dto.response.ClaimResponse;
import com.example.house_moving_service.modules.claim.entity.Claim;
import com.example.house_moving_service.modules.claim.enums.ClaimStatus;
import com.example.house_moving_service.modules.claim.repository.ClaimRepository;
import com.example.house_moving_service.modules.claim.repository.specification.ClaimSpecification;
import com.example.house_moving_service.modules.claim.service.ClaimManagementService;
import com.example.house_moving_service.modules.claim.util.ClaimAuditAction;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.payment.service.RefundService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class ClaimManagementServiceImpl implements ClaimManagementService {

    static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    static final Set<ClaimStatus> REJECTABLE_BY_STAFF = EnumSet.of(ClaimStatus.OPEN, ClaimStatus.INVESTIGATING);

    private final ClaimRepository claimRepository;
    private final ClaimResponseAssembler assembler;
    private final BookingAuditLogger bookingAuditLogger;
    private final UserLookupService userLookupService;
    private final RefundService refundService;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ClaimResponse> search(ClaimFilterRequest filter, Pageable pageable) {
        Pageable sorted = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), DEFAULT_SORT);
        Page<Claim> page = claimRepository.findAll(ClaimSpecification.filter(filter), sorted);
        return PageResponse.from(new PageImpl<>(assembler.toResponses(page.getContent(), false),
                page.getPageable(), page.getTotalElements()));
    }

    @Override
    @Transactional(readOnly = true)
    public ClaimResponse getById(Integer id) {
        return assembler.toManagement(claimRepository.findWithDetailsById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_CLAIM_NOT_FOUND, id)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ClaimResponse startInvestigation(Integer id, Long actorUserId) {
        Claim claim = lock(id, EnumSet.of(ClaimStatus.OPEN));
        claim.setStatus(ClaimStatus.INVESTIGATING);
        return save(claim, actorUserId, ClaimAuditAction.CLAIM_INVESTIGATING, "nhận xử lý, đang xác minh");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ClaimResponse propose(Integer id, ProposeClaimRequest request, Long actorUserId) {
        Claim claim = lock(id, EnumSet.of(ClaimStatus.INVESTIGATING));
        BigDecimal amount = request.getAgreedAmount().setScale(2, RoundingMode.HALF_UP);
        claim.setAgreedAmount(amount);
        claim.setHandlingNote(request.getHandlingNote().trim());
        claim.setStatus(ClaimStatus.PENDING_APPROVAL);
        return save(claim, actorUserId, ClaimAuditAction.CLAIM_PROPOSED,
                "đề xuất đền " + money(amount) + " đ. Căn cứ: " + ClaimServiceImpl.abbreviate(claim.getHandlingNote()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ClaimResponse reject(Integer id, String note, Long actorUserId) {
        Claim claim = lock(id, REJECTABLE_BY_STAFF);
        return finishRejected(claim, requireNote(note, "lý do từ chối"), actorUserId, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ClaimResponse approve(Integer id, String note, Long adminUserId) {
        Claim claim = lock(id, EnumSet.of(ClaimStatus.PENDING_APPROVAL));
        String extra = note != null && !note.isBlank() ? note.trim() : null;
        if (extra != null) {
            claim.setHandlingNote(claim.getHandlingNote() + "\nAdmin duyệt: " + extra);
        }
        claim.setStatus(ClaimStatus.APPROVED);
        claim.setApprovedBy(userLookupService.getUserReference(adminUserId));
        claim.setResolvedAt(LocalDateTime.now(clock));
        // Duyệt đền là lập luôn phiếu chi, Admin chuyển tiền xong thì xác nhận ở trang Hoàn tiền
        refundService.createCompensation(claim.getBooking().getId(), claim.getId(), claim.getAgreedAmount(), adminUserId);
        return save(claim, adminUserId, ClaimAuditAction.CLAIM_APPROVED,
                "duyệt đền " + money(claim.getAgreedAmount()) + " đ" + (extra != null ? ". Ghi chú: " + extra : ""));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ClaimResponse returnToInvestigation(Integer id, String note, Long adminUserId) {
        Claim claim = lock(id, EnumSet.of(ClaimStatus.PENDING_APPROVAL));
        String reason = requireNote(note, "lý do trả lại");
        BigDecimal proposed = claim.getAgreedAmount();
        claim.setAgreedAmount(null);
        claim.setHandlingNote(reason);
        claim.setStatus(ClaimStatus.INVESTIGATING);
        return save(claim, adminUserId, ClaimAuditAction.CLAIM_RETURNED,
                "trả lại đề xuất " + money(proposed) + " đ. Lý do: " + ClaimServiceImpl.abbreviate(reason));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ClaimResponse rejectProposal(Integer id, String note, Long adminUserId) {
        Claim claim = lock(id, EnumSet.of(ClaimStatus.PENDING_APPROVAL));
        return finishRejected(claim, requireNote(note, "lý do từ chối"), adminUserId, true);
    }

    private ClaimResponse finishRejected(Claim claim, String reason, Long actorUserId, boolean byAdmin) {
        claim.setAgreedAmount(null);
        claim.setHandlingNote(reason);
        claim.setStatus(ClaimStatus.REJECTED);
        if (byAdmin) {
            claim.setApprovedBy(userLookupService.getUserReference(actorUserId));
        }
        claim.setResolvedAt(LocalDateTime.now(clock));
        return save(claim, actorUserId, ClaimAuditAction.CLAIM_REJECTED, "từ chối. Lý do: " + ClaimServiceImpl.abbreviate(reason));
    }

    /** Khóa khiếu nại và kiểm trạng thái hiện tại thuộc allowed. */
    private Claim lock(Integer id, Set<ClaimStatus> allowed) {
        Claim claim = claimRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_CLAIM_NOT_FOUND, id));
        if (!allowed.contains(claim.getStatus())) {
            throw new AppException(ErrorCode.ERR_CLAIM_INVALID_STATUS, claim.getStatus());
        }
        return claim;
    }

    private ClaimResponse save(Claim claim, Long actorUserId, String action, String detail) {
        claimRepository.save(claim);
        Integer bookingId = claim.getBooking().getId();
        bookingAuditLogger.log(bookingId, actorUserId, action, "Khiếu nại #" + claim.getId() + ": " + detail);
        log.info("Claim id: {} (booking id: {}) -> {} by user id: {}", claim.getId(), bookingId, claim.getStatus(), actorUserId);
        return assembler.toManagement(claim);
    }

    private static String requireNote(String note, String what) {
        if (note == null || note.isBlank()) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, what + " không được để trống");
        }
        return note.trim();
    }

    // 1500000.00 → "1.500.000"
    static String money(BigDecimal amount) {
        if (amount == null) {
            return "0";
        }
        DecimalFormat format = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.forLanguageTag("vi-VN")));
        return format.format(amount);
    }
}
