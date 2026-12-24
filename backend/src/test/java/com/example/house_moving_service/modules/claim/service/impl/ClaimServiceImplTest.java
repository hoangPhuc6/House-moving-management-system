package com.example.house_moving_service.modules.claim.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.claim.dto.response.ClaimEligibilityResponse;
import com.example.house_moving_service.modules.claim.dto.response.ClaimResponse;
import com.example.house_moving_service.modules.claim.entity.Claim;
import com.example.house_moving_service.modules.claim.enums.ClaimStatus;
import com.example.house_moving_service.modules.claim.repository.ClaimAttachmentRepository;
import com.example.house_moving_service.modules.claim.repository.ClaimRepository;
import com.example.house_moving_service.modules.claim.util.ClaimAuditAction;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.scheduling.service.MovingScheduleLookupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ClaimServiceImplTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 9, 0);
    private static final Clock CLOCK = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
    private static final int BOOKING_ID = 7;
    private static final long CUSTOMER = 20L;

    @Mock
    private ClaimRepository claimRepository;
    @Mock
    private ClaimAttachmentRepository attachmentRepository;
    @Mock
    private ClaimAttachmentStorage attachmentStorage;
    @Mock
    private BookingWorkflowService bookingWorkflowService;
    @Mock
    private BookingAuditLogger bookingAuditLogger;
    @Mock
    private MovingScheduleLookupService movingScheduleLookupService;
    @Mock
    private UserLookupService userLookupService;

    private ClaimServiceImpl service;
    private Booking booking;

    @BeforeEach
    void setUp() {
        ClaimResponseAssembler assembler = new ClaimResponseAssembler(attachmentRepository, attachmentStorage,
                org.mockito.Mockito.mock(com.example.house_moving_service.modules.payment.service.RefundService.class));
        service = new ClaimServiceImpl(claimRepository, attachmentRepository, attachmentStorage, assembler,
                bookingWorkflowService, bookingAuditLogger, movingScheduleLookupService, userLookupService, CLOCK);
        booking = Booking.builder().id(BOOKING_ID).bookingCode("BK-0007").serviceMode(ServiceMode.FULL_PACKAGE).build();
        snapshot(BookingStatus.PENDING_PAYMENT_OR_CLAIM, CUSTOMER);
        when(bookingWorkflowService.getReference(BOOKING_ID)).thenReturn(booking);
        when(movingScheduleLookupService.findClaimDeadline(BOOKING_ID)).thenReturn(Optional.of(NOW.plusHours(10)));
        when(claimRepository.findFirstByBookingIdAndStatusIn(eq(BOOKING_ID), any())).thenReturn(Optional.empty());
        when(userLookupService.getUserReference(anyLong()))
                .thenAnswer(inv -> User.builder().id(inv.getArgument(0)).fullName("Khách A").build());
        when(claimRepository.saveAndFlush(any(Claim.class))).thenAnswer(inv -> {
            Claim c = inv.getArgument(0);
            c.setId(3);
            c.setCreatedAt(NOW);
            return c;
        });
        when(attachmentStorage.store(any(), any(), anyLong())).thenReturn(List.of());
        when(attachmentRepository.findAllByClaimIdInOrderByIdAsc(any())).thenReturn(List.of());
    }

    private void snapshot(BookingStatus status, Long owner) {
        BookingSnapshot snapshot = BookingSnapshot.builder().id(BOOKING_ID).bookingCode("BK-0007").status(status)
                .customerUserId(owner).build();
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(snapshot);
        when(bookingWorkflowService.lockForUpdate(BOOKING_ID)).thenReturn(snapshot);
    }

    @Test
    @DisplayName("create: lưu OPEN, khóa đơn, ghi CLAIM_CREATED")
    void create_success() {
        ClaimResponse res = service.create(BOOKING_ID, "  Vỡ gương tủ quần áo  ", null, CUSTOMER);

        ArgumentCaptor<Claim> captor = ArgumentCaptor.forClass(Claim.class);
        verify(claimRepository).saveAndFlush(captor.capture());
        assertEquals(ClaimStatus.OPEN, captor.getValue().getStatus());
        assertEquals("Vỡ gương tủ quần áo", captor.getValue().getDescription());
        assertEquals(3, res.id());
        assertEquals("BK-0007", res.bookingCode());
        verify(bookingWorkflowService).lockForUpdate(BOOKING_ID);
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(CUSTOMER), eq(ClaimAuditAction.CLAIM_CREATED), anyString());
    }

    @Test
    @DisplayName("create: không phải chủ đơn → ERR_BOOKING_FORBIDDEN")
    void create_notOwner() {
        snapshot(BookingStatus.PENDING_PAYMENT_OR_CLAIM, 99L);

        AppException ex = assertThrows(AppException.class, () -> service.create(BOOKING_ID, "Vỡ", null, CUSTOMER));

        assertEquals(ErrorCode.ERR_BOOKING_FORBIDDEN, ex.getErrorCode());
    }

    @Test
    @DisplayName("create: đơn thuê xe → ERR_CLAIM_NOT_ALLOWED")
    void create_truckOnly() {
        booking.setServiceMode(ServiceMode.TRUCK_ONLY);

        AppException ex = assertThrows(AppException.class, () -> service.create(BOOKING_ID, "Vỡ", null, CUSTOMER));

        assertEquals(ErrorCode.ERR_CLAIM_NOT_ALLOWED, ex.getErrorCode());
    }

    @Test
    @DisplayName("create: chưa xác nhận quyết toán → ERR_CLAIM_NOT_ALLOWED")
    void create_noHandover() {
        when(movingScheduleLookupService.findClaimDeadline(BOOKING_ID)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> service.create(BOOKING_ID, "Vỡ", null, CUSTOMER));

        assertEquals(ErrorCode.ERR_CLAIM_NOT_ALLOWED, ex.getErrorCode());
    }

    @Test
    @DisplayName("create: quá hạn khiếu nại → ERR_CLAIM_WINDOW_CLOSED")
    void create_windowClosed() {
        when(movingScheduleLookupService.findClaimDeadline(BOOKING_ID)).thenReturn(Optional.of(NOW.minusMinutes(1)));

        AppException ex = assertThrows(AppException.class, () -> service.create(BOOKING_ID, "Vỡ", null, CUSTOMER));

        assertEquals(ErrorCode.ERR_CLAIM_WINDOW_CLOSED, ex.getErrorCode());
        verify(claimRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("create: đơn COMPLETED vẫn khiếu nại được khi còn hạn")
    void create_completedWithinWindow() {
        snapshot(BookingStatus.COMPLETED, CUSTOMER);

        assertEquals(3, service.create(BOOKING_ID, "Mất 1 thùng sách", null, CUSTOMER).id());
    }

    @Test
    @DisplayName("create: đang có khiếu nại chưa xử lý → ERR_CLAIM_ALREADY_OPEN")
    void create_alreadyOpen() {
        when(claimRepository.findFirstByBookingIdAndStatusIn(eq(BOOKING_ID), any()))
                .thenReturn(Optional.of(Claim.builder().id(1).status(ClaimStatus.INVESTIGATING).build()));

        AppException ex = assertThrows(AppException.class, () -> service.create(BOOKING_ID, "Vỡ", null, CUSTOMER));

        assertEquals(ErrorCode.ERR_CLAIM_ALREADY_OPEN, ex.getErrorCode());
    }

    @Test
    @DisplayName("create: mô tả trống → ERR_INVALID_INPUT")
    void create_blankDescription() {
        AppException ex = assertThrows(AppException.class, () -> service.create(BOOKING_ID, "   ", null, CUSTOMER));

        assertEquals(ErrorCode.ERR_INVALID_INPUT, ex.getErrorCode());
    }

    @Test
    @DisplayName("eligibility: còn hạn → canClaim, có deadline; quá hạn → lý do")
    void eligibility() {
        ClaimEligibilityResponse ok = service.getEligibility(BOOKING_ID, CUSTOMER);
        assertTrue(ok.canClaim());
        assertEquals(NOW.plusHours(10), ok.deadline());

        when(movingScheduleLookupService.findClaimDeadline(BOOKING_ID)).thenReturn(Optional.of(NOW.minusHours(1)));
        ClaimEligibilityResponse closed = service.getEligibility(BOOKING_ID, CUSTOMER);
        assertFalse(closed.canClaim());
        assertTrue(closed.reason().contains("hết hạn"));
    }

    @Test
    @DisplayName("Khách không thấy số tiền / ghi chú đề xuất khi chưa có kết quả")
    void customerViewHidesProposal() {
        Claim pending = Claim.builder().id(3).booking(booking).status(ClaimStatus.PENDING_APPROVAL)
                .description("Vỡ").agreedAmount(new java.math.BigDecimal("500000")).handlingNote("Căn cứ nội bộ")
                .reportedBy(User.builder().id(CUSTOMER).fullName("Khách A").build()).build();
        when(claimRepository.findWithDetailsById(3)).thenReturn(Optional.of(pending));

        ClaimResponse res = service.getMyClaim(BOOKING_ID, 3, CUSTOMER);

        assertNull(res.agreedAmount());
        assertNull(res.handlingNote());
    }

    @Test
    @DisplayName("addEvidence: khiếu nại đã chờ duyệt → ERR_CLAIM_INVALID_STATUS")
    void addEvidence_wrongStatus() {
        when(claimRepository.findByIdForUpdate(3)).thenReturn(Optional.of(
                Claim.builder().id(3).booking(booking).status(ClaimStatus.PENDING_APPROVAL).build()));

        AppException ex = assertThrows(AppException.class,
                () -> service.addEvidence(BOOKING_ID, 3, List.of(), CUSTOMER));

        assertEquals(ErrorCode.ERR_CLAIM_INVALID_STATUS, ex.getErrorCode());
    }
}
