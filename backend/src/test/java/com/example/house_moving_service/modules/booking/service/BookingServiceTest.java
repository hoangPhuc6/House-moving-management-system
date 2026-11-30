package com.example.house_moving_service.modules.booking.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.request.BookingLocationRequest;
import com.example.house_moving_service.modules.booking.dto.request.CancelBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.CoordinateRequest;
import com.example.house_moving_service.modules.booking.dto.request.CreateBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.RequestedServiceRequest;
import com.example.house_moving_service.modules.booking.dto.request.RouteCheckRequest;
import com.example.house_moving_service.modules.booking.dto.request.SurveyPreferenceRequest;
import com.example.house_moving_service.modules.booking.dto.response.BookingDetailResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSummaryResponse;
import com.example.house_moving_service.modules.booking.dto.response.RouteCheckResponse;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import com.example.house_moving_service.modules.booking.entity.BookingRoute;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.HouseType;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.booking.event.BookingCreatedEvent;
import com.example.house_moving_service.modules.booking.mapper.BookingMapper;
import com.example.house_moving_service.modules.booking.repository.BookingAuditLogRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.booking.repository.BookingServiceRepository;
import com.example.house_moving_service.modules.booking.service.impl.BookingServiceImpl;
import com.example.house_moving_service.modules.booking.util.BookingAuditAction;
import com.example.house_moving_service.modules.booking.util.BookingCodeGenerator;
import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.catalog.entity.ServiceType;
import com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode;
import com.example.house_moving_service.modules.catalog.service.ServiceLookupService;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.repository.CustomerRepository;
import com.example.house_moving_service.modules.identity.repository.UserRepository;
import com.example.house_moving_service.modules.pricing.dto.GeoPoint;
import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.helper.RouteDistanceHelper;
import com.example.house_moving_service.modules.survey.service.SurveyRadiusPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    // "Bây giờ" cố định: 2026-12-01 09:00 giờ Việt Nam
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 9, 0);

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private BookingRouteRepository bookingRouteRepository;
    @Mock
    private BookingServiceRepository bookingServiceRepository;
    @Mock
    private BookingAuditLogRepository bookingAuditLogRepository;

    @Mock
    private BookingAuditLogger bookingAuditLogger;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ServiceLookupService serviceLookupService;
    @Mock
    private RouteDistanceHelper routeDistanceHelper;
    @Mock
    private SurveyRadiusPolicy surveyRadiusPolicy;
    @Mock
    private BookingCodeGenerator bookingCodeGenerator;
    @Mock
    private BookingMapper bookingMapper;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private BookingServiceImpl bookingService;

    private Long userId;
    private User user;
    private Customer customer;
    private CreateBookingRequest request;

    // Km mẫu: điểm đi cách bãi 14,2 km (ngoài bán kính khảo sát 10 km), điểm đến 6,1 km, đi → đến 18,4 km
    private final RouteDistances distances = RouteDistances.builder()
            .distanceKm(new BigDecimal("18.40"))
            .depotToPickupKm(new BigDecimal("14.20"))
            .depotToDropoffKm(new BigDecimal("6.10"))
            .serviceRadiusKm(new BigDecimal("20"))
            .outOfServiceArea(false)
            .build();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(bookingService, "clock", Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE));

        userId = 1L;
        user = User.builder().id(userId).email("customer@example.com").isActive(true).build();
        customer = Customer.builder().id(userId).user(user).fullName("Nguyen Van A").phoneNumber("0912345678").build();

        request = CreateBookingRequest.builder()
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .desiredStartAt(NOW.plusDays(3))
                .contactName("Nguyen Van A")
                .contactPhone("0912345678")
                .note("Don nha can than")
                .pickup(BookingLocationRequest.builder()
                        .province("TP. Hồ Chí Minh").ward("Phường Sài Gòn").street("123 Nguyễn Trãi")
                        .address("123 Nguyễn Trãi, Phường Sài Gòn, TP. Hồ Chí Minh")
                        .lat(new BigDecimal("10.768")).lng(new BigDecimal("106.690"))
                        .houseType(HouseType.DEEP_ALLEY).floor(1).note("Hẻm 3m")
                        .build())
                .dropoff(BookingLocationRequest.builder()
                        .province("TP. Hồ Chí Minh").ward("Phường Bến Thành").street("456 Lê Lợi")
                        .address("456 Lê Lợi, Phường Bến Thành, TP. Hồ Chí Minh")
                        .lat(new BigDecimal("10.772")).lng(new BigDecimal("106.698"))
                        .houseType(HouseType.APARTMENT).floor(5)
                        .build())
                .services(List.of(
                        RequestedServiceRequest.builder().serviceId(201).quantity(2).build(),
                        RequestedServiceRequest.builder().serviceId(301).quantity(1).note("Tủ 3 cánh").build(),
                        RequestedServiceRequest.builder().serviceId(201).quantity(1).note("Thùng lớn").build()))
                .survey(SurveyPreferenceRequest.builder()
                        .method(SurveyPreferenceRequest.VIDEO_CALL)
                        .date(LocalDate.of(2026, 12, 2))
                        .timeSlotId(3)
                        .build())
                .build();
    }

    private static Service service(int id, String name, ServiceTypeCode group, boolean active) {
        return Service.builder().id(id).name(name).isActive(active)
                .serviceType(ServiceType.builder().code(group).build())
                .build();
    }

    private void stubCustomer() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(customerRepository.findById(userId)).thenReturn(Optional.of(customer));
    }

    private void stubSelectableServices() {
        when(serviceLookupService.findAllByIds(any())).thenReturn(List.of(
                service(201, "Thùng carton", ServiceTypeCode.PACKING, true),
                service(301, "Tháo lắp tủ", ServiceTypeCode.ASSEMBLY, true)));
    }

    private Booking stubSaveFlow() {
        Booking savedBooking = Booking.builder().id(1).bookingCode("BK-001").customer(customer)
                .serviceMode(ServiceMode.FULL_PACKAGE).status(BookingStatus.NEW_PENDING_SURVEY).build();
        when(routeDistanceHelper.resolveRouteDistances(any(), any())).thenReturn(distances);
        when(bookingCodeGenerator.generateUniqueBookingCode()).thenReturn("BK-001");
        when(bookingRepository.save(any(Booking.class))).thenReturn(savedBooking);
        when(bookingRouteRepository.save(any(BookingRoute.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingMapper.toDetailResponse(any(), any(), any(), any()))
                .thenReturn(BookingDetailResponse.builder().id(1).bookingCode("BK-001").build());
        return savedBooking;
    }

    // ==================== checkRoute ====================

    @Test
    @DisplayName("checkRoute: trả km, cờ ngoài vùng của bản đồ và có được khảo sát tận nơi theo quy tắc bán kính")
    void checkRoute_MapsDistancesAndSurveyRule() {
        when(routeDistanceHelper.resolveRouteDistances(
                new GeoPoint(new BigDecimal("10.9"), new BigDecimal("106.8")),
                new GeoPoint(new BigDecimal("10.78"), new BigDecimal("106.69")))).thenReturn(distances);
        when(surveyRadiusPolicy.isOnSiteAllowed(new BigDecimal("14.20"))).thenReturn(false);
        when(surveyRadiusPolicy.freeSurveyRadiusKm()).thenReturn(new BigDecimal("10"));

        RouteCheckResponse response = bookingService.checkRoute(RouteCheckRequest.builder()
                .pickup(CoordinateRequest.builder().lat(new BigDecimal("10.9")).lng(new BigDecimal("106.8")).build())
                .dropoff(CoordinateRequest.builder().lat(new BigDecimal("10.78")).lng(new BigDecimal("106.69")).build())
                .build());

        assertThat(response.distanceKm()).isEqualByComparingTo("18.40");
        assertThat(response.depotToPickupKm()).isEqualByComparingTo("14.20");
        assertThat(response.depotToDropoffKm()).isEqualByComparingTo("6.10");
        assertThat(response.outOfServiceArea()).isFalse();
        assertThat(response.serviceRadiusKm()).isEqualByComparingTo("20");
        assertThat(response.onSiteSurveyAllowed()).isFalse();
        assertThat(response.freeSurveyRadiusKm()).isEqualByComparingTo("10");
    }

    // ==================== createBooking ====================

    @Test
    @DisplayName("Tạo đơn trọn gói: lưu đơn chờ khảo sát không giá, lộ trình đủ cột + km, dịch vụ gộp trùng, nhật ký, phát event")
    void createBooking_Success_SavesAllAndPublishesEvent() {
        stubCustomer();
        stubSelectableServices();
        stubSaveFlow();

        BookingDetailResponse response = bookingService.createBooking(request, userId);
        assertThat(response.getBookingCode()).isEqualTo("BK-001");

        // Đơn: trọn gói, chờ khảo sát, chưa có giá
        ArgumentCaptor<Booking> bookingCaptor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(bookingCaptor.capture());
        Booking booking = bookingCaptor.getValue();
        assertThat(booking.getServiceMode()).isEqualTo(ServiceMode.FULL_PACKAGE);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.NEW_PENDING_SURVEY);
        assertThat(booking.getFinalAmount()).isNull();
        assertThat(booking.getDesiredStartAt()).isEqualTo(NOW.plusDays(3));
        assertThat(booking.getCustomer()).isSameAs(customer);

        // Lộ trình: địa chỉ 2 cấp, loại nhà, tầng, ghi chú thường, km từ bản đồ
        ArgumentCaptor<BookingRoute> routeCaptor = ArgumentCaptor.forClass(BookingRoute.class);
        verify(bookingRouteRepository).save(routeCaptor.capture());
        BookingRoute route = routeCaptor.getValue();
        assertThat(route.getPickupProvince()).isEqualTo("TP. Hồ Chí Minh");
        assertThat(route.getPickupWard()).isEqualTo("Phường Sài Gòn");
        assertThat(route.getPickupStreet()).isEqualTo("123 Nguyễn Trãi");
        assertThat(route.getPickupHouseType()).isEqualTo(HouseType.DEEP_ALLEY);
        assertThat(route.getPickupFloor()).isEqualTo(1);
        assertThat(route.getPickupNote()).isEqualTo("Hẻm 3m");
        assertThat(route.getDropoffWard()).isEqualTo("Phường Bến Thành");
        assertThat(route.getDropoffHouseType()).isEqualTo(HouseType.APARTMENT);
        assertThat(route.getDropoffFloor()).isEqualTo(5);
        assertThat(route.getEstimatedDistanceKm()).isEqualByComparingTo("18.40");
        assertThat(route.getDepotToPickupKm()).isEqualByComparingTo("14.20");
        assertThat(route.getDepotToDropoffKm()).isEqualByComparingTo("6.10");
        assertThat(route.isOutOfServiceArea()).isFalse();

        // Dịch vụ: 201 chọn 2 lần → 1 dòng số lượng 3, giữ ghi chú có nội dung; thứ tự khách chọn
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<com.example.house_moving_service.modules.booking.entity.BookingService>> servicesCaptor =
                ArgumentCaptor.forClass(List.class);
        verify(bookingServiceRepository).saveAll(servicesCaptor.capture());
        List<com.example.house_moving_service.modules.booking.entity.BookingService> saved = servicesCaptor.getValue();
        assertThat(saved).extracting(bs -> bs.getService().getId()).containsExactly(201, 301);
        assertThat(saved).extracting(com.example.house_moving_service.modules.booking.entity.BookingService::getQuantity)
                .containsExactly(3, 1);
        assertThat(saved).extracting(com.example.house_moving_service.modules.booking.entity.BookingService::getNote)
                .containsExactly("Thùng lớn", "Tủ 3 cánh");

        // Nhật ký CREATE
        verify(bookingAuditLogger).logStatusChange(eq(1), eq(userId), eq(BookingAuditAction.CREATE), any(),
                eq(null), eq(BookingStatus.NEW_PENDING_SURVEY));

        // Event cho phần khảo sát
        ArgumentCaptor<BookingCreatedEvent> eventCaptor = ArgumentCaptor.forClass(BookingCreatedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue()).isEqualTo(BookingCreatedEvent.builder()
                .bookingId(1).customerUserId(userId).serviceMode(ServiceMode.FULL_PACKAGE)
                .surveyMethod("VIDEO_CALL").surveyDate(LocalDate.of(2026, 12, 2)).surveyTimeSlotId(3)
                .depotToPickupKm(new BigDecimal("14.20"))
                .build());

        // VIDEO_CALL không cần kiểm bán kính
        verify(surveyRadiusPolicy, never()).isOnSiteAllowed(any());
    }

    @Test
    @DisplayName("Không chọn dịch vụ nào vẫn đặt được, không lưu dòng dịch vụ")
    void createBooking_WithoutServices_Succeeds() {
        request.setServices(List.of());
        stubCustomer();
        stubSaveFlow();

        bookingService.createBooking(request, userId);

        verifyNoInteractions(serviceLookupService);
        verify(bookingServiceRepository, never()).saveAll(anyList());
        verify(eventPublisher).publishEvent(any(BookingCreatedEvent.class));
    }

    @Test
    @DisplayName("Ngoài vùng phục vụ: vẫn nhận đơn, lưu cờ out_of_service_area")
    void createBooking_OutOfServiceArea_StillAcceptedAndFlagged() {
        request.setServices(List.of());
        stubCustomer();
        stubSaveFlow();
        when(routeDistanceHelper.resolveRouteDistances(any(), any())).thenReturn(RouteDistances.builder()
                .distanceKm(new BigDecimal("30")).depotToPickupKm(new BigDecimal("8"))
                .depotToDropoffKm(new BigDecimal("26")).serviceRadiusKm(new BigDecimal("20"))
                .outOfServiceArea(true).build());

        bookingService.createBooking(request, userId);

        ArgumentCaptor<BookingRoute> routeCaptor = ArgumentCaptor.forClass(BookingRoute.class);
        verify(bookingRouteRepository).save(routeCaptor.capture());
        assertThat(routeCaptor.getValue().isOutOfServiceArea()).isTrue();
    }

    @Test
    @DisplayName("Khảo sát tận nơi, điểm đi trong bán kính → nhận đơn")
    void createBooking_OnSiteInsideRadius_Succeeds() {
        request.getSurvey().setMethod(SurveyPreferenceRequest.ON_SITE);
        request.setServices(List.of());
        stubCustomer();
        stubSaveFlow();
        when(surveyRadiusPolicy.isOnSiteAllowed(new BigDecimal("14.20"))).thenReturn(true);

        bookingService.createBooking(request, userId);

        verify(bookingRepository).save(any(Booking.class));
    }

    @Test
    @DisplayName("Khảo sát tận nơi, điểm đi ngoài bán kính → lỗi, không lưu gì")
    void createBooking_OnSiteOutsideRadius_Throws() {
        request.getSurvey().setMethod(SurveyPreferenceRequest.ON_SITE);
        stubCustomer();
        stubSelectableServices();
        when(routeDistanceHelper.resolveRouteDistances(any(), any())).thenReturn(distances);
        when(surveyRadiusPolicy.isOnSiteAllowed(new BigDecimal("14.20"))).thenReturn(false);
        when(surveyRadiusPolicy.freeSurveyRadiusKm()).thenReturn(new BigDecimal("10"));

        assertThatThrownBy(() -> bookingService.createBooking(request, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_SURVEY_METHOD_NOT_ALLOWED);
        verify(bookingRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("Giờ chuyển nhà đúng bây giờ hoặc trong quá khứ → lỗi")
    void createBooking_StartNotInFuture_Throws() {
        request.setDesiredStartAt(NOW);

        assertThatThrownBy(() -> bookingService.createBooking(request, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_START_IN_PAST);
        verifyNoInteractions(bookingRepository, routeDistanceHelper);
    }

    @Test
    @DisplayName("Giờ chuyển nhà ngay sau bây giờ 1 phút vẫn nhận (không có mốc đặt trước tối thiểu)")
    void createBooking_StartJustAfterNow_Succeeds() {
        request.setDesiredStartAt(NOW.plusMinutes(1));
        request.setServices(List.of());
        stubCustomer();
        stubSaveFlow();

        bookingService.createBooking(request, userId);

        verify(bookingRepository).save(any(Booking.class));
    }

    @ParameterizedTest(name = "nhóm {0} → lỗi")
    @EnumSource(value = ServiceTypeCode.class, names = {"LABOR", "SURCHARGE"})
    @DisplayName("Khách gửi dịch vụ nhân công / phụ phí (Điều phối chọn) → lỗi, không lưu gì")
    void createBooking_StaffOnlyServiceGroup_Throws(ServiceTypeCode group) {
        request.setServices(List.of(RequestedServiceRequest.builder().serviceId(501).quantity(2).build()));
        stubCustomer();
        when(serviceLookupService.findAllByIds(any())).thenReturn(List.of(service(501, "Nhân công bốc xếp", group, true)));

        assertThatThrownBy(() -> bookingService.createBooking(request, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_SERVICE_NOT_ALLOWED);
        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Dịch vụ không tồn tại → ERR_SERVICE_NOT_FOUND")
    void createBooking_UnknownService_Throws() {
        request.setServices(List.of(RequestedServiceRequest.builder().serviceId(999).build()));
        stubCustomer();
        when(serviceLookupService.findAllByIds(any())).thenReturn(List.of());

        assertThatThrownBy(() -> bookingService.createBooking(request, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_SERVICE_NOT_FOUND);
    }

    @Test
    @DisplayName("Dịch vụ ngừng hoạt động → ERR_SERVICE_INACTIVE")
    void createBooking_InactiveService_Throws() {
        request.setServices(List.of(RequestedServiceRequest.builder().serviceId(201).build()));
        stubCustomer();
        when(serviceLookupService.findAllByIds(any()))
                .thenReturn(List.of(service(201, "Thùng carton", ServiceTypeCode.PACKING, false)));

        assertThatThrownBy(() -> bookingService.createBooking(request, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_SERVICE_INACTIVE);
    }

    @Test
    @DisplayName("Gói chỉ thuê xe chưa hỗ trợ ở bước này → lỗi")
    void createBooking_TruckOnly_NotSupportedYet() {
        request.setServiceMode(ServiceMode.TRUCK_ONLY);

        assertThatThrownBy(() -> bookingService.createBooking(request, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_SERVICE_MODE_UNSUPPORTED);
        verifyNoInteractions(bookingRepository);
    }

    @Test
    @DisplayName("Trọn gói không chọn hình thức khảo sát → lỗi")
    void createBooking_MissingSurvey_Throws() {
        request.setSurvey(null);

        assertThatThrownBy(() -> bookingService.createBooking(request, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_INVALID_INPUT);
    }

    @Test
    @DisplayName("Tài khoản chưa có hồ sơ khách hàng → ERR_CUSTOMER_NOT_FOUND")
    void testCreateBooking_CustomerNotFound() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(customerRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingService.createBooking(request, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_CUSTOMER_NOT_FOUND);
    }

    @Test
    @DisplayName("Ghi nhật ký lỗi → ném lỗi ra ngoài để transaction rollback, không phát event")
    void testCreateBooking_WhenSavingHistoryFails_ThenRollbackAll() {
        request.setServices(List.of());
        stubCustomer();
        stubSaveFlowWithoutMapper();
        when(bookingAuditLogger.logStatusChange(any(), any(), any(), any(), any(), any()))
                .thenThrow(new RuntimeException("Database error on history insert"));

        assertThatThrownBy(() -> bookingService.createBooking(request, userId))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Database error on history insert");
        verify(eventPublisher, never()).publishEvent(any());
    }

    private void stubSaveFlowWithoutMapper() {
        when(routeDistanceHelper.resolveRouteDistances(any(), any())).thenReturn(distances);
        when(bookingCodeGenerator.generateUniqueBookingCode()).thenReturn("BK-001");
        when(bookingRepository.save(any(Booking.class))).thenReturn(Booking.builder().id(1).bookingCode("BK-001").build());
        when(bookingRouteRepository.save(any(BookingRoute.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    // ==================== Tests for getBookingById ====================

    @Test
    @DisplayName("getBookingById: Should return detail response when valid user and booking exists")
    void testGetBookingById_Success() {
        Booking booking = Booking.builder()
                .id(100)
                .bookingCode("BKG202610190001")
                .customer(customer)
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .finalAmount(BigDecimal.valueOf(1000000))
                .build();

        BookingRoute route = BookingRoute.builder().id(1).booking(booking).pickupAddress("123 A").dropoffAddress("456 B").build();
        com.example.house_moving_service.modules.booking.entity.BookingService service = com.example.house_moving_service.modules.booking.entity.BookingService.builder().id(1).booking(booking).build();
        BookingAuditLog history = BookingAuditLog.builder().id(1).booking(booking).newStatus(BookingStatus.NEW_PENDING_SURVEY).build();

        BookingDetailResponse expectedResponse = BookingDetailResponse.builder()
                .id(100)
                .bookingCode("BKG202610190001")
                .build();

        when(bookingRepository.findById(100)).thenReturn(Optional.of(booking));
        when(bookingRouteRepository.findByBookingId(100)).thenReturn(Optional.of(route));
        when(bookingServiceRepository.findAllByBookingId(100)).thenReturn(List.of(service));
        when(bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(100)).thenReturn(List.of(history));
        when(bookingMapper.toDetailResponse(booking, route, List.of(service), List.of(history)))
                .thenReturn(expectedResponse);

        BookingDetailResponse response = bookingService.getBookingById(100, userId);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(100);
        assertThat(response.getBookingCode()).isEqualTo("BKG202610190001");
    }

    @Test
    @DisplayName("getBookingById: Should throw ERR_BOOKING_NOT_FOUND when booking does not exist")
    void testGetBookingById_NotFound() {
        when(bookingRepository.findById(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingService.getBookingById(999, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_NOT_FOUND);
    }

    @Test
    @DisplayName("getBookingById: Should throw ERR_BOOKING_FORBIDDEN on IDOR attack")
    void testGetBookingById_IdorAttack_ThrowsForbidden() {
        Customer otherCustomer = Customer.builder().id(99L).build();
        Booking otherBooking = Booking.builder()
                .id(100)
                .customer(otherCustomer)
                .build();

        when(bookingRepository.findById(100)).thenReturn(Optional.of(otherBooking));

        assertThatThrownBy(() -> bookingService.getBookingById(100, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_FORBIDDEN);
    }

    // ==================== Tests for getCustomerBookings ====================

    @Test
    @DisplayName("getCustomerBookings: Should return paged list when no status filter provided")
    void testGetCustomerBookings_WithoutStatus_Success() {
        Pageable pageable = PageRequest.of(0, 10);
        Booking booking = Booking.builder().id(100).bookingCode("BKG001").customer(customer).build();
        Page<Booking> page = new PageImpl<>(List.of(booking), pageable, 1);

        BookingSummaryResponse summary = BookingSummaryResponse.builder().id(100).bookingCode("BKG001").build();

        when(bookingRepository.findAllByCustomerId(userId, pageable)).thenReturn(page);
        when(bookingMapper.toSummaryResponse(booking)).thenReturn(summary);

        PageResponse<BookingSummaryResponse> response = bookingService.getCustomerBookings(userId, pageable);

        assertThat(response).isNotNull();
        assertThat(response.getPageNo()).isEqualTo(1);
        assertThat(response.getTotalElements()).isEqualTo(1);
        assertThat(response.getItems()).hasSize(1);
        assertThat(response.getItems().get(0).getBookingCode()).isEqualTo("BKG001");
    }

    @Test
    @DisplayName("getCustomerBookings: Should filter by status when status is provided")
    void testGetCustomerBookings_WithStatus_Success() {
        Pageable pageable = PageRequest.of(0, 10);
        Booking booking = Booking.builder().id(100).status(BookingStatus.QUOTED_PENDING_SCHEDULE).customer(customer).build();
        Page<Booking> page = new PageImpl<>(List.of(booking), pageable, 1);

        BookingSummaryResponse summary = BookingSummaryResponse.builder().id(100).status(BookingStatus.QUOTED_PENDING_SCHEDULE).build();

        when(bookingRepository.findAllByCustomerIdAndStatus(userId, BookingStatus.QUOTED_PENDING_SCHEDULE, pageable)).thenReturn(page);
        when(bookingMapper.toSummaryResponse(booking)).thenReturn(summary);

        PageResponse<BookingSummaryResponse> response = bookingService.getCustomerBookings(userId, BookingStatus.QUOTED_PENDING_SCHEDULE, pageable);

        assertThat(response).isNotNull();
        assertThat(response.getItems()).hasSize(1);
        assertThat(response.getItems().get(0).getStatus()).isEqualTo(BookingStatus.QUOTED_PENDING_SCHEDULE);
    }

    // ==================== Tests for cancelBooking ====================

    @Test
    @DisplayName("cancelBooking: Should cancel booking and record status history when in PENDING_SURVEY")
    void testCancelBooking_Success() {
        Booking booking = Booking.builder()
                .id(100)
                .bookingCode("BKG001")
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .customer(customer)
                .build();

        CancelBookingRequest cancelReq = CancelBookingRequest.builder().reason("Thay doi ke hoach").build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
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

        BookingDetailResponse response = bookingService.cancelBooking(100, cancelReq, userId);

        assertThat(response).isNotNull();
        assertThat(response.getStatus()).isEqualTo(BookingStatus.CANCELLED);

        // Verify booking status changed and saved
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        verify(bookingRepository).save(booking);

        // Verify history saved
        verify(bookingAuditLogger).logStatusChange(any(), any(), any(), any(), any(), any());

        // Verify event báo hủy đơn cho module khác
        verify(eventPublisher).publishEvent(new BookingCancelledEvent(100, userId, "Thay doi ke hoach"));
    }

    @Test
    @DisplayName("cancelBooking: Should throw ERR_BOOKING_NOT_FOUND when booking does not exist")
    void testCancelBooking_NotFound() {
        CancelBookingRequest cancelReq = CancelBookingRequest.builder().reason("Huy don").build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(bookingRepository.findById(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingService.cancelBooking(999, cancelReq, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_NOT_FOUND);
    }

    @Test
    @DisplayName("cancelBooking: Should throw ERR_BOOKING_FORBIDDEN on IDOR attack")
    void testCancelBooking_IdorAttack_ThrowsForbidden() {
        Customer otherCustomer = Customer.builder().id(99L).build();
        Booking otherBooking = Booking.builder().id(100).customer(otherCustomer).status(BookingStatus.NEW_PENDING_SURVEY).build();
        CancelBookingRequest cancelReq = CancelBookingRequest.builder().reason("Huy don").build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(bookingRepository.findById(100)).thenReturn(Optional.of(otherBooking));

        assertThatThrownBy(() -> bookingService.cancelBooking(100, cancelReq, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_FORBIDDEN);
    }

    @Test
    @DisplayName("cancelBooking: Should throw ERR_BOOKING_INVALID_STATUS when booking is CONFIRMED")
    void testCancelBooking_WhenStatusIsConfirmed_ThrowsInvalidStatus() {
        Booking booking = Booking.builder().id(100).customer(customer).status(BookingStatus.QUOTED_PENDING_SCHEDULE).build();
        CancelBookingRequest cancelReq = CancelBookingRequest.builder().reason("Huy don").build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(bookingRepository.findById(100)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.cancelBooking(100, cancelReq, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("cancelBooking: Should throw ERR_BOOKING_INVALID_STATUS when booking is already CANCELLED")
    void testCancelBooking_WhenAlreadyCancelled_ThrowsInvalidStatus() {
        Booking booking = Booking.builder().id(100).customer(customer).status(BookingStatus.CANCELLED).build();
        CancelBookingRequest cancelReq = CancelBookingRequest.builder().reason("Huy don").build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(bookingRepository.findById(100)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.cancelBooking(100, cancelReq, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
    }
}
