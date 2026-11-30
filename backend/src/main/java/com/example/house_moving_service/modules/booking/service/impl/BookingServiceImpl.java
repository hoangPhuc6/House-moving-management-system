package com.example.house_moving_service.modules.booking.service.impl;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.request.BookingLocationRequest;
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
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.booking.event.BookingCreatedEvent;
import com.example.house_moving_service.modules.booking.mapper.BookingMapper;
import com.example.house_moving_service.modules.booking.repository.BookingAuditLogRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.booking.repository.BookingServiceRepository;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingService;
import com.example.house_moving_service.modules.booking.util.BookingAuditAction;
import com.example.house_moving_service.modules.booking.util.BookingCodeGenerator;
import com.example.house_moving_service.modules.catalog.entity.Service;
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
    private final BookingAuditLogRepository bookingAuditLogRepository;
    private final BookingAuditLogger bookingAuditLogger;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final ServiceLookupService serviceLookupService;
    private final RouteDistanceHelper routeDistanceHelper;
    private final SurveyRadiusPolicy surveyRadiusPolicy;
    private final BookingCodeGenerator bookingCodeGenerator;
    private final BookingMapper bookingMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    // Nhóm dịch vụ khách được chọn lúc đặt trọn gói; xe, nhân công (LABOR), phụ phí (SURCHARGE) do Điều phối chọn
    private static final Set<ServiceTypeCode> CUSTOMER_SELECTABLE_GROUPS =
            EnumSet.of(ServiceTypeCode.PACKING, ServiceTypeCode.ASSEMBLY);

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
        log.info("Starting createBooking transaction for user: {}", currentUserId);

        // 1. Gói: bước này nhận trọn gói; chỉ thuê xe làm ở bước sau
        if (request.getServiceMode() != ServiceMode.FULL_PACKAGE) {
            throw new AppException(ErrorCode.ERR_BOOKING_SERVICE_MODE_UNSUPPORTED, request.getServiceMode());
        }
        SurveyPreferenceRequest survey = request.getSurvey();
        if (survey == null) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "đơn trọn gói phải chọn hình thức khảo sát");
        }

        // 2. Giờ chuyển nhà ở tương lai; không có mốc đặt trước tối thiểu
        if (!request.getDesiredStartAt().isAfter(LocalDateTime.now(clock))) {
            throw new AppException(ErrorCode.ERR_BOOKING_START_IN_PAST);
        }

        // 3. Khách hàng
        userRepository.findById(currentUserId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_UNAUTHORIZED));
        Customer customer = customerRepository.findById(currentUserId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_CUSTOMER_NOT_FOUND));

        // 4. Dịch vụ khách chọn: gộp trùng, kiểm tồn tại / đang hoạt động / đúng nhóm khách được chọn
        Map<Integer, RequestedServiceRequest> requested = mergeRequestedServices(request.getServices());
        Map<Integer, Service> services = loadSelectableServices(requested.keySet());

        // 5. Km từ tọa độ (bãi → điểm đi, bãi → điểm đến, điểm đi → điểm đến); ngoài vùng chỉ lưu cờ, không chặn
        BookingLocationRequest pickup = request.getPickup();
        BookingLocationRequest dropoff = request.getDropoff();
        RouteDistances distances = routeDistanceHelper.resolveRouteDistances(
                new GeoPoint(pickup.getLat(), pickup.getLng()),
                new GeoPoint(dropoff.getLat(), dropoff.getLng()));

        // 6. Khảo sát tận nơi chỉ khi điểm đi trong bán kính khảo sát (kiểm lại dù giao diện đã khóa)
        if (SurveyPreferenceRequest.ON_SITE.equals(survey.getMethod())
                && !surveyRadiusPolicy.isOnSiteAllowed(distances.depotToPickupKm())) {
            throw new AppException(ErrorCode.ERR_BOOKING_SURVEY_METHOD_NOT_ALLOWED,
                    distances.depotToPickupKm(), surveyRadiusPolicy.freeSurveyRadiusKm());
        }

        // 7. Lưu đơn: chờ khảo sát, chưa có giá (báo giá lập sau khảo sát)
        Booking savedBooking = bookingRepository.save(Booking.builder()
                .bookingCode(bookingCodeGenerator.generateUniqueBookingCode())
                .customer(customer)
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .desiredStartAt(request.getDesiredStartAt())
                .contactName(request.getContactName())
                .contactPhone(request.getContactPhone())
                .note(request.getNote())
                .build());
        log.debug("Saved booking header with id: {}, code: {}", savedBooking.getId(), savedBooking.getBookingCode());

        // 8. Lộ trình
        BookingRoute savedRoute = bookingRouteRepository.save(BookingRoute.builder()
                .booking(savedBooking)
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

        // 9. Dịch vụ khách yêu cầu (nguyện vọng, không giá); danh sách và giá chính thức ở báo giá
        List<com.example.house_moving_service.modules.booking.entity.BookingService> toSave = new ArrayList<>();
        requested.forEach((serviceId, item) -> toSave.add(
                com.example.house_moving_service.modules.booking.entity.BookingService.builder()
                        .booking(savedBooking)
                        .service(services.get(serviceId))
                        .quantity(item.getQuantity())
                        .note(item.getNote())
                        .build()));
        List<com.example.house_moving_service.modules.booking.entity.BookingService> savedServices =
                toSave.isEmpty() ? Collections.emptyList() : bookingServiceRepository.saveAll(toSave);

        // 10. Nhật ký đơn: dòng CREATE đầu tiên cho biết ai tạo đơn
        BookingAuditLog created = bookingAuditLogger.logStatusChange(savedBooking.getId(), currentUserId,
                BookingAuditAction.CREATE, "Khách hàng tạo đơn, khảo sát " + survey.getMethod(),
                null, BookingStatus.NEW_PENDING_SURVEY);
        List<BookingAuditLog> savedHistories = created != null ? List.of(created) : Collections.emptyList();

        // 11. Báo phần khảo sát tạo hồ sơ khảo sát, chạy cùng transaction này
        eventPublisher.publishEvent(BookingCreatedEvent.builder()
                .bookingId(savedBooking.getId())
                .customerUserId(currentUserId)
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .surveyMethod(survey.getMethod())
                .surveyDate(survey.getDate())
                .surveyTimeSlotId(survey.getTimeSlotId())
                .depotToPickupKm(distances.depotToPickupKm())
                .build());

        log.info("Successfully created booking code: {}", savedBooking.getBookingCode());

        return bookingMapper.toDetailResponse(savedBooking, savedRoute, savedServices, savedHistories);
    }

    @Override
    @Transactional(readOnly = true)
    public BookingDetailResponse getBookingById(Integer id, Long currentUserId) {
        log.info("Fetching booking id: {} for user: {}", id, currentUserId);

        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, id));

        // 1. Kiểm tra quyền sở hữu (chống tấn công IDOR)
        if (booking.getCustomer() == null || !booking.getCustomer().getId().equals(currentUserId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }

        // 2. Nạp dữ liệu các bảng con tường minh để tránh LazyInitializationException & MultipleBagFetchException
        BookingRoute route = bookingRouteRepository.findByBookingId(id).orElse(null);
        List<com.example.house_moving_service.modules.booking.entity.BookingService> services = bookingServiceRepository.findAllByBookingId(id);
        List<BookingAuditLog> histories = bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(id);

        return bookingMapper.toDetailResponse(
                booking,
                route,
                services,
                histories
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BookingSummaryResponse> getCustomerBookings(Long currentUserId, BookingStatus status, Pageable pageable) {
        log.info("Fetching customer bookings for user: {}, status: {}, page: {}", currentUserId, status, pageable.getPageNumber());

        Page<Booking> bookingPage;
        if (status != null) {
            bookingPage = bookingRepository.findAllByCustomerIdAndStatus(currentUserId, status, pageable);
        } else {
            bookingPage = bookingRepository.findAllByCustomerId(currentUserId, pageable);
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

        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_UNAUTHORIZED));

        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, id));

        // 1. Kiểm tra quyền sở hữu (chống tấn công IDOR)
        if (booking.getCustomer() == null || !booking.getCustomer().getId().equals(currentUserId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }

        // 2. Kiểm tra trạng thái: Chỉ cho phép hủy khi đang ở NEW_PENDING_SURVEY
        if (booking.getStatus() != BookingStatus.NEW_PENDING_SURVEY) {
            throw new AppException(ErrorCode.ERR_BOOKING_INVALID_STATUS);
        }

        // 3. Cập nhật trạng thái Booking sang CANCELLED, ghi lý do và thời điểm hủy
        // (cancel_mode tính theo đã cọc / giờ đi làm ở bước hủy đơn mới; ở trạng thái này đơn chưa cọc nên để trống)
        BookingStatus oldStatus = booking.getStatus();
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancelReason(request != null ? request.getReason() : "Khách hàng hủy đơn");
        booking.setCancelledAt(LocalDateTime.now());
        Booking updatedBooking = bookingRepository.save(booking);

        // 4. Ghi nhật ký đơn: hủy đơn, kèm trạng thái cũ / mới
        bookingAuditLogger.logStatusChange(id, currentUserId, BookingAuditAction.CANCELLED,
                updatedBooking.getCancelReason(), oldStatus, BookingStatus.CANCELLED);

        // Báo cho module khác (survey...) dọn dữ liệu liên quan, chạy cùng transaction này
        eventPublisher.publishEvent(new BookingCancelledEvent(id, currentUserId, updatedBooking.getCancelReason()));

        // Đơn ở trạng thái này chưa có báo giá nên chưa dùng lượt voucher nào, không cần hoàn lượt

        // 5. Nạp đầy đủ các quan hệ để trả về BookingDetailResponse chuẩn
        BookingRoute route = bookingRouteRepository.findByBookingId(id).orElse(null);
        List<com.example.house_moving_service.modules.booking.entity.BookingService> services = bookingServiceRepository.findAllByBookingId(id);
        List<BookingAuditLog> histories = bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(id);

        log.info("Successfully cancelled booking code: {}", updatedBooking.getBookingCode());

        return bookingMapper.toDetailResponse(
                updatedBooking,
                route,
                services,
                histories
        );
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

    /** Nạp dịch vụ theo id; không có → lỗi, ngừng hoạt động → lỗi, không thuộc nhóm khách được chọn → lỗi. */
    private Map<Integer, Service> loadSelectableServices(Set<Integer> ids) {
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
            if (!CUSTOMER_SELECTABLE_GROUPS.contains(group)) {
                throw new AppException(ErrorCode.ERR_BOOKING_SERVICE_NOT_ALLOWED, service.getName());
            }
        }
        return byId;
    }
}
