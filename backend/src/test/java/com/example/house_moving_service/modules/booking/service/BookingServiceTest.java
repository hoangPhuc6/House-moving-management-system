package com.example.house_moving_service.modules.booking.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.request.BookingLocationRequest;
import com.example.house_moving_service.modules.booking.dto.request.BookingVehicleRequest;
import com.example.house_moving_service.modules.booking.dto.request.CancelBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.CoordinateRequest;
import com.example.house_moving_service.modules.booking.dto.request.CreateBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.RequestedServiceRequest;
import com.example.house_moving_service.modules.booking.dto.request.RouteCheckRequest;
import com.example.house_moving_service.modules.booking.dto.request.SurveyPreferenceRequest;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.booking.dto.response.BookingAuditLogResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingDetailResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSummaryResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingVehicleResponse;
import com.example.house_moving_service.modules.booking.dto.response.RouteCheckResponse;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import com.example.house_moving_service.modules.booking.entity.BookingRoute;
import com.example.house_moving_service.modules.booking.entity.BookingVehicle;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.CancelMode;
import com.example.house_moving_service.modules.booking.enums.HouseType;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.booking.event.BookingCreatedEvent;
import com.example.house_moving_service.modules.booking.mapper.BookingMapper;
import com.example.house_moving_service.modules.booking.repository.BookingAuditLogRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.booking.repository.BookingServiceRepository;
import com.example.house_moving_service.modules.booking.repository.BookingVehicleRepository;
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
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.TruckOnlyOrder;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.helper.RouteDistanceHelper;
import com.example.house_moving_service.modules.pricing.service.TruckOnlyEstimateService;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.survey.service.SurveyRadiusPolicy;
import com.example.house_moving_service.modules.voucher.dto.VoucherDiscountRule;
import com.example.house_moving_service.modules.voucher.entity.Voucher;
import com.example.house_moving_service.modules.voucher.enums.DiscountType;
import com.example.house_moving_service.modules.voucher.service.VoucherLookupService;
import com.example.house_moving_service.modules.voucher.service.VoucherService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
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
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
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
    private TruckOnlyEstimateService truckOnlyEstimateService;
    @Mock
    private PricingSettingsProvider pricingSettingsProvider;
    @Mock
    private BookingVehicleRepository bookingVehicleRepository;
    @Mock
    private EntityManager entityManager;
    @Mock
    private BookingCodeGenerator bookingCodeGenerator;
    @Mock
    private BookingMapper bookingMapper;
    @Mock
    private BookingPeopleLookup bookingPeopleLookup;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private VoucherService voucherService;
    @Mock
    private VoucherLookupService voucherLookupService;

    @Mock
    private TripScheduleGateway tripScheduleGateway;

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
        // customers.id (500) khác users.id: tìm hồ sơ khách theo user_id, so quyền sở hữu bằng userId
        customer = Customer.builder().id(500L).userId(userId).user(user).build();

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
                        .method(SurveyMethod.VIDEO_CALL)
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
        when(customerRepository.findByUserId(userId)).thenReturn(Optional.of(customer));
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
                .desiredStartAt(NOW.plusDays(3))
                .surveyMethod(SurveyMethod.VIDEO_CALL).surveyDate(LocalDate.of(2026, 12, 2)).surveyTimeSlotId(3)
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
        request.getSurvey().setMethod(SurveyMethod.ON_SITE);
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
        request.getSurvey().setMethod(SurveyMethod.ON_SITE);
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
        when(customerRepository.findByUserId(userId)).thenReturn(Optional.empty());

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

    // ==================== createBooking: chỉ thuê xe ====================

    private static final int FIVE_TON = 5;
    private static final int ONE_TON = 1;

    private CreateBookingRequest truckRequest() {
        request.setServiceMode(ServiceMode.TRUCK_ONLY);
        request.setSurvey(null);
        request.setVehicles(List.of(
                BookingVehicleRequest.builder().vehicleTypeId(FIVE_TON).quantity(1).build(),
                BookingVehicleRequest.builder().vehicleTypeId(ONE_TON).quantity(1).build()));
        request.setWorkers(6);
        request.setRentalHours(new BigDecimal("4"));
        request.setServices(List.of(RequestedServiceRequest.builder().serviceId(201).quantity(20).build()));
        return request;
    }

    private final PricingResult truckPrice = PricingResult.builder()
            .lines(List.of())
            .amount(new BigDecimal("3500000")).discountAmount(BigDecimal.ZERO)
            .finalAmount(new BigDecimal("3500000")).depositRequired(new BigDecimal("700000"))
            .build();

    private void stubTruckFlow() {
        stubCustomer();
        when(routeDistanceHelper.resolveRouteDistances(any(), any())).thenReturn(distances);
        // Đơn có voucher gọi bản 3 tham số, nên bản 2 tham số có thể không được dùng
        lenient().when(truckOnlyEstimateService.price(any(), any())).thenReturn(truckPrice);
        when(bookingCodeGenerator.generateUniqueBookingCode()).thenReturn("BK-002");
        when(bookingRepository.save(any(Booking.class))).thenReturn(Booking.builder().id(2).bookingCode("BK-002")
                .customer(customer).serviceMode(ServiceMode.TRUCK_ONLY).status(BookingStatus.PENDING_REVIEW).build());
        when(bookingRouteRepository.save(any(BookingRoute.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingVehicleRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
        when(entityManager.getReference(eq(VehicleType.class), any()))
                .thenAnswer(inv -> VehicleType.builder().id(inv.getArgument(1)).build());
        when(bookingMapper.toDetailResponse(any(), any(), any(), any()))
                .thenReturn(BookingDetailResponse.builder().id(2).bookingCode("BK-002").build());
        when(bookingMapper.toVehicleResponses(anyList())).thenReturn(List.of(
                BookingVehicleResponse.builder().vehicleTypeId(FIVE_TON).quantity(1).build(),
                BookingVehicleResponse.builder().vehicleTypeId(ONE_TON).quantity(1).build()));
    }

    @Test
    @DisplayName("Thuê xe 5 tấn + 1,25 tấn, 6 người, 4 giờ, 20 thùng: chờ duyệt, lưu xe, dòng LABOR = 6 + vật tư, trả giá ngay")
    void createTruckOnly_Success() {
        truckRequest();
        stubTruckFlow();
        when(serviceLookupService.findAllByIds(any()))
                .thenReturn(List.of(service(201, "Thùng carton", ServiceTypeCode.PACKING, true)));
        Service labor = service(1, "Nhân công bốc xếp", ServiceTypeCode.LABOR, true);
        when(serviceLookupService.findByCode("LABOR")).thenReturn(Optional.of(labor));

        BookingDetailResponse response = bookingService.createBooking(request, userId);

        // Giá tính từ đúng xe, người, giờ, tầng, vật tư khách chọn; trả kèm response, không lưu
        ArgumentCaptor<TruckOnlyOrder> orderCaptor = ArgumentCaptor.forClass(TruckOnlyOrder.class);
        verify(truckOnlyEstimateService).price(orderCaptor.capture(), eq(distances));
        TruckOnlyOrder order = orderCaptor.getValue();
        assertThat(order.vehicles()).containsExactly(new VehicleItem(FIVE_TON, 1), new VehicleItem(ONE_TON, 1));
        assertThat(order.workers()).isEqualTo(6);
        assertThat(order.rentalHours()).isEqualByComparingTo("4");
        assertThat(order.floorsFrom()).isEqualTo(1);
        assertThat(order.floorsTo()).isEqualTo(5);
        assertThat(order.materials()).containsExactly(new ServiceItem(201, new BigDecimal("20"), null));
        assertThat(response.getPriceEstimate()).isSameAs(truckPrice);
        assertThat(response.getVehicles()).hasSize(2);

        // Đơn: thuê xe, chờ Điều phối duyệt, lưu số giờ thuê, chưa có giá chốt
        ArgumentCaptor<Booking> bookingCaptor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(bookingCaptor.capture());
        assertThat(bookingCaptor.getValue().getServiceMode()).isEqualTo(ServiceMode.TRUCK_ONLY);
        assertThat(bookingCaptor.getValue().getStatus()).isEqualTo(BookingStatus.PENDING_REVIEW);
        assertThat(bookingCaptor.getValue().getRentalHours()).isEqualByComparingTo("4");
        assertThat(bookingCaptor.getValue().getFinalAmount()).isNull();

        // Xe khách chọn
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<BookingVehicle>> vehiclesCaptor = ArgumentCaptor.forClass(List.class);
        verify(bookingVehicleRepository).saveAll(vehiclesCaptor.capture());
        assertThat(vehiclesCaptor.getValue()).extracting(v -> v.getVehicleType().getId()).containsExactly(FIVE_TON, ONE_TON);
        assertThat(vehiclesCaptor.getValue()).extracting(BookingVehicle::getQuantity).containsExactly(1, 1);

        // Dịch vụ: dòng nhân công 6 người trước, rồi 20 thùng
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<com.example.house_moving_service.modules.booking.entity.BookingService>> servicesCaptor =
                ArgumentCaptor.forClass(List.class);
        verify(bookingServiceRepository).saveAll(servicesCaptor.capture());
        assertThat(servicesCaptor.getValue()).extracting(bs -> bs.getService().getId()).containsExactly(1, 201);
        assertThat(servicesCaptor.getValue())
                .extracting(com.example.house_moving_service.modules.booking.entity.BookingService::getQuantity)
                .containsExactly(6, 20);

        // Nhật ký CREATE ở PENDING_REVIEW; event không có khảo sát; không kiểm bán kính khảo sát
        verify(bookingAuditLogger).logStatusChange(eq(2), eq(userId), eq(BookingAuditAction.CREATE), any(),
                eq(null), eq(BookingStatus.PENDING_REVIEW));
        ArgumentCaptor<BookingCreatedEvent> eventCaptor = ArgumentCaptor.forClass(BookingCreatedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().serviceMode()).isEqualTo(ServiceMode.TRUCK_ONLY);
        assertThat(eventCaptor.getValue().surveyMethod()).isNull();
        verifyNoInteractions(surveyRadiusPolicy);
    }

    @Test
    @DisplayName("Thuê xe 0 người, không mua vật tư: không có dòng LABOR, không lưu dòng dịch vụ nào")
    void createTruckOnly_ZeroWorkers_NoLaborLine() {
        truckRequest();
        request.setWorkers(0);
        request.setServices(List.of());
        stubTruckFlow();

        bookingService.createBooking(request, userId);

        verify(serviceLookupService, never()).findByCode(any());
        verify(bookingServiceRepository, never()).saveAll(anyList());
        verify(bookingVehicleRepository).saveAll(anyList());
    }

    @Test
    @DisplayName("Thuê xe chọn trùng loại xe: gộp thành 1 dòng, cộng số xe")
    void createTruckOnly_MergesSameVehicleType() {
        truckRequest();
        request.setWorkers(0);
        request.setServices(List.of());
        request.setVehicles(List.of(
                BookingVehicleRequest.builder().vehicleTypeId(FIVE_TON).quantity(1).build(),
                BookingVehicleRequest.builder().vehicleTypeId(FIVE_TON).quantity(2).build()));
        stubTruckFlow();

        bookingService.createBooking(request, userId);

        ArgumentCaptor<TruckOnlyOrder> orderCaptor = ArgumentCaptor.forClass(TruckOnlyOrder.class);
        verify(truckOnlyEstimateService).price(orderCaptor.capture(), any());
        assertThat(orderCaptor.getValue().vehicles()).containsExactly(new VehicleItem(FIVE_TON, 3));
    }

    @Test
    @DisplayName("Thuê xe chọn tháo lắp (ASSEMBLY) → 4008, không tính giá, không lưu gì")
    void createTruckOnly_Assembly_Rejected() {
        truckRequest();
        request.setServices(List.of(RequestedServiceRequest.builder().serviceId(301).build()));
        stubCustomer();
        when(serviceLookupService.findAllByIds(any()))
                .thenReturn(List.of(service(301, "Tháo lắp tủ", ServiceTypeCode.ASSEMBLY, true)));

        assertThatThrownBy(() -> bookingService.createBooking(request, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_SERVICE_NOT_ALLOWED);
        verifyNoInteractions(truckOnlyEstimateService, bookingRepository);
    }

    @Test
    @DisplayName("Thuê xe gửi kèm khảo sát → lỗi dữ liệu")
    void createTruckOnly_WithSurvey_Rejected() {
        truckRequest();
        request.setSurvey(SurveyPreferenceRequest.builder().method(SurveyMethod.VIDEO_CALL).build());

        assertThatThrownBy(() -> bookingService.createBooking(request, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_INVALID_INPUT);
        verifyNoInteractions(bookingRepository);
    }

    @ParameterizedTest(name = "bước tính giá báo {0} → không lưu gì")
    @EnumSource(value = ErrorCode.class, names = {"ERR_PRICE_RENTAL_HOURS_INVALID", "ERR_PRICE_WORKERS_EXCEED_CAPACITY",
            "ERR_PRICE_VEHICLE_TYPE_UNKNOWN", "ERR_PRICE_INVALID_INPUT"})
    @DisplayName("Thiếu / sai giờ thuê (3018), vượt sức chở (3016), loại xe lạ (3007), không có xe (3001): lỗi từ bước tính giá, không lưu gì")
    void createTruckOnly_PricingErrors_NothingSaved(ErrorCode code) {
        truckRequest();
        request.setServices(List.of());
        stubCustomer();
        when(routeDistanceHelper.resolveRouteDistances(any(), any())).thenReturn(distances);
        when(truckOnlyEstimateService.price(any(), any())).thenThrow(new AppException(code, "x", "y"));

        assertThatThrownBy(() -> bookingService.createBooking(request, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", code);
        verifyNoInteractions(bookingRepository, bookingVehicleRepository, bookingServiceRepository, eventPublisher);
    }

    @Test
    @DisplayName("Gói trọn gói bỏ qua xe / người / giờ nếu có gửi: không tính giá, không lưu xe")
    void createFullPackage_IgnoresTruckFields() {
        request.setVehicles(List.of(BookingVehicleRequest.builder().vehicleTypeId(FIVE_TON).build()));
        request.setWorkers(3);
        request.setRentalHours(new BigDecimal("4"));
        request.setServices(List.of());
        stubCustomer();
        stubSaveFlow();

        bookingService.createBooking(request, userId);

        verifyNoInteractions(truckOnlyEstimateService, bookingVehicleRepository);
        ArgumentCaptor<Booking> bookingCaptor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(bookingCaptor.capture());
        assertThat(bookingCaptor.getValue().getRentalHours()).isNull();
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
        // Nhật ký không đi qua toDetailResponse (sẽ nạp tài khoản người thao tác) mà qua dòng thời gian của khách
        when(bookingMapper.toDetailResponse(booking, route, List.of(service), List.of()))
                .thenReturn(expectedResponse);
        List<BookingAuditLogResponse> timeline = List.of(BookingAuditLogResponse.builder().id(1)
                .action("CREATE").newStatus(BookingStatus.NEW_PENDING_SURVEY).build());
        when(bookingMapper.toCustomerTimeline(List.of(history))).thenReturn(timeline);
        when(bookingPeopleLookup.customerAccountName(100)).thenReturn("Nguyen Van A");

        BookingDetailResponse response = bookingService.getBookingById(100, userId);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(100);
        assertThat(response.getBookingCode()).isEqualTo("BKG202610190001");
        assertThat(response.getAuditLogs()).isSameAs(timeline);
        assertThat(response.getCustomerName()).isEqualTo("Nguyen Van A");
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
        Customer otherCustomer = Customer.builder().id(99L).userId(99L).build();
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

        when(bookingRepository.findAllByCustomerUserId(userId, pageable)).thenReturn(page);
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

        when(bookingRepository.findAllByCustomerUserIdAndStatus(userId, BookingStatus.QUOTED_PENDING_SCHEDULE, pageable)).thenReturn(page);
        when(bookingMapper.toSummaryResponse(booking)).thenReturn(summary);

        PageResponse<BookingSummaryResponse> response = bookingService.getCustomerBookings(userId, BookingStatus.QUOTED_PENDING_SCHEDULE, pageable);

        assertThat(response).isNotNull();
        assertThat(response.getItems()).hasSize(1);
        assertThat(response.getItems().get(0).getStatus()).isEqualTo(BookingStatus.QUOTED_PENDING_SCHEDULE);
    }

    // ==================== Tests for cancelBooking ====================

    // NOW = 01/12/2026 09:00; mốc khóa 12 giờ → giờ đi từ 01/12/2026 21:00 trở đi là đủ sớm
    private Booking bookingInStatus(BookingStatus status, LocalDateTime startAt) {
        return Booking.builder().id(100).bookingCode("BK-2026-0100").customer(customer)
                .status(status).desiredStartAt(startAt).build();
    }

    private void stubCancelFlow(Booking booking) {
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(pricingSettingsProvider.get()).thenReturn(PricingSettingsSnapshot.builder().rescheduleLockHours(12).build());
        when(bookingRouteRepository.findByBookingId(100)).thenReturn(Optional.empty());
        when(bookingServiceRepository.findAllByBookingId(100)).thenReturn(Collections.emptyList());
        when(bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(100)).thenReturn(Collections.emptyList());
        when(bookingMapper.toDetailResponse(any(), any(), any(), any()))
                .thenReturn(BookingDetailResponse.builder().id(100).status(BookingStatus.CANCELLED).build());
    }

    private static CancelBookingRequest reason(String text) {
        return CancelBookingRequest.builder().reason(text).build();
    }

    @ParameterizedTest(name = "{0}: chưa cọc → hủy miễn phí, không có loại hủy")
    @EnumSource(value = BookingStatus.class, names = {"NEW_PENDING_SURVEY", "PENDING_REVIEW", "SURVEYED_PENDING_CONFIRM"})
    @DisplayName("Khách hủy đơn chưa cọc (trọn gói chờ khảo sát, thuê xe chờ duyệt, đã có báo giá chưa cọc)")
    void cancel_NotDeposited(BookingStatus status) {
        Booking booking = bookingInStatus(status, NOW.plusHours(2));
        stubCancelFlow(booking);

        BookingDetailResponse response = bookingService.cancelBooking(100, reason("  Thay đổi kế hoạch  "), userId);

        assertThat(response.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(booking.getCancelMode()).isNull();
        assertThat(booking.getCancelReason()).isEqualTo("Thay đổi kế hoạch");
        assertThat(booking.getCancelledAt()).isEqualTo(NOW);
        verify(bookingAuditLogger).logStatusChange(eq(100), eq(userId), eq(BookingAuditAction.CANCELLED),
                eq("Khách hủy (chưa cọc, hủy miễn phí): Thay đổi kế hoạch"), eq(status), eq(BookingStatus.CANCELLED));
        verify(eventPublisher).publishEvent(new BookingCancelledEvent(100, userId, "Thay đổi kế hoạch"));
    }

    @ParameterizedTest(name = "{0}, giờ đi sau {1} giờ → {2}")
    @CsvSource({
            // Đủ sớm (còn ≥ 12 giờ, đúng mốc 12 giờ vẫn được hoàn)
            "QUOTED_PENDING_SCHEDULE, 72, REFUND_FULL",
            "ASSIGNED, 13, REFUND_FULL",
            "ASSIGNED, 12, REFUND_FULL",
            // Sát giờ (còn < 12 giờ) hoặc đã quá giờ đi
            "QUOTED_PENDING_SCHEDULE, 11, FORFEIT",
            "ASSIGNED, 1, FORFEIT",
            "QUOTED_PENDING_SCHEDULE, -3, FORFEIT"
    })
    @DisplayName("Khách hủy đơn đã cọc: còn ≥ 12 giờ trước giờ đi → hoàn đủ, dưới 12 giờ → mất cọc; event mang loại hủy")
    void cancel_Deposited(BookingStatus status, int hoursBeforeStart, CancelMode expected) {
        Booking booking = bookingInStatus(status, NOW.plusHours(hoursBeforeStart));
        stubCancelFlow(booking);

        bookingService.cancelBooking(100, reason("Đổi ngày chuyển"), userId);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(booking.getCancelMode()).isEqualTo(expected);
        verify(eventPublisher).publishEvent(new BookingCancelledEvent(100, userId, "Đổi ngày chuyển", expected));
    }

    @ParameterizedTest(name = "khách muốn đi sau {0} giờ, chuyến đã dời sang sau {1} giờ → {2}")
    @CsvSource({"72, 5, FORFEIT", "5, 72, REFUND_FULL"})
    @DisplayName("Điều phối đã dời lịch: hoàn / giữ cọc tính theo giờ hẹn của chuyến, không theo giờ khách đặt ban đầu")
    void cancel_AfterReschedule_UsesTripStart(int desiredHours, int scheduledHours, CancelMode expected) {
        Booking booking = bookingInStatus(BookingStatus.ASSIGNED, NOW.plusHours(desiredHours));
        stubCancelFlow(booking);
        when(tripScheduleGateway.lockScheduledStart(100)).thenReturn(Optional.of(NOW.plusHours(scheduledHours)));

        bookingService.cancelBooking(100, reason("Đổi ý"), userId);

        assertThat(booking.getCancelMode()).isEqualTo(expected);
        // Khóa chuyến trước, khóa đơn sau: cùng thứ tự với thao tác của Leader, tránh deadlock
        InOrder order = inOrder(tripScheduleGateway, bookingRepository);
        order.verify(tripScheduleGateway).lockScheduledStart(100);
        order.verify(bookingRepository).findByIdForUpdate(100);
    }

    @Test
    @DisplayName("Đúng 12 giờ trừ 1 phút trước giờ đi → mất cọc")
    void cancel_OneMinuteInsideLock_Forfeit() {
        Booking booking = bookingInStatus(BookingStatus.ASSIGNED, NOW.plusHours(12).minusMinutes(1));
        stubCancelFlow(booking);

        bookingService.cancelBooking(100, reason("Bận việc"), userId);

        assertThat(booking.getCancelMode()).isEqualTo(CancelMode.FORFEIT);
        verify(bookingAuditLogger).logStatusChange(eq(100), eq(userId), eq(BookingAuditAction.CANCELLED),
                eq("Khách hủy (mất cọc (hủy sát giờ đi)): Bận việc"), eq(BookingStatus.ASSIGNED), eq(BookingStatus.CANCELLED));
    }

    @ParameterizedTest(name = "{0} → khách không được hủy")
    @EnumSource(value = BookingStatus.class, names = {"IN_TRANSIT", "PENDING_PAYMENT_OR_CLAIM", "COMPLETED", "CANCELLED", "EXPIRED"})
    @DisplayName("Xe đã chạy hoặc đơn đã kết thúc → ERR_BOOKING_INVALID_STATUS, không đổi gì")
    void cancel_NotCancellableByCustomer(BookingStatus status) {
        Booking booking = bookingInStatus(status, NOW.plusDays(1));
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.cancelBooking(100, reason("Hủy"), userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
        assertThat(booking.getStatus()).isEqualTo(status);
        verify(bookingRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("Đơn không tồn tại → ERR_BOOKING_NOT_FOUND")
    void testCancelBooking_NotFound() {
        when(bookingRepository.findByIdForUpdate(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingService.cancelBooking(999, reason("Hủy"), userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_NOT_FOUND);
    }

    @Test
    @DisplayName("Hủy đơn của khách khác (IDOR) → ERR_BOOKING_FORBIDDEN, không đổi gì")
    void testCancelBooking_IdorAttack_ThrowsForbidden() {
        Booking otherBooking = Booking.builder().id(100).customer(Customer.builder().id(99L).userId(99L).build())
                .status(BookingStatus.NEW_PENDING_SURVEY).build();
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(otherBooking));

        assertThatThrownBy(() -> bookingService.cancelBooking(100, reason("Hủy"), userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_FORBIDDEN);
        assertThat(otherBooking.getStatus()).isEqualTo(BookingStatus.NEW_PENDING_SURVEY);
        verify(bookingRepository, never()).save(any());
    }

    // ==================== createBooking: voucher ====================

    private static final Voucher VOUCHER = Voucher.builder().id(70).code("TET2027").build();

    // Giảm 10%, trần 200.000, đơn tối thiểu như tham số
    private static VoucherDiscountRule rule(String minOrder) {
        return VoucherDiscountRule.builder()
                .code("TET2027")
                .discountType(DiscountType.PERCENTAGE)
                .discountValue(new BigDecimal("10"))
                .maxDiscountAmount(new BigDecimal("200000"))
                .minOrderValue(new BigDecimal(minOrder))
                .build();
    }

    @Test
    @DisplayName("Không nhập mã (hoặc chỉ khoảng trắng): không đụng tới voucher, voucher_id null")
    void createBooking_BlankVoucher_Ignored() {
        request.setVoucherCode("   ");
        stubCustomer();
        stubSelectableServices();
        stubSaveFlow();

        bookingService.createBooking(request, userId);

        verifyNoInteractions(voucherService, voucherLookupService);
        ArgumentCaptor<Booking> bookingCaptor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(bookingCaptor.capture());
        assertThat(bookingCaptor.getValue().getVoucherId()).isNull();
    }

    @Test
    @DisplayName("Trọn gói có mã: khóa voucher theo gói và khách, lưu voucher_id, nhật ký ghi mã; chưa tính giảm")
    void createBooking_FullPackage_HoldsVoucher() {
        request.setVoucherCode("tet2027");
        stubCustomer();
        stubSelectableServices();
        stubSaveFlow();
        when(voucherService.lockForBooking("tet2027", ServiceMode.FULL_PACKAGE, userId)).thenReturn(VOUCHER);

        bookingService.createBooking(request, userId);

        ArgumentCaptor<Booking> bookingCaptor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(bookingCaptor.capture());
        assertThat(bookingCaptor.getValue().getVoucherId()).isEqualTo(70);
        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(bookingAuditLogger).logStatusChange(eq(1), eq(userId), eq(BookingAuditAction.CREATE), detail.capture(),
                eq(null), eq(BookingStatus.NEW_PENDING_SURVEY));
        assertThat(detail.getValue()).contains("voucher TET2027");
        verifyNoInteractions(voucherLookupService);
    }

    @Test
    @DisplayName("Mã không dùng được: lỗi của phần voucher trả nguyên cho khách, không tạo đơn")
    void createBooking_VoucherRejected_NoBooking() {
        request.setVoucherCode("HETLUOT");
        stubCustomer();
        stubSelectableServices();
        when(routeDistanceHelper.resolveRouteDistances(any(), any())).thenReturn(distances);
        when(voucherService.lockForBooking(anyString(), any(), any()))
                .thenThrow(new AppException(ErrorCode.ERR_VOUCHER_CUSTOMER_LIMIT_REACHED, "HETLUOT"));

        assertThatThrownBy(() -> bookingService.createBooking(request, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_VOUCHER_CUSTOMER_LIMIT_REACHED);
        verify(bookingRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("Thuê xe có mã: giá tính kèm số giảm theo voucher, lưu voucher_id, trả giá đã giảm")
    void createTruckOnly_WithVoucher_DiscountsEstimate() {
        truckRequest();
        request.setVoucherCode("TET2027");
        stubTruckFlow();
        when(serviceLookupService.findAllByIds(any()))
                .thenReturn(List.of(service(201, "Thùng carton", ServiceTypeCode.PACKING, true)));
        when(serviceLookupService.findByCode("LABOR"))
                .thenReturn(Optional.of(service(1, "Nhân công bốc xếp", ServiceTypeCode.LABOR, true)));
        VoucherDiscountRule rule = rule("1000000");
        when(voucherService.lockForBooking("TET2027", ServiceMode.TRUCK_ONLY, userId)).thenReturn(VOUCHER);
        when(voucherLookupService.findRule(70)).thenReturn(Optional.of(rule));
        when(voucherLookupService.discountFor(rule, new BigDecimal("3500000"))).thenReturn(new BigDecimal("200000"));
        PricingResult discounted = PricingResult.builder().lines(List.of())
                .amount(new BigDecimal("3500000")).discountAmount(new BigDecimal("200000"))
                .finalAmount(new BigDecimal("3300000")).depositRequired(new BigDecimal("660000"))
                .build();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<UnaryOperator<BigDecimal>> discountOf = ArgumentCaptor.forClass(UnaryOperator.class);
        when(truckOnlyEstimateService.price(any(), eq(distances), discountOf.capture())).thenReturn(discounted);

        BookingDetailResponse response = bookingService.createBooking(request, userId);

        // Cách tính giảm đưa cho phần giá là theo voucher của đơn
        assertThat(discountOf.getValue().apply(new BigDecimal("3500000"))).isEqualByComparingTo("200000");
        assertThat(response.getPriceEstimate()).isSameAs(discounted);
        verify(truckOnlyEstimateService, never()).price(any(), any());
        ArgumentCaptor<Booking> bookingCaptor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(bookingCaptor.capture());
        assertThat(bookingCaptor.getValue().getVoucherId()).isEqualTo(70);
    }

    @Test
    @DisplayName("Thuê xe có mã mà tổng chưa đạt giá trị tối thiểu: lỗi 3005, không tạo đơn")
    void createTruckOnly_VoucherMinOrderNotMet_Rejected() {
        truckRequest();
        request.setVoucherCode("TET2027");
        stubCustomer();
        when(routeDistanceHelper.resolveRouteDistances(any(), any())).thenReturn(distances);
        when(serviceLookupService.findAllByIds(any()))
                .thenReturn(List.of(service(201, "Thùng carton", ServiceTypeCode.PACKING, true)));
        when(voucherService.lockForBooking("TET2027", ServiceMode.TRUCK_ONLY, userId)).thenReturn(VOUCHER);
        when(voucherLookupService.findRule(70)).thenReturn(Optional.of(rule("5000000")));
        when(truckOnlyEstimateService.price(any(), eq(distances), any())).thenReturn(truckPrice);

        assertThatThrownBy(() -> bookingService.createBooking(request, userId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_VOUCHER_MIN_VALUE);
        verify(bookingRepository, never()).save(any());
        verifyNoInteractions(bookingVehicleRepository, eventPublisher);
    }
}
