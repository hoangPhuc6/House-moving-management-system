package com.example.house_moving_service.modules.booking.service.impl;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.request.BookingLocationRequest;
import com.example.house_moving_service.modules.booking.dto.request.BookingVehicleRequest;
import com.example.house_moving_service.modules.booking.dto.request.CancelBookingRequest;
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
import com.example.house_moving_service.modules.booking.entity.BookingVehicle;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.CancelMode;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.booking.event.BookingCreatedEvent;
import com.example.house_moving_service.modules.booking.mapper.BookingMapper;
import com.example.house_moving_service.modules.booking.repository.BookingAuditLogRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.booking.repository.BookingServiceRepository;
import com.example.house_moving_service.modules.booking.repository.BookingVehicleRepository;
import com.example.house_moving_service.modules.booking.service.TripScheduleGateway;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingPeopleLookup;
import com.example.house_moving_service.modules.booking.service.BookingService;
import com.example.house_moving_service.modules.booking.util.BookingAuditAction;
import com.example.house_moving_service.modules.booking.util.BookingCodeGenerator;
import com.example.house_moving_service.modules.booking.util.BookingStatusTransitions;
import com.example.house_moving_service.modules.booking.util.CancelModePolicy;
import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode;
import com.example.house_moving_service.modules.catalog.service.ServiceLookupService;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.identity.repository.CustomerRepository;
import com.example.house_moving_service.modules.identity.repository.UserRepository;
import com.example.house_moving_service.modules.pricing.dto.GeoPoint;
import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.TruckOnlyOrder;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.engine.model.SystemServiceCode;
import com.example.house_moving_service.modules.pricing.helper.RouteDistanceHelper;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import com.example.house_moving_service.modules.pricing.service.TruckOnlyEstimateService;
import com.example.house_moving_service.modules.voucher.dto.VoucherDiscountRule;
import com.example.house_moving_service.modules.voucher.entity.Voucher;
import com.example.house_moving_service.modules.voucher.service.VoucherLookupService;
import com.example.house_moving_service.modules.voucher.service.VoucherService;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.service.SurveyRadiusPolicy;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@org.springframework.stereotype.Service
@Slf4j
@RequiredArgsConstructor
public class BookingServiceImpl implements BookingService {

    private final BookingRepository bookingRepository;
    private final BookingRouteRepository bookingRouteRepository;
    private final BookingServiceRepository bookingServiceRepository;
    private final BookingVehicleRepository bookingVehicleRepository;
    private final BookingAuditLogRepository bookingAuditLogRepository;
    private final BookingAuditLogger bookingAuditLogger;
    private final BookingPeopleLookup bookingPeopleLookup;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final ServiceLookupService serviceLookupService;
    private final RouteDistanceHelper routeDistanceHelper;
    private final SurveyRadiusPolicy surveyRadiusPolicy;
    private final TruckOnlyEstimateService truckOnlyEstimateService;
    private final VoucherService voucherService;
    private final VoucherLookupService voucherLookupService;
    private final PricingSettingsProvider pricingSettingsProvider;
    private final BookingCodeGenerator bookingCodeGenerator;
    private final BookingMapper bookingMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final TripScheduleGateway tripScheduleGateway;
    private final Clock clock;
    // Loại xe thuộc phần lịch xe chưa có hàm tra cứu: lấy reference qua JPA (loại xe đã được engine giá kiểm)
    private final EntityManager entityManager;

    // Nhóm dịch vụ khách được chọn lúc đặt. Trọn gói: tiện ích mong muốn (vật tư, tháo lắp).
    // Thuê xe: chỉ vật tư đóng gói mua kèm (bán đứt); tháo lắp cần khảo sát và biên bản tình trạng nên chỉ ở trọn gói.
    // Xe, nhân công (LABOR), phụ phí (SURCHARGE) khách không chọn qua danh sách dịch vụ
    private static final Set<ServiceTypeCode> FULL_PACKAGE_SELECTABLE_GROUPS =
            EnumSet.of(ServiceTypeCode.PACKING, ServiceTypeCode.ASSEMBLY);
    private static final Set<ServiceTypeCode> TRUCK_ONLY_SELECTABLE_GROUPS = EnumSet.of(ServiceTypeCode.PACKING);

    @Override
    @Transactional(readOnly = true)
    public RouteCheckResponse checkRoute(RouteCheckRequest request) {
        RouteDistances distances = routeDistanceHelper.resolveRouteDistances(
                new GeoPoint(request.getPickup().getLat(), request.getPickup().getLng()),
                new GeoPoint(request.getDropoff().getLat(), request.getDropoff().getLng()));
        return RouteCheckResponse.builder()
                .distanceKm(distances.distanceKm())
                .depotToPickupKm(distances.depotToPickupKm())
                .depotToDropoffKm(distances.depotToDropoffKm())
                .outOfServiceArea(distances.outOfServiceArea())
                .serviceRadiusKm(distances.serviceRadiusKm())
                .onSiteSurveyAllowed(surveyRadiusPolicy.isOnSiteAllowed(distances.depotToPickupKm()))
                .freeSurveyRadiusKm(surveyRadiusPolicy.freeSurveyRadiusKm())
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BookingDetailResponse createBooking(CreateBookingRequest request, Long currentUserId) {
        log.info("Starting createBooking ({}) for user: {}", request.getServiceMode(), currentUserId);
        boolean fullPackage = request.getServiceMode() == ServiceMode.FULL_PACKAGE;

        // 1. Khảo sát: trọn gói bắt buộc chọn hình thức; thuê xe không khảo sát
        if (fullPackage && request.getSurvey() == null) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "đơn trọn gói phải chọn hình thức khảo sát");
        }
        if (!fullPackage && request.getSurvey() != null) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "đơn thuê xe không có khảo sát");
        }

        // 2. Giờ chuyển nhà ở tương lai; không có mốc đặt trước tối thiểu
        if (!request.getDesiredStartAt().isAfter(LocalDateTime.now(clock))) {
            throw new AppException(ErrorCode.ERR_BOOKING_START_IN_PAST);
        }

        // 3. Khách hàng
        userRepository.findById(currentUserId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_UNAUTHORIZED));
        Customer customer = customerRepository.findByUserId(currentUserId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_CUSTOMER_NOT_FOUND));

        // 4. Dịch vụ khách chọn: gộp trùng, kiểm tồn tại / đang hoạt động / đúng nhóm được chọn theo gói
        Map<Integer, RequestedServiceRequest> requested = mergeRequestedServices(request.getServices());
        Map<Integer, Service> services = loadSelectableServices(requested.keySet(),
                fullPackage ? FULL_PACKAGE_SELECTABLE_GROUPS : TRUCK_ONLY_SELECTABLE_GROUPS);

        // 5. Km từ tọa độ (bãi → điểm đi, bãi → điểm đến, điểm đi → điểm đến); ngoài vùng chỉ lưu cờ, không chặn
        RouteDistances distances = routeDistanceHelper.resolveRouteDistances(
                new GeoPoint(request.getPickup().getLat(), request.getPickup().getLng()),
                new GeoPoint(request.getDropoff().getLat(), request.getDropoff().getLng()));

        return fullPackage
                ? createFullPackage(request, currentUserId, customer, requested, services, distances)
                : createTruckOnly(request, currentUserId, customer, requested, services, distances);
    }

    /** Trọn gói: chờ khảo sát, chưa có giá; báo phần khảo sát tạo hồ sơ khảo sát. */
    private BookingDetailResponse createFullPackage(CreateBookingRequest request, Long currentUserId, Customer customer,
            Map<Integer, RequestedServiceRequest> requested, Map<Integer, Service> services, RouteDistances distances) {
        SurveyPreferenceRequest survey = request.getSurvey();

        // Khảo sát tận nơi chỉ khi điểm đi trong bán kính khảo sát (kiểm lại dù giao diện đã khóa)
        if (survey.getMethod() == SurveyMethod.ON_SITE
                && !surveyRadiusPolicy.isOnSiteAllowed(distances.depotToPickupKm())) {
            throw new AppException(ErrorCode.ERR_BOOKING_SURVEY_METHOD_NOT_ALLOWED,
                    distances.depotToPickupKm(), surveyRadiusPolicy.freeSurveyRadiusKm());
        }

        // Voucher: chỉ giữ mã (khóa dòng, kiểm lượt), số giảm tính khi lập báo giá
        Voucher voucher = holdVoucher(request, ServiceMode.FULL_PACKAGE, currentUserId);

        Booking savedBooking = saveBooking(request, customer, ServiceMode.FULL_PACKAGE,
                BookingStatus.NEW_PENDING_SURVEY, null, voucher);
        BookingRoute savedRoute = saveRoute(savedBooking, request, distances);

        // Dịch vụ khách yêu cầu (nguyện vọng, không giá); danh sách và giá chính thức ở báo giá
        List<com.example.house_moving_service.modules.booking.entity.BookingService> toSave = new ArrayList<>();
        addRequestedServices(toSave, savedBooking, requested, services);
        List<com.example.house_moving_service.modules.booking.entity.BookingService> savedServices = saveServices(toSave);

        List<BookingAuditLog> savedHistories = logCreated(savedBooking, currentUserId,
                "Khách hàng tạo đơn, khảo sát " + survey.getMethod() + voucherSuffix(voucher),
                BookingStatus.NEW_PENDING_SURVEY);

        // Báo phần khảo sát tạo hồ sơ khảo sát, chạy cùng transaction này
        eventPublisher.publishEvent(BookingCreatedEvent.builder()
                .bookingId(savedBooking.getId())
                .customerUserId(currentUserId)
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .desiredStartAt(request.getDesiredStartAt())
                .surveyMethod(survey.getMethod())
                .surveyDate(survey.getDate())
                .surveyTimeSlotId(survey.getTimeSlotId())
                .depotToPickupKm(distances.depotToPickupKm())
                .build());

        log.info("Successfully created full-package booking code: {}", savedBooking.getBookingCode());
        return toCustomerDetail(savedBooking, savedRoute, savedServices, savedHistories);
    }

    /**
     * Chỉ thuê xe: tính giá ngay (cũng là bước kiểm số giờ, xe, sức chở, vật tư), lưu đơn chờ Điều phối duyệt.
     * Giá trả kèm để khách xem, không lưu; báo giá chính thức do hệ thống lập khi Điều phối duyệt.
     */
    private BookingDetailResponse createTruckOnly(CreateBookingRequest request, Long currentUserId, Customer customer,
            Map<Integer, RequestedServiceRequest> requested, Map<Integer, Service> services, RouteDistances distances) {
        Map<Integer, Integer> vehicles = mergeVehicles(request.getVehicles());
        int workers = request.getWorkers() != null ? request.getWorkers() : 0;

        // Voucher: khóa dòng, kiểm lượt rồi trừ ngay vào giá; chưa đạt giá trị tối thiểu thì không tạo đơn
        Voucher voucher = holdVoucher(request, ServiceMode.TRUCK_ONLY, currentUserId);
        VoucherDiscountRule voucherRule = voucher == null ? null : voucherLookupService.findRule(voucher.getId())
                .orElseThrow(() -> new AppException(ErrorCode.ERR_VOUCHER_NOT_FOUND, voucher.getCode()));

        TruckOnlyOrder order = TruckOnlyOrder.builder()
                .vehicles(vehicles.entrySet().stream().map(e -> new VehicleItem(e.getKey(), e.getValue())).toList())
                .workers(workers)
                .rentalHours(request.getRentalHours())
                .floorsFrom(request.getPickup().getFloor())
                .floorsTo(request.getDropoff().getFloor())
                .materials(requested.values().stream()
                        .map(item -> new ServiceItem(item.getServiceId(), BigDecimal.valueOf(item.getQuantity()), item.getNote()))
                        .toList())
                .build();
        PricingResult price = voucherRule == null
                ? truckOnlyEstimateService.price(order, distances)
                : truckOnlyEstimateService.price(order, distances,
                        amount -> voucherLookupService.discountFor(voucherRule, amount));
        if (voucherRule != null && !voucherRule.meetsMinOrder(price.amount())) {
            throw new AppException(ErrorCode.ERR_VOUCHER_MIN_VALUE, voucherRule.minOrderValue());
        }

        Booking savedBooking = saveBooking(request, customer, ServiceMode.TRUCK_ONLY,
                BookingStatus.PENDING_REVIEW, request.getRentalHours(), voucher);
        BookingRoute savedRoute = saveRoute(savedBooking, request, distances);

        // Xe khách chọn
        List<BookingVehicle> vehiclesToSave = new ArrayList<>();
        vehicles.forEach((vehicleTypeId, quantity) -> vehiclesToSave.add(BookingVehicle.builder()
                .booking(savedBooking)
                .vehicleType(entityManager.getReference(VehicleType.class, vehicleTypeId))
                .quantity(quantity)
                .build()));
        List<BookingVehicle> savedVehicles = bookingVehicleRepository.saveAll(vehiclesToSave);

        // Dòng nhân công: số người bốc vác gồm tài xế; 0 người thì không có dòng. Sau đó các dòng vật tư mua kèm
        List<com.example.house_moving_service.modules.booking.entity.BookingService> toSave = new ArrayList<>();
        if (workers > 0) {
            Service labor = serviceLookupService.findByCode(SystemServiceCode.LABOR.name())
                    .orElseThrow(() -> new AppException(ErrorCode.ERR_PRICE_SYSTEM_SERVICE_MISSING,
                            SystemServiceCode.LABOR.name()));
            toSave.add(com.example.house_moving_service.modules.booking.entity.BookingService.builder()
                    .booking(savedBooking)
                    .service(labor)
                    .quantity(workers)
                    .build());
        }
        addRequestedServices(toSave, savedBooking, requested, services);
        List<com.example.house_moving_service.modules.booking.entity.BookingService> savedServices = saveServices(toSave);

        List<BookingAuditLog> savedHistories = logCreated(savedBooking, currentUserId,
                "Khách hàng đặt đơn thuê xe, chờ Điều phối duyệt" + voucherSuffix(voucher), BookingStatus.PENDING_REVIEW);

        // Thuê xe không khảo sát: phát event không có hình thức khảo sát để phần khảo sát bỏ qua
        eventPublisher.publishEvent(BookingCreatedEvent.builder()
                .bookingId(savedBooking.getId())
                .customerUserId(currentUserId)
                .serviceMode(ServiceMode.TRUCK_ONLY)
                .depotToPickupKm(distances.depotToPickupKm())
                .build());

        log.info("Successfully created truck-only booking code: {}", savedBooking.getBookingCode());
        BookingDetailResponse response = toCustomerDetail(savedBooking, savedRoute, savedServices, savedHistories);
        if (response != null) {
            response.setVehicles(bookingMapper.toVehicleResponses(savedVehicles));
            response.setPriceEstimate(price);
        }
        return response;
    }

    /** Khách có nhập mã: khóa dòng voucher và kiểm còn dùng được cho gói này; không nhập thì null. */
    private Voucher holdVoucher(CreateBookingRequest request, ServiceMode mode, Long currentUserId) {
        String code = request.getVoucherCode();
        if (code == null || code.isBlank()) {
            return null;
        }
        return voucherService.lockForBooking(code, mode, currentUserId);
    }

    private static String voucherSuffix(Voucher voucher) {
        return voucher == null ? "" : ", voucher " + voucher.getCode();
    }

    private Booking saveBooking(CreateBookingRequest request, Customer customer, ServiceMode mode,
            BookingStatus status, BigDecimal rentalHours, Voucher voucher) {
        Booking saved = bookingRepository.save(Booking.builder()
                .bookingCode(bookingCodeGenerator.generateUniqueBookingCode())
                .customer(customer)
                .serviceMode(mode)
                .status(status)
                .rentalHours(rentalHours)
                .desiredStartAt(request.getDesiredStartAt())
                .contactName(request.getContactName())
                .contactPhone(request.getContactPhone())
                .note(request.getNote())
                .voucherId(voucher == null ? null : voucher.getId())
                .build());
        log.debug("Saved booking header with id: {}, code: {}", saved.getId(), saved.getBookingCode());
        return saved;
    }

    private BookingRoute saveRoute(Booking booking, CreateBookingRequest request, RouteDistances distances) {
        BookingLocationRequest pickup = request.getPickup();
        BookingLocationRequest dropoff = request.getDropoff();
        return bookingRouteRepository.save(BookingRoute.builder()
                .booking(booking)
                .pickupProvince(pickup.getProvince())
                .pickupWard(pickup.getWard())
                .pickupStreet(pickup.getStreet())
                .pickupAddress(pickup.getAddress())
                .pickupLat(pickup.getLat())
                .pickupLng(pickup.getLng())
                .pickupHouseType(pickup.getHouseType())
                .pickupFloor(pickup.getFloor())
                .pickupNote(pickup.getNote())
                .dropoffProvince(dropoff.getProvince())
                .dropoffWard(dropoff.getWard())
                .dropoffStreet(dropoff.getStreet())
                .dropoffAddress(dropoff.getAddress())
                .dropoffLat(dropoff.getLat())
                .dropoffLng(dropoff.getLng())
                .dropoffHouseType(dropoff.getHouseType())
                .dropoffFloor(dropoff.getFloor())
                .dropoffNote(dropoff.getNote())
                .estimatedDistanceKm(distances.distanceKm())
                .depotToPickupKm(distances.depotToPickupKm())
                .depotToDropoffKm(distances.depotToDropoffKm())
                .outOfServiceArea(distances.outOfServiceArea())
                .build());
    }

    private static void addRequestedServices(List<com.example.house_moving_service.modules.booking.entity.BookingService> target,
            Booking booking, Map<Integer, RequestedServiceRequest> requested, Map<Integer, Service> services) {
        requested.forEach((serviceId, item) -> target.add(
                com.example.house_moving_service.modules.booking.entity.BookingService.builder()
                        .booking(booking)
                        .service(services.get(serviceId))
                        .quantity(item.getQuantity())
                        .note(item.getNote())
                        .build()));
    }

    private List<com.example.house_moving_service.modules.booking.entity.BookingService> saveServices(
            List<com.example.house_moving_service.modules.booking.entity.BookingService> toSave) {
        return toSave.isEmpty() ? Collections.emptyList() : bookingServiceRepository.saveAll(toSave);
    }

    /** Dòng nhật ký CREATE đầu tiên cho biết ai tạo đơn. */
    private List<BookingAuditLog> logCreated(Booking booking, Long actorUserId, String detail, BookingStatus status) {
        BookingAuditLog created = bookingAuditLogger.logStatusChange(booking.getId(), actorUserId,
                BookingAuditAction.CREATE, detail, null, status);
        return created != null ? List.of(created) : Collections.emptyList();
    }

    /** Gộp xe trùng loại (cộng số xe), giữ thứ tự khách chọn; mỗi loại một dòng booking_vehicles. */
    private static Map<Integer, Integer> mergeVehicles(List<BookingVehicleRequest> vehicles) {
        Map<Integer, Integer> merged = new LinkedHashMap<>();
        if (vehicles != null) {
            vehicles.forEach(v -> merged.merge(v.getVehicleTypeId(), v.getQuantity(), Integer::sum));
        }
        return merged;
    }

    @Override
    @Transactional(readOnly = true)
    public BookingDetailResponse getBookingById(Integer id, Long currentUserId) {
        log.info("Fetching booking id: {} for user: {}", id, currentUserId);

        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, id));

        // 1. Kiểm tra quyền sở hữu (chống tấn công IDOR)
        if (booking.getCustomer() == null || !booking.getCustomer().getUserId().equals(currentUserId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }

        // 2. Nạp dữ liệu các bảng con tường minh để tránh LazyInitializationException & MultipleBagFetchException
        BookingRoute route = bookingRouteRepository.findByBookingId(id).orElse(null);
        List<com.example.house_moving_service.modules.booking.entity.BookingService> services = bookingServiceRepository.findAllByBookingId(id);
        List<BookingAuditLog> histories = bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(id);

        return withVehicles(toCustomerDetail(
                booking,
                route,
                services,
                histories
        ), id);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BookingSummaryResponse> getCustomerBookings(Long currentUserId, BookingStatus status, Pageable pageable) {
        log.info("Fetching customer bookings for user: {}, status: {}, page: {}", currentUserId, status, pageable.getPageNumber());

        Page<Booking> bookingPage;
        if (status != null) {
            bookingPage = bookingRepository.findAllByCustomerUserIdAndStatus(currentUserId, status, pageable);
        } else {
            bookingPage = bookingRepository.findAllByCustomerUserId(currentUserId, pageable);
        }

        List<BookingSummaryResponse> summaryList = bookingPage.getContent().stream()
                .map(bookingMapper::toSummaryResponse)
                .toList();

        return PageResponse.<BookingSummaryResponse>builder()
                .pageNo(bookingPage.getNumber() + 1)
                .pageSize(bookingPage.getSize())
                .totalPages(bookingPage.getTotalPages())
                .totalElements(bookingPage.getTotalElements())
                .last(bookingPage.isLast())
                .items(summaryList)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BookingSummaryResponse> getCustomerBookings(Long currentUserId, Pageable pageable) {
        return getCustomerBookings(currentUserId, null, pageable);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BookingDetailResponse cancelBooking(Integer id, CancelBookingRequest request, Long currentUserId) {
        log.info("Processing cancelBooking for id: {} by user: {}", id, currentUserId);

        // 1. Khóa chuyến (nếu có) rồi khóa đơn: Điều phối duyệt / gán xe, Leader bắt đầu cùng lúc thì chờ, rồi kiểm lại
        //    trạng thái
        Optional<LocalDateTime> scheduledStart = tripScheduleGateway.lockScheduledStart(id);
        Booking booking = bookingRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, id));

        // 2. Kiểm tra quyền sở hữu (chống tấn công IDOR)
        if (booking.getCustomer() == null || !booking.getCustomer().getUserId().equals(currentUserId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }

        // 3. Khách hủy được từ lúc đặt tới trước khi xe chạy; bước sang CANCELLED phải có trong bảng chuyển trạng thái
        BookingStatus oldStatus = booking.getStatus();
        if (!CancelModePolicy.CUSTOMER_CANCELLABLE.contains(oldStatus)
                || !BookingStatusTransitions.isAllowed(oldStatus, BookingStatus.CANCELLED)) {
            throw new AppException(ErrorCode.ERR_BOOKING_INVALID_STATUS);
        }

        // 4. Loại hủy: chưa cọc → trống; đã cọc, còn đủ mốc giờ trước giờ đi → hoàn đủ; sát giờ → mất cọc
        //    Giờ đi là giờ hẹn của chuyến (Điều phối có thể đã dời); chưa xếp chuyến thì giờ khách muốn chuyển
        LocalDateTime now = LocalDateTime.now(clock);
        CancelMode cancelMode = CancelModePolicy.forCustomer(oldStatus,
                scheduledStart.orElse(booking.getDesiredStartAt()), now,
                pricingSettingsProvider.get().rescheduleLockHours());
        if (cancelMode == CancelMode.FORFEIT && Boolean.TRUE.equals(request.getHoldDeposit())) {
            cancelMode = CancelMode.HOLD;
        }

        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancelMode(cancelMode);
        booking.setCancelReason(request.getReason().trim());
        booking.setCancelledAt(now);
        Booking updatedBooking = bookingRepository.save(booking);

        // 5. Nhật ký đơn: hủy đơn, kèm loại hủy để Điều phối đọc là hiểu
        bookingAuditLogger.logStatusChange(id, currentUserId, BookingAuditAction.CANCELLED,
                "Khách hủy (" + CancelModePolicy.describe(cancelMode) + "): " + updatedBooking.getCancelReason(),
                oldStatus, BookingStatus.CANCELLED);

        // 6. Báo module khác dọn dữ liệu và phần thanh toán hoàn / giữ cọc theo loại hủy, chạy cùng transaction này
        eventPublisher.publishEvent(new BookingCancelledEvent(id, currentUserId, updatedBooking.getCancelReason(),
                cancelMode));

        // 7. Nạp đầy đủ các quan hệ để trả về BookingDetailResponse chuẩn
        BookingRoute route = bookingRouteRepository.findByBookingId(id).orElse(null);
        List<com.example.house_moving_service.modules.booking.entity.BookingService> services = bookingServiceRepository.findAllByBookingId(id);
        List<BookingAuditLog> histories = bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(id);

        log.info("Successfully cancelled booking code: {}", updatedBooking.getBookingCode());

        return withVehicles(toCustomerDetail(
                updatedBooking,
                route,
                services,
                histories
        ), id);
    }

    /** Gộp dịch vụ trùng (cộng số lượng, giữ ghi chú đầu tiên có nội dung), giữ thứ tự khách chọn. */
    private static Map<Integer, RequestedServiceRequest> mergeRequestedServices(List<RequestedServiceRequest> items) {
        Map<Integer, RequestedServiceRequest> merged = new LinkedHashMap<>();
        if (items == null) {
            return merged;
        }
        for (RequestedServiceRequest item : items) {
            merged.merge(item.getServiceId(),
                    RequestedServiceRequest.builder()
                            .serviceId(item.getServiceId()).quantity(item.getQuantity()).note(item.getNote()).build(),
                    (a, b) -> {
                        a.setQuantity(a.getQuantity() + b.getQuantity());
                        if (a.getNote() == null || a.getNote().isBlank()) {
                            a.setNote(b.getNote());
                        }
                        return a;
                    });
        }
        return merged;
    }

    /**
     * Chi tiết đơn trả cho khách: dòng thời gian chỉ gồm các dòng khách nên thấy, không nạp tài khoản người thao tác.
     */
    private BookingDetailResponse toCustomerDetail(Booking booking, BookingRoute route,
            List<com.example.house_moving_service.modules.booking.entity.BookingService> services,
            List<BookingAuditLog> auditLogs) {
        BookingDetailResponse response = bookingMapper.toDetailResponse(booking, route, services, Collections.emptyList());
        if (response != null) {
            response.setCustomerName(bookingPeopleLookup.customerAccountName(booking.getId()));
            response.setAuditLogs(bookingMapper.toCustomerTimeline(auditLogs));
        }
        return response;
    }

    /** Đơn thuê xe: gắn các xe khách chọn vào response (đơn trọn gói không có xe nên danh sách rỗng). */
    private BookingDetailResponse withVehicles(BookingDetailResponse response, Integer bookingId) {
        if (response != null) {
            response.setVehicles(bookingMapper.toVehicleResponses(
                    bookingVehicleRepository.findAllByBookingIdOrderByIdAsc(bookingId)));
        }
        return response;
    }

    /** Nạp dịch vụ theo id; không có → lỗi, ngừng hoạt động → lỗi, không thuộc nhóm khách được chọn → lỗi. */
    private Map<Integer, Service> loadSelectableServices(Set<Integer> ids, Set<ServiceTypeCode> selectableGroups) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Integer, Service> byId = serviceLookupService.findAllByIds(ids).stream()
                .collect(Collectors.toMap(Service::getId, Function.identity()));
        for (Integer id : ids) {
            Service service = byId.get(id);
            if (service == null) {
                throw new AppException(ErrorCode.ERR_SERVICE_NOT_FOUND, id);
            }
            if (!Boolean.TRUE.equals(service.getIsActive())) {
                throw new AppException(ErrorCode.ERR_SERVICE_INACTIVE, service.getName());
            }
            ServiceTypeCode group = service.getServiceType() != null ? service.getServiceType().getCode() : null;
            if (!selectableGroups.contains(group)) {
                throw new AppException(ErrorCode.ERR_BOOKING_SERVICE_NOT_ALLOWED, service.getName());
            }
        }
        return byId;
    }
}
