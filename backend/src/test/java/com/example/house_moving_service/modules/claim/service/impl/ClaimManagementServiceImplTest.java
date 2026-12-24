package com.example.house_moving_service.modules.claim.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.claim.dto.request.ProposeClaimRequest;
import com.example.house_moving_service.modules.claim.dto.response.ClaimResponse;
import com.example.house_moving_service.modules.claim.entity.Claim;
import com.example.house_moving_service.modules.claim.enums.ClaimStatus;
import com.example.house_moving_service.modules.claim.repository.ClaimAttachmentRepository;
import com.example.house_moving_service.modules.claim.repository.ClaimRepository;
import com.example.house_moving_service.modules.claim.util.ClaimAuditAction;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.payment.service.RefundService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ClaimManagementServiceImplTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 9, 0);
    private static final Clock CLOCK = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
    private static final long COORDINATOR = 2L;
    private static final long ADMIN = 1L;

    @Mock
    private ClaimRepository claimRepository;
    @Mock
    private ClaimAttachmentRepository attachmentRepository;
    @Mock
    private ClaimAttachmentStorage attachmentStorage;
    @Mock
    private BookingAuditLogger bookingAuditLogger;
    @Mock
    private UserLookupService userLookupService;
    @Mock
    private RefundService refundService;

    private ClaimManagementServiceImpl service;
    private Claim claim;

    @BeforeEach
    void setUp() {
        service = new ClaimManagementServiceImpl(claimRepository,
                new ClaimResponseAssembler(attachmentRepository, attachmentStorage, refundService), bookingAuditLogger,
                userLookupService, refundService, CLOCK);
        claim = Claim.builder().id(3).booking(Booking.builder().id(7).bookingCode("BK-0007").build())
                .description("Vỡ gương").status(ClaimStatus.OPEN)
                .reportedBy(User.builder().id(20L).fullName("Khách A").build()).build();
        when(claimRepository.findByIdForUpdate(3)).thenReturn(Optional.of(claim));
        when(attachmentRepository.findAllByClaimIdInOrderByIdAsc(any())).thenReturn(List.of());
        when(userLookupService.getUserReference(anyLong()))
                .thenAnswer(inv -> User.builder().id(inv.getArgument(0)).fullName("Admin").build());
    }

    @Test
    @DisplayName("Luồng đủ: OPEN → INVESTIGATING → PENDING_APPROVAL → APPROVED")
    void fullFlow() {
        service.startInvestigation(3, COORDINATOR);
        assertEquals(ClaimStatus.INVESTIGATING, claim.getStatus());

        service.propose(3, ProposeClaimRequest.builder().agreedAmount(new BigDecimal("500000"))
                .handlingNote(" Ảnh lúc bốc cho thấy gương còn nguyên ").build(), COORDINATOR);
        assertEquals(ClaimStatus.PENDING_APPROVAL, claim.getStatus());
        assertEquals(new BigDecimal("500000.00"), claim.getAgreedAmount());

        ClaimResponse res = service.approve(3, null, ADMIN);
        assertEquals(ClaimStatus.APPROVED, res.status());
        assertEquals(ADMIN, res.approvedById());
        assertEquals(NOW, claim.getResolvedAt());
        verify(bookingAuditLogger).log(eq(7), eq(ADMIN), eq(ClaimAuditAction.CLAIM_APPROVED), anyString());
    }

    @Test
    @DisplayName("propose khi còn OPEN → ERR_CLAIM_INVALID_STATUS")
    void propose_wrongStatus() {
        AppException ex = assertThrows(AppException.class, () -> service.propose(3,
                ProposeClaimRequest.builder().agreedAmount(BigDecimal.TEN).handlingNote("x").build(), COORDINATOR));

        assertEquals(ErrorCode.ERR_CLAIM_INVALID_STATUS, ex.getErrorCode());
    }

    @Test
    @DisplayName("Admin trả lại: PENDING_APPROVAL → INVESTIGATING, xóa số tiền, ghi lý do")
    void returnToInvestigation() {
        claim.setStatus(ClaimStatus.PENDING_APPROVAL);
        claim.setAgreedAmount(new BigDecimal("500000.00"));

        service.returnToInvestigation(3, "Thiếu ảnh lúc giao", ADMIN);

        assertEquals(ClaimStatus.INVESTIGATING, claim.getStatus());
        assertNull(claim.getAgreedAmount());
        assertEquals("Thiếu ảnh lúc giao", claim.getHandlingNote());
    }

    @Test
    @DisplayName("Trả lại / từ chối thiếu lý do → ERR_INVALID_INPUT")
    void noteRequired() {
        claim.setStatus(ClaimStatus.PENDING_APPROVAL);
        assertEquals(ErrorCode.ERR_INVALID_INPUT,
                assertThrows(AppException.class, () -> service.returnToInvestigation(3, " ", ADMIN)).getErrorCode());
        assertEquals(ErrorCode.ERR_INVALID_INPUT,
                assertThrows(AppException.class, () -> service.rejectProposal(3, null, ADMIN)).getErrorCode());
    }

    @Test
    @DisplayName("Điều phối từ chối khiếu nại OPEN: REJECTED, resolved_at, không có người duyệt")
    void staffReject() {
        service.reject(3, "Đồ đã nứt từ trước, có ảnh lúc bốc", COORDINATOR);

        assertEquals(ClaimStatus.REJECTED, claim.getStatus());
        assertEquals(NOW, claim.getResolvedAt());
        assertNull(claim.getApprovedBy());
    }

    @Test
    @DisplayName("Điều phối không từ chối được khiếu nại đang chờ Admin duyệt")
    void staffRejectPending() {
        claim.setStatus(ClaimStatus.PENDING_APPROVAL);

        assertEquals(ErrorCode.ERR_CLAIM_INVALID_STATUS,
                assertThrows(AppException.class, () -> service.reject(3, "x", COORDINATOR)).getErrorCode());
    }

    @Test
    @DisplayName("money: định dạng kiểu Việt Nam")
    void money() {
        assertEquals("1.500.000", ClaimManagementServiceImpl.money(new BigDecimal("1500000.00")));
    }
}
