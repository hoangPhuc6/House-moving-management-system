package com.example.house_moving_service.modules.booking.service;

import com.example.house_moving_service.modules.booking.dto.request.BookingManagementFilterRequest;
import com.example.house_moving_service.modules.booking.dto.request.ManagementCancelBookingRequest;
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
import com.example.house_moving_service.modules.booking.dto.response.BookingAuditLogResponse;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import com.example.house_moving_service.modules.booking.enums.CancelCause;
import com.example.house_moving_service.modules.booking.enums.CancelMode;
import com.example.house_moving_service.modules.booking.util.CancelModePolicy;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;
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
import com.example.house_moving_service.modules.booking.event.TruckOnlyBookingApprovedEvent;
import com.example.house_moving_service.modules.booking.entity.BookingVehicle;
import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.SystemServiceCode;
import com.example.house_moving_service.modules.survey.dto.response.SurveySnapshot;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.service.SurveyLookupService;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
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
    private PricingSettingsProvider pricingSettingsProvider;
    @Mock
    private BookingMapper bookingMapper;
    @Mock
    private BookingPeopleLookup bookingPeopleLookup;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private SurveyLookupService surveyLookupService;

    @Mock
    private TripScheduleGateway tripScheduleGateway;

    @Mock
    private TripCapacityGateway tripCapacityGateway;

    @InjectMocks
    private BookingManagementServiceImpl bookingManagementService;

    private Long adminUserId;
    private User adminUser;
    private Customer customer;
    private Booking booking;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(bookingManagementService, "clock",
                Clock.fixed(NOW.atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant(), ZoneId.of("Asia/Ho_Chi_Minh")));
        adminUserId = 99L;
        adminUser = User.builder().id(adminUserId).email("admin@housemoving.vn").isActive(true).build();
        customer = Customer.builder().id(1L).userId(1L).build();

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
        // Nhật ký đi riêng qua toAuditLogResponses kèm tên tra bằng SQL (không qua entity tài khoản)
        when(bookingMapper.toDetailResponse(booking, route, List.of(service), List.of()))
                .thenReturn(expectedDetail);
        when(bookingPeopleLookup.customerAccountName(100)).thenReturn("Lê Văn B");
        Map<Long, String> names = Map.of(3L, "Lê Minh Châu");
        when(bookingPeopleLookup.actorNames(List.of(history))).thenReturn(names);
        List<BookingAuditLogResponse> logs = List.of(BookingAuditLogResponse.builder().id(1).actorUserId(3L)
                .actorName("Lê Minh Châu").build());
        when(bookingMapper.toAuditLogResponses(List.of(history), names)).thenReturn(logs);

        BookingDetailResponse response = bookingManagementService.getBookingDetailByManagement(100);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(100);
        assertThat(response.getBookingCode()).isEqualTo("BKG20261019001");
        assertThat(response.getCustomerName()).isEqualTo("Lê Văn B");
        assertThat(response.getAuditLogs()).isSameAs(logs);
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

    // NOW = 01/12/2026 09:00, mốc khóa 12 giờ
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 9, 0);

    private void stubManagementCancel(Booking target) {
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(target));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(pricingSettingsProvider.get()).thenReturn(PricingSettingsSnapshot.builder().rescheduleLockHours(12).build());
        when(bookingRouteRepository.findByBookingId(100)).thenReturn(Optional.empty());
        when(bookingServiceRepository.findAllByBookingId(100)).thenReturn(Collections.emptyList());
        when(bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(100)).thenReturn(Collections.emptyList());
        when(bookingMapper.toDetailResponse(any(), any(), any(), any()))
                .thenReturn(BookingDetailResponse.builder().id(100).status(BookingStatus.CANCELLED).build());
        // Mặc định khách tự khai qua ảnh: CUSTOMER_FAULT hợp lệ (chỉ nguyên nhân đó mới tra khảo sát)
        lenient().when(surveyLookupService.findLatestSubmittedSurvey(100)).thenReturn(Optional.of(survey(SurveyMethod.PHOTO)));
    }

    private static SurveySnapshot survey(SurveyMethod method) {
        return SurveySnapshot.builder().id(7).bookingId(100).surveyMethod(method).build();
    }

    private static ManagementCancelBookingRequest cancel(CancelCause cause, String reason) {
        return ManagementCancelBookingRequest.builder().cause(cause).reason(reason).build();
    }

    @ParameterizedTest(name = "{0}, {1}, giờ đi sau {2} giờ → {3}")
    @CsvSource({
            // Theo yêu cầu khách: như khách tự hủy
            "QUOTED_PENDING_SCHEDULE, CUSTOMER_REQUEST, 24, REFUND_FULL",
            "ASSIGNED, CUSTOMER_REQUEST, 5, FORFEIT",
            // Khách khai sai không đồng ý giá mới: hoàn một phần, kể cả khi xe đang chạy (tại điểm đi)
            "IN_TRANSIT, CUSTOMER_FAULT, -1, REFUND_PARTIAL",
            "ASSIGNED, CUSTOMER_FAULT, 48, REFUND_PARTIAL",
            // Công ty hủy: hoàn đủ, kể cả sát giờ hay xe đang chạy
            "ASSIGNED, COMPANY, 2, REFUND_FULL",
            "IN_TRANSIT, COMPANY, -2, REFUND_FULL"
    })
    @DisplayName("Đơn đã cọc: loại hủy suy từ nguyên nhân; lưu đủ, nhật ký có nguyên nhân + loại hủy, event mang loại hủy")
    void managementCancel_Deposited(BookingStatus status, CancelCause cause, int hoursBeforeStart, CancelMode expected) {
        booking.setStatus(status);
        booking.setDesiredStartAt(NOW.plusHours(hoursBeforeStart));
        stubManagementCancel(booking);

        BookingDetailResponse response = bookingManagementService.cancelBookingByManagement(100,
                cancel(cause, "  Lý do hủy  "), adminUserId);

        assertThat(response.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(booking.getCancelMode()).isEqualTo(expected);
        assertThat(booking.getCancelReason()).isEqualTo("Lý do hủy");
        assertThat(booking.getCancelledAt()).isEqualTo(NOW);
        verify(bookingAuditLogger).logStatusChange(eq(100), eq(adminUserId), eq(BookingAuditAction.CANCELLED),
                eq("Điều phối hủy, " + CancelModePolicy.describeCause(cause) + " ("
                        + CancelModePolicy.describe(expected) + "): Lý do hủy"),
                eq(status), eq(BookingStatus.CANCELLED));
        verify(eventPublisher).publishEvent(new BookingCancelledEvent(100, adminUserId, "Lý do hủy", expected));
    }

    @ParameterizedTest(name = "{0}: chưa cọc → không có loại hủy với mọi nguyên nhân")
    @EnumSource(value = BookingStatus.class, names = {"NEW_PENDING_SURVEY", "PENDING_REVIEW", "SURVEYED_PENDING_CONFIRM"})
    @DisplayName("Đơn chưa cọc (kể cả trọn gói quá giờ đi chưa khảo sát): hủy, cancel_mode trống")
    void managementCancel_NotDeposited(BookingStatus status) {
        for (CancelCause cause : CancelCause.values()) {
            Booking target = Booking.builder().id(100).customer(customer).status(status)
                    .desiredStartAt(NOW.minusHours(1)).build();
            org.mockito.Mockito.reset(bookingRepository, eventPublisher);
            stubManagementCancel(target);

            bookingManagementService.cancelBookingByManagement(100, cancel(cause, "Hủy tay"), adminUserId);

            assertThat(target.getStatus()).isEqualTo(BookingStatus.CANCELLED);
            assertThat(target.getCancelMode()).as("nguyên nhân %s", cause).isNull();
            verify(eventPublisher).publishEvent(new BookingCancelledEvent(100, adminUserId, "Hủy tay"));
        }
    }

    @ParameterizedTest(name = "khảo sát {0} → hủy được, REFUND_PARTIAL")
    @EnumSource(value = SurveyMethod.class, names = {"PHOTO", "VIDEO_CALL"})
    @DisplayName("CUSTOMER_FAULT khi khách tự khai (PHOTO / VIDEO_CALL), đơn ASSIGNED đã cọc → CANCELLED, REFUND_PARTIAL")
    void customerFault_SelfDeclaredSurvey(SurveyMethod method) {
        booking.setStatus(BookingStatus.ASSIGNED);
        booking.setDesiredStartAt(NOW.plusHours(48));
        stubManagementCancel(booking);
        when(surveyLookupService.findLatestSubmittedSurvey(100)).thenReturn(Optional.of(survey(method)));

        bookingManagementService.cancelBookingByManagement(100, cancel(CancelCause.CUSTOMER_FAULT, "Khai thiếu đồ"),
                adminUserId);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(booking.getCancelMode()).isEqualTo(CancelMode.REFUND_PARTIAL);
        verify(eventPublisher).publishEvent(new BookingCancelledEvent(100, adminUserId, "Khai thiếu đồ",
                CancelMode.REFUND_PARTIAL));
    }

    @Test
    @DisplayName("CUSTOMER_FAULT khi khảo sát ON_SITE → 4009, đơn không đổi, không phát event")
    void customerFault_OnSiteSurvey_Rejected() {
        booking.setStatus(BookingStatus.ASSIGNED);
        booking.setDesiredStartAt(NOW.plusHours(48));
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));
        when(surveyLookupService.findLatestSubmittedSurvey(100)).thenReturn(Optional.of(survey(SurveyMethod.ON_SITE)));

        assertThatThrownBy(() -> bookingManagementService.cancelBookingByManagement(100,
                cancel(CancelCause.CUSTOMER_FAULT, "Khai thiếu đồ"), adminUserId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_CUSTOMER_FAULT_NOT_ALLOWED);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.ASSIGNED);
        assertThat(booking.getCancelMode()).isNull();
        verify(bookingRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("CUSTOMER_FAULT khi đơn không có khảo sát đã chốt (thuê xe) → 4009, không hủy")
    void customerFault_NoSubmittedSurvey_Rejected() {
        booking.setStatus(BookingStatus.ASSIGNED);
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));
        when(surveyLookupService.findLatestSubmittedSurvey(100)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingManagementService.cancelBookingByManagement(100,
                cancel(CancelCause.CUSTOMER_FAULT, "Khai sai"), adminUserId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_CUSTOMER_FAULT_NOT_ALLOWED);
        verify(bookingRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("COMPANY khi khảo sát ON_SITE → vẫn hủy được, REFUND_FULL (không tra khảo sát)")
    void company_OnSiteSurvey_Allowed() {
        booking.setStatus(BookingStatus.ASSIGNED);
        booking.setDesiredStartAt(NOW.plusHours(48));
        stubManagementCancel(booking);
        lenient().when(surveyLookupService.findLatestSubmittedSurvey(100))
                .thenReturn(Optional.of(survey(SurveyMethod.ON_SITE)));

        bookingManagementService.cancelBookingByManagement(100, cancel(CancelCause.COMPANY, "Đo sai, công ty hủy"),
                adminUserId);

        assertThat(booking.getCancelMode()).isEqualTo(CancelMode.REFUND_FULL);
        verify(surveyLookupService, never()).findLatestSubmittedSurvey(any());
    }

    @Test
    @DisplayName("Không gửi nguyên nhân → mặc định theo yêu cầu khách")
    void managementCancel_DefaultCause() {
        assertThat(ManagementCancelBookingRequest.builder().reason("x").build().getCause())
                .isEqualTo(CancelCause.CUSTOMER_REQUEST);
    }

    @ParameterizedTest(name = "{0} → không hủy được")
    @EnumSource(value = BookingStatus.class, names = {"PENDING_PAYMENT_OR_CLAIM", "COMPLETED", "CANCELLED", "EXPIRED"})
    @DisplayName("Đã giao xong hoặc đã kết thúc → ERR_BOOKING_INVALID_STATUS, không đổi gì")
    void managementCancel_NotCancellable(BookingStatus status) {
        booking.setStatus(status);
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingManagementService.cancelBookingByManagement(100,
                cancel(CancelCause.COMPANY, "Hủy"), adminUserId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
        assertThat(booking.getStatus()).isEqualTo(status);
        verify(bookingRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("Đơn không tồn tại → ERR_BOOKING_NOT_FOUND")
    void testCancelBookingByManagement_NotFound() {
        when(bookingRepository.findByIdForUpdate(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingManagementService.cancelBookingByManagement(999,
                cancel(CancelCause.COMPANY, "Hủy"), adminUserId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_NOT_FOUND);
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
                .desiredStartAt(LocalDateTime.of(2030, 3, 1, 8, 0))
                .build();
    }

    private void stubReload(Booking booking) {
        stubStoredOrder();
        when(bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(200)).thenReturn(Collections.emptyList());
        when(bookingMapper.toDetailResponse(any(), any(), any(), any())).thenAnswer(inv -> BookingDetailResponse.builder()
                .id(200).status(((Booking) inv.getArgument(0)).getStatus()).build());
    }

    private void stubStoredOrder() {
        // Lộ trình, xe, dịch vụ đã lưu lúc đặt: dùng để dựng dữ liệu báo giá hệ thống khi duyệt
        when(bookingRouteRepository.findByBookingId(200)).thenReturn(Optional.of(BookingRoute.builder().id(1)
                .pickupFloor(3).dropoffFloor(0)
                .estimatedDistanceKm(new BigDecimal("12.40")).depotToPickupKm(new BigDecimal("5.00"))
                .depotToDropoffKm(new BigDecimal("15.20")).build()));
        when(bookingVehicleRepository.findAllByBookingIdOrderByIdAsc(200)).thenReturn(List.of(BookingVehicle.builder()
                .vehicleType(VehicleType.builder().id(2).build()).quantity(1).build()));
        when(bookingServiceRepository.findAllByBookingId(200)).thenReturn(List.of(
                com.example.house_moving_service.modules.booking.entity.BookingService.builder()
                        .service(Service.builder().id(1).code(SystemServiceCode.LABOR.name()).build()).quantity(2).build(),
                com.example.house_moving_service.modules.booking.entity.BookingService.builder()
                        .service(Service.builder().id(7).code("BOX_M").build()).quantity(10).note("Thùng vừa").build()));
    }

    @Test
    @DisplayName("Duyệt đơn thuê xe: PENDING_REVIEW → SURVEYED_PENDING_CONFIRM, nhật ký REVIEW_APPROVED, không hủy, phát event lập báo giá hệ thống")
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
        // Báo giá hệ thống (M5) nhận đúng dữ liệu lúc đặt: xe, số người từ dòng LABOR, vật tư, giờ thuê, lầu, km
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue()).isInstanceOf(TruckOnlyBookingApprovedEvent.class);
        TruckOnlyBookingApprovedEvent approved = (TruckOnlyBookingApprovedEvent) event.getValue();
        assertThat(approved.bookingId()).isEqualTo(200);
        assertThat(approved.actorUserId()).isEqualTo(adminUserId);
        assertThat(approved.order().vehicles()).containsExactly(new VehicleItem(2, 1));
        assertThat(approved.order().workers()).isEqualTo(2);
        assertThat(approved.order().rentalHours()).isEqualByComparingTo("4");
        assertThat(approved.order().floorsFrom()).isEqualTo(3);
        assertThat(approved.order().materials()).containsExactly(new ServiceItem(7, BigDecimal.valueOf(10), "Thùng vừa"));
        assertThat(approved.route().distanceKm()).isEqualByComparingTo("12.40");
        assertThat(approved.route().depotToDropoffKm()).isEqualByComparingTo("15.20");
        verify(bookingVehicleRepository, atLeastOnce()).findAllByBookingIdOrderByIdAsc(200);
    }

    @Test
    @DisplayName("Khung giờ thiếu xe hoặc người → 4010, đơn vẫn chờ duyệt, không lập báo giá")
    void review_ApproveWithoutCapacity() {
        Booking booking = pendingTruckOnly();
        when(bookingRepository.findByIdForUpdate(200)).thenReturn(Optional.of(booking));
        stubStoredOrder();
        LocalDateTime start = LocalDateTime.of(2030, 3, 1, 8, 0);
        when(tripCapacityGateway.findShortages(start, start.plusHours(4), java.util.Map.of(2, 1), 2, 200))
                .thenReturn(List.of("Xe 2 tấn cần 1, còn 0"));

        assertThatThrownBy(() -> bookingManagementService.reviewTruckOnlyBooking(200,
                ReviewBookingRequest.builder().decision(ReviewDecision.APPROVE).build(), adminUserId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_CAPACITY_SHORTAGE)
                .hasMessageContaining("Xe 2 tấn cần 1, còn 0");
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING_REVIEW);
        verify(eventPublisher, never()).publishEvent(any(Object.class));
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
