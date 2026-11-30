package com.example.house_moving_service.modules.booking.service;

import com.example.house_moving_service.modules.booking.dto.request.BookingManagementFilterRequest;
import com.example.house_moving_service.modules.booking.dto.request.CancelBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.ReviewBookingRequest;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingDetailResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSummaryResponse;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingRoute;
import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ReviewDecision;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.util.BookingAuditAction;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.mapper.BookingMapper;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.booking.repository.BookingServiceRepository;
import com.example.house_moving_service.modules.booking.repository.BookingVehicleRepository;
import com.example.house_moving_service.modules.booking.repository.BookingAuditLogRepository;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.identity.repository.UserRepository;
import com.example.house_moving_service.modules.booking.service.impl.BookingManagementServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingManagementServiceTest {

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private BookingRouteRepository bookingRouteRepository;
    @Mock
    private BookingServiceRepository bookingServiceRepository;
    @Mock
    private BookingVehicleRepository bookingVehicleRepository;
    @Mock
    private BookingAuditLogRepository bookingAuditLogRepository;

    @Mock
    private BookingAuditLogger bookingAuditLogger;
    @Mock
    private UserRepository userRepository;
    @Mock
    private BookingMapper bookingMapper;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private BookingManagementServiceImpl bookingManagementService;

    private Long adminUserId;
    private User adminUser;
    private Customer customer;
    private Booking booking;

    @BeforeEach
    void setUp() {
        adminUserId = 99L;
        adminUser = User.builder().id(adminUserId).email("admin@housemoving.vn").isActive(true).build();
        customer = Customer.builder().id(1L).fullName("Le Van B").phoneNumber("0988776655").build();

        booking = Booking.builder()
                .id(100)
                .bookingCode("BKG20261019001")
                .customer(customer)
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .finalAmount(BigDecimal.valueOf(1500000))
                .build();
    }

    // ==================== getBookingDetailByManagement ====================

    @Test
    @DisplayName("Management get detail: Success should return full detail without IDOR checks")
    void testGetBookingDetailByManagement_Success() {
        BookingRoute route = BookingRoute.builder().id(1).booking(booking).pickupAddress("Point A").dropoffAddress("Point B").build();
        com.example.house_moving_service.modules.booking.entity.BookingService service = com.example.house_moving_service.modules.booking.entity.BookingService.builder().id(1).booking(booking).build();
        BookingAuditLog history = BookingAuditLog.builder().id(1).booking(booking).newStatus(BookingStatus.NEW_PENDING_SURVEY).build();

        BookingDetailResponse expectedDetail = BookingDetailResponse.builder()
                .id(100)
                .bookingCode("BKG20261019001")
                .build();

        when(bookingRepository.findById(100)).thenReturn(Optional.of(booking));
        when(bookingRouteRepository.findByBookingId(100)).thenReturn(Optional.of(route));
        when(bookingServiceRepository.findAllByBookingId(100)).thenReturn(List.of(service));
        when(bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(100)).thenReturn(List.of(history));
        when(bookingMapper.toDetailResponse(booking, route, List.of(service), List.of(history)))
                .thenReturn(expectedDetail);

        BookingDetailResponse response = bookingManagementService.getBookingDetailByManagement(100);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(100);
        assertThat(response.getBookingCode()).isEqualTo("BKG20261019001");
    }

    @Test
    @DisplayName("Management get detail: Should throw ERR_BOOKING_NOT_FOUND when booking does not exist")
    void testGetBookingDetailByManagement_NotFound() {
        when(bookingRepository.findById(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingManagementService.getBookingDetailByManagement(999))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_NOT_FOUND);
    }

    // ==================== searchAllBookings ====================

    @Test
    @DisplayName("Management search bookings: Should return paged list with specification filter")
    void testSearchAllBookings_Success() {
        Pageable pageable = PageRequest.of(0, 10);
        BookingManagementFilterRequest filter = BookingManagementFilterRequest.builder()
                .status(BookingStatus.QUOTED_PENDING_SCHEDULE)
                .bookingCode("BKG")
                .build();

        Booking b1 = Booking.builder().id(101).bookingCode("BKG001").status(BookingStatus.QUOTED_PENDING_SCHEDULE).build();
        Page<Booking> page = new PageImpl<>(List.of(b1), pageable, 1);
        BookingSummaryResponse summary = BookingSummaryResponse.builder().id(101).bookingCode("BKG001").status(BookingStatus.QUOTED_PENDING_SCHEDULE).build();

        when(bookingRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);
        when(bookingMapper.toSummaryResponse(b1)).thenReturn(summary);

        PageResponse<BookingSummaryResponse> response = bookingManagementService.searchAllBookings(filter, pageable);

        assertThat(response).isNotNull();
        assertThat(response.getPageNo()).isEqualTo(1);
        assertThat(response.getTotalElements()).isEqualTo(1);
        assertThat(response.getItems()).hasSize(1);
        assertThat(response.getItems().get(0).getBookingCode()).isEqualTo("BKG001");
    }

    // ==================== cancelBookingByManagement ====================

    @Test
    @DisplayName("Management cancel: Should cancel booking at CONFIRMED state and record history")
    void testCancelBookingByManagement_Success_ConfirmedState() {
        booking.setStatus(BookingStatus.QUOTED_PENDING_SCHEDULE);

        CancelBookingRequest cancelReq = CancelBookingRequest.builder().reason("Dispatcher hủy theo yêu cầu").build();

        when(userRepository.findById(adminUserId)).thenReturn(Optional.of(adminUser));
        when(bookingRepository.findById(100)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingRouteRepository.findByBookingId(100)).thenReturn(Optional.empty());
        when(bookingServiceRepository.findAllByBookingId(100)).thenReturn(Collections.emptyList());
        when(bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(100)).thenReturn(Collections.emptyList());

        BookingDetailResponse expectedDetail = BookingDetailResponse.builder()
                .id(100)
                .status(BookingStatus.CANCELLED)
                .build();
        when(bookingMapper.toDetailResponse(any(), any(), any(), any()))
                .thenReturn(expectedDetail);

        BookingDetailResponse response = bookingManagementService.cancelBookingByManagement(100, cancelReq, adminUserId);

        assertThat(response).isNotNull();
        assertThat(response.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);

        // Lưu đơn và ghi nhật ký hủy (voucher nay áp trên báo giá, không hoàn lượt ở đây)
        verify(bookingRepository).save(booking);
        verify(bookingAuditLogger).logStatusChange(any(), any(), any(), any(), any(), any());

        // Verify event báo hủy đơn cho module khác
        verify(eventPublisher).publishEvent(new BookingCancelledEvent(100, adminUserId, "Dispatcher hủy theo yêu cầu"));
    }

    @Test
    @DisplayName("Management cancel: Should throw ERR_BOOKING_NOT_FOUND when booking does not exist")
    void testCancelBookingByManagement_NotFound() {
        CancelBookingRequest cancelReq = CancelBookingRequest.builder().reason("Hủy đơn").build();

        when(userRepository.findById(adminUserId)).thenReturn(Optional.of(adminUser));
        when(bookingRepository.findById(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingManagementService.cancelBookingByManagement(999, cancelReq, adminUserId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_NOT_FOUND);
    }

    @Test
    @DisplayName("Management cancel: Should throw ERR_BOOKING_INVALID_STATUS when booking is already CANCELLED")
    void testCancelBookingByManagement_AlreadyCancelled() {
        booking.setStatus(BookingStatus.CANCELLED);
        CancelBookingRequest cancelReq = CancelBookingRequest.builder().reason("Hủy đơn").build();

        when(userRepository.findById(adminUserId)).thenReturn(Optional.of(adminUser));
        when(bookingRepository.findById(100)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingManagementService.cancelBookingByManagement(100, cancelReq, adminUserId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
        verify(eventPublisher, never()).publishEvent(any());
    }

    // ==================== reviewTruckOnlyBooking ====================

    private Booking pendingTruckOnly() {
        return Booking.builder()
                .id(200)
                .bookingCode("BK-TRUCK-200")
                .customer(customer)
                .serviceMode(ServiceMode.TRUCK_ONLY)
                .status(BookingStatus.PENDING_REVIEW)
                .rentalHours(new BigDecimal("4"))
                .build();
    }

    private void stubReload(Booking booking) {
        when(bookingRouteRepository.findByBookingId(200)).thenReturn(Optional.empty());
        when(bookingServiceRepository.findAllByBookingId(200)).thenReturn(Collections.emptyList());
        when(bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(200)).thenReturn(Collections.emptyList());
        when(bookingMapper.toDetailResponse(any(), any(), any(), any())).thenAnswer(inv -> BookingDetailResponse.builder()
                .id(200).status(((Booking) inv.getArgument(0)).getStatus()).build());
    }

    @Test
    @DisplayName("Duyệt đơn thuê xe: PENDING_REVIEW → SURVEYED_PENDING_CONFIRM, nhật ký REVIEW_APPROVED, không hủy, không phát event")
    void review_Approve() {
        Booking booking = pendingTruckOnly();
        when(bookingRepository.findByIdForUpdate(200)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        stubReload(booking);

        BookingDetailResponse response = bookingManagementService.reviewTruckOnlyBooking(200,
                ReviewBookingRequest.builder().decision(ReviewDecision.APPROVE).build(), adminUserId);

        assertThat(response.getStatus()).isEqualTo(BookingStatus.SURVEYED_PENDING_CONFIRM);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.SURVEYED_PENDING_CONFIRM);
        assertThat(booking.getCancelReason()).isNull();
        assertThat(booking.getCancelledAt()).isNull();
        verify(bookingAuditLogger).logStatusChange(eq(200), eq(adminUserId), eq(BookingAuditAction.REVIEW_APPROVED),
                eq("Điều phối xác nhận còn xe và người"), eq(BookingStatus.PENDING_REVIEW),
                eq(BookingStatus.SURVEYED_PENDING_CONFIRM));
        verify(eventPublisher, never()).publishEvent(any());
        verify(bookingVehicleRepository).findAllByBookingIdOrderByIdAsc(200);
    }

    @Test
    @DisplayName("Duyệt kèm ghi chú: ghi chú vào nhật ký")
    void review_ApproveWithNote() {
        when(bookingRepository.findByIdForUpdate(200)).thenReturn(Optional.of(pendingTruckOnly()));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        stubReload(null);

        bookingManagementService.reviewTruckOnlyBooking(200,
                ReviewBookingRequest.builder().decision(ReviewDecision.APPROVE).reason("  Xe 5 tấn số 2 rảnh  ").build(),
                adminUserId);

        verify(bookingAuditLogger).logStatusChange(eq(200), eq(adminUserId), eq(BookingAuditAction.REVIEW_APPROVED),
                eq("Xe 5 tấn số 2 rảnh"), any(), any());
    }

    @Test
    @DisplayName("Từ chối: CANCELLED, lý do + thời điểm hủy, không cancel_mode, nhật ký REVIEW_REJECTED, phát event hủy")
    void review_Reject() {
        Booking booking = pendingTruckOnly();
        when(bookingRepository.findByIdForUpdate(200)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        stubReload(booking);

        BookingDetailResponse response = bookingManagementService.reviewTruckOnlyBooking(200,
                ReviewBookingRequest.builder().decision(ReviewDecision.REJECT)
                        .reason("Hết xe 5 tấn ngày 05/12, mời đặt khung khác").build(), adminUserId);

        assertThat(response.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(booking.getCancelReason()).isEqualTo("Hết xe 5 tấn ngày 05/12, mời đặt khung khác");
        assertThat(booking.getCancelledAt()).isNotNull();
        assertThat(booking.getCancelMode()).isNull();
        verify(bookingAuditLogger).logStatusChange(eq(200), eq(adminUserId), eq(BookingAuditAction.REVIEW_REJECTED),
                eq("Hết xe 5 tấn ngày 05/12, mời đặt khung khác"), eq(BookingStatus.PENDING_REVIEW),
                eq(BookingStatus.CANCELLED));
        verify(eventPublisher).publishEvent(
                new BookingCancelledEvent(200, adminUserId, "Hết xe 5 tấn ngày 05/12, mời đặt khung khác"));
    }

    @Test
    @DisplayName("Từ chối không ghi lý do (trống / toàn khoảng trắng) → lỗi dữ liệu, không đọc đơn")
    void review_RejectWithoutReason_Throws() {
        for (String reason : new String[]{null, "   "}) {
            assertThatThrownBy(() -> bookingManagementService.reviewTruckOnlyBooking(200,
                    ReviewBookingRequest.builder().decision(ReviewDecision.REJECT).reason(reason).build(), adminUserId))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_INVALID_INPUT);
        }
        verify(bookingRepository, never()).findByIdForUpdate(any());
    }

    @Test
    @DisplayName("Đơn thuê xe không còn ở PENDING_REVIEW (đã duyệt / đã hủy) → ERR_BOOKING_INVALID_STATUS, không đổi gì")
    void review_NotPending_Throws() {
        Booking booking = pendingTruckOnly();
        booking.setStatus(BookingStatus.CANCELLED);
        when(bookingRepository.findByIdForUpdate(200)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingManagementService.reviewTruckOnlyBooking(200,
                ReviewBookingRequest.builder().decision(ReviewDecision.APPROVE).build(), adminUserId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
        verify(bookingRepository, never()).save(any());
        verify(bookingAuditLogger, never()).logStatusChange(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Đơn trọn gói không qua bước duyệt → ERR_BOOKING_INVALID_STATUS")
    void review_FullPackage_Throws() {
        Booking booking = pendingTruckOnly();
        booking.setServiceMode(ServiceMode.FULL_PACKAGE);
        booking.setStatus(BookingStatus.NEW_PENDING_SURVEY);
        when(bookingRepository.findByIdForUpdate(200)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingManagementService.reviewTruckOnlyBooking(200,
                ReviewBookingRequest.builder().decision(ReviewDecision.APPROVE).build(), adminUserId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
    }

    @Test
    @DisplayName("Đơn không tồn tại → ERR_BOOKING_NOT_FOUND")
    void review_NotFound_Throws() {
        when(bookingRepository.findByIdForUpdate(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingManagementService.reviewTruckOnlyBooking(999,
                ReviewBookingRequest.builder().decision(ReviewDecision.APPROVE).build(), adminUserId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_NOT_FOUND);
    }
}
