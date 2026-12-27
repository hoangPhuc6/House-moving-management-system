package com.example.house_moving_service.modules.booking.service.impl;

import com.example.house_moving_service.modules.booking.dto.request.BookingManagementFilterRequest;
import com.example.house_moving_service.modules.booking.dto.request.ManagementCancelBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.ReviewBookingRequest;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingDetailResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSummaryResponse;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingRoute;
import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.CancelMode;
import com.example.house_moving_service.modules.booking.enums.ReviewDecision;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.mapper.BookingMapper;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.booking.repository.BookingServiceRepository;
import com.example.house_moving_service.modules.booking.repository.BookingVehicleRepository;
import com.example.house_moving_service.modules.booking.repository.BookingAuditLogRepository;
import com.example.house_moving_service.modules.booking.service.TripCapacityGateway;
import com.example.house_moving_service.modules.booking.service.TripScheduleGateway;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingPeopleLookup;
import com.example.house_moving_service.modules.booking.util.BookingAuditAction;
import com.example.house_moving_service.modules.booking.util.BookingStatusTransitions;
import com.example.house_moving_service.modules.booking.util.CancelModePolicy;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import com.example.house_moving_service.modules.booking.repository.specification.BookingSpecification;
import com.example.house_moving_service.modules.booking.service.BookingManagementService;
import com.example.house_moving_service.modules.booking.enums.CancelCause;
import com.example.house_moving_service.modules.survey.dto.response.SurveySnapshot;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.service.SurveyLookupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.house_moving_service.modules.booking.event.TruckOnlyBookingApprovedEvent;
import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.TruckOnlyOrder;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.SystemServiceCode;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class BookingManagementServiceImpl implements BookingManagementService {

    private final BookingRepository bookingRepository;
    private final BookingRouteRepository bookingRouteRepository;
    private final BookingServiceRepository bookingServiceRepository;
    private final BookingVehicleRepository bookingVehicleRepository;
    private final BookingAuditLogRepository bookingAuditLogRepository;
    private final BookingAuditLogger bookingAuditLogger;
    private final BookingPeopleLookup bookingPeopleLookup;
    private final PricingSettingsProvider pricingSettingsProvider;
    private final SurveyLookupService surveyLookupService;
    private final TripScheduleGateway tripScheduleGateway;
    private final TripCapacityGateway tripCapacityGateway;
    private final Clock clock;
    private final BookingMapper bookingMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional(readOnly = true)
    public BookingDetailResponse getBookingDetailByManagement(Integer bookingId) {
        log.info("Management fetching booking detail for id: {}", bookingId);

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, bookingId));

        BookingRoute route = bookingRouteRepository.findByBookingId(bookingId).orElse(null);
        List<com.example.house_moving_service.modules.booking.entity.BookingService> services = bookingServiceRepository.findAllByBookingId(bookingId);
        List<BookingAuditLog> histories = bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(bookingId);

        return toManagementDetail(booking, route, services, histories);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BookingSummaryResponse> searchAllBookings(BookingManagementFilterRequest filter, Pageable pageable) {
        log.info("Management searching bookings with page: {}, size: {}", pageable.getPageNumber(), pageable.getPageSize());

        Specification<Booking> spec = BookingSpecification.filterBookings(filter);
        Page<Booking> bookingPage = bookingRepository.findAll(spec, pageable);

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
    @Transactional(rollbackFor = Exception.class)
    public BookingDetailResponse cancelBookingByManagement(Integer bookingId, ManagementCancelBookingRequest request,
            Long staffUserId) {
        log.info("Management cancelling booking id: {} by staff user: {}, cause: {}", bookingId, staffUserId,
                request.getCause());

        // Khóa chuyến (nếu có) rồi khóa đơn: khách hủy / người khác thao tác cùng lúc thì chờ, rồi kiểm lại trạng thái
        Optional<LocalDateTime> scheduledStart = tripScheduleGateway.lockScheduledStart(bookingId);
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, bookingId));

        // Điều phối / Admin hủy được tới hết khi xe đang chạy; đã giao xong hoặc đã kết thúc thì không
        BookingStatus oldStatus = booking.getStatus();
        if (!CancelModePolicy.MANAGEMENT_CANCELLABLE.contains(oldStatus)
                || !BookingStatusTransitions.isAllowed(oldStatus, BookingStatus.CANCELLED)) {
            throw new AppException(ErrorCode.ERR_BOOKING_INVALID_STATUS);
        }
        if (request.getCause() == CancelCause.CUSTOMER_FAULT) {
            ensureCustomerFaultAllowed(bookingId);
        }

        // Loại hủy suy từ nguyên nhân và việc đã cọc (Điều phối không chọn thẳng loại hủy)
        // Giờ đi là giờ hẹn của chuyến (có thể đã dời); chưa xếp chuyến thì giờ khách muốn chuyển
        LocalDateTime now = LocalDateTime.now(clock);
        CancelMode cancelMode = CancelModePolicy.forManagement(request.getCause(), oldStatus,
                scheduledStart.orElse(booking.getDesiredStartAt()), now, pricingSettingsProvider.get().rescheduleLockHours());
        String cancelReason = request.getReason().trim();

        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancelMode(cancelMode);
        booking.setCancelReason(cancelReason);
        booking.setCancelledAt(now);
        Booking updatedBooking = bookingRepository.save(booking);

        // Nhật ký: nguyên nhân + loại hủy (vai trò Điều phối / Admin suy từ tài khoản)
        bookingAuditLogger.logStatusChange(bookingId, staffUserId, BookingAuditAction.CANCELLED,
                "Điều phối hủy, " + CancelModePolicy.describeCause(request.getCause()) + " ("
                        + CancelModePolicy.describe(cancelMode) + "): " + cancelReason,
                oldStatus, BookingStatus.CANCELLED);

        // Báo module khác dọn dữ liệu và phần thanh toán hoàn / giữ cọc theo loại hủy, chạy cùng transaction này
        eventPublisher.publishEvent(new BookingCancelledEvent(bookingId, staffUserId, cancelReason, cancelMode));

        // Nạp đầy đủ các quan hệ con để trả về BookingDetailResponse chuẩn
        BookingRoute route = bookingRouteRepository.findByBookingId(bookingId).orElse(null);
        List<com.example.house_moving_service.modules.booking.entity.BookingService> services = bookingServiceRepository.findAllByBookingId(bookingId);
        List<BookingAuditLog> histories = bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(bookingId);

        log.info("Successfully cancelled booking code: {} by management", updatedBooking.getBookingCode());

        return toManagementDetail(updatedBooking, route, services, histories);
    }

    /**
     * Khách khai sai chỉ áp dụng khi khách tự khai (khảo sát qua ảnh / gọi video). Khảo sát tại nhà đo sai thì công ty
     * chịu; đơn thuê xe hoặc chưa có khảo sát đã chốt thì không có căn cứ nói khách khai sai.
     */
    private void ensureCustomerFaultAllowed(Integer bookingId) {
        SurveyMethod method = surveyLookupService.findLatestSubmittedSurvey(bookingId)
                .map(SurveySnapshot::surveyMethod)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_CUSTOMER_FAULT_NOT_ALLOWED,
                        "đơn không có khảo sát đã chốt"));
        if (method == SurveyMethod.ON_SITE) {
            log.warn("Reject CUSTOMER_FAULT cancel of booking id: {}, survey was ON_SITE", bookingId);
            throw new AppException(ErrorCode.ERR_BOOKING_CUSTOMER_FAULT_NOT_ALLOWED,
                    "khảo sát tại nhà đo sai thì công ty chịu; giữ giá cũ hoặc hủy với nguyên nhân COMPANY");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BookingDetailResponse reviewTruckOnlyBooking(Integer bookingId, ReviewBookingRequest request, Long staffUserId) {
        log.info("Management review ({}) truck-only booking id: {} by staff user: {}",
                request.getDecision(), bookingId, staffUserId);
        String reason = request.getReason() != null && !request.getReason().isBlank() ? request.getReason().trim() : null;
        if (request.getDecision() == ReviewDecision.REJECT && reason == null) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "phải ghi lý do từ chối để khách biết");
        }

        // Khóa dòng đơn: khách hủy hoặc người khác duyệt cùng lúc thì chờ, rồi kiểm lại trạng thái
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, bookingId));
        BookingStatus target = request.getDecision() == ReviewDecision.APPROVE
                ? BookingStatus.SURVEYED_PENDING_CONFIRM : BookingStatus.CANCELLED;
        if (booking.getServiceMode() != ServiceMode.TRUCK_ONLY || booking.getStatus() != BookingStatus.PENDING_REVIEW
                || !BookingStatusTransitions.isAllowed(booking.getStatus(), target)) {
            throw new AppException(ErrorCode.ERR_BOOKING_INVALID_STATUS);
        }
        BookingStatus oldStatus = booking.getStatus();

        if (request.getDecision() == ReviewDecision.APPROVE) {
            TruckOnlyBookingApprovedEvent approved = toTruckOnlyApprovedEvent(booking, staffUserId);
            ensureCapacity(booking, approved.order());
            booking.setStatus(BookingStatus.SURVEYED_PENDING_CONFIRM);
            bookingRepository.save(booking);
            bookingAuditLogger.logStatusChange(bookingId, staffUserId, BookingAuditAction.REVIEW_APPROVED,
                    reason != null ? reason : "Điều phối xác nhận còn xe và người", oldStatus,
                    BookingStatus.SURVEYED_PENDING_CONFIRM);
            // Phần báo giá lập báo giá hệ thống (created_by = null) từ dữ liệu đã lưu, chạy cùng transaction này:
            // lỗi tính giá thì thao tác duyệt rollback
            eventPublisher.publishEvent(approved);
        } else {
            // Từ chối: hủy đơn; chưa cọc nên không có cancel_mode
            booking.setStatus(BookingStatus.CANCELLED);
            booking.setCancelReason(reason);
            booking.setCancelledAt(LocalDateTime.now(clock));
            bookingRepository.save(booking);
            bookingAuditLogger.logStatusChange(bookingId, staffUserId, BookingAuditAction.REVIEW_REJECTED,
                    reason, oldStatus, BookingStatus.CANCELLED);
            // Báo module khác dọn dữ liệu liên quan, chạy cùng transaction này
            eventPublisher.publishEvent(new BookingCancelledEvent(bookingId, staffUserId, reason));
        }

        BookingRoute route = bookingRouteRepository.findByBookingId(bookingId).orElse(null);
        List<com.example.house_moving_service.modules.booking.entity.BookingService> services = bookingServiceRepository.findAllByBookingId(bookingId);
        List<BookingAuditLog> histories = bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(bookingId);
        return toManagementDetail(booking, route, services, histories);
    }

    /** Duyệt là hứa với khách còn xe và người: khung giờ khách thuê thiếu thì không duyệt được. */
    private void ensureCapacity(Booking booking, TruckOnlyOrder order) {
        LocalDateTime start = booking.getDesiredStartAt();
        LocalDateTime end = start.plusMinutes(order.rentalHours().multiply(BigDecimal.valueOf(60)).longValue());
        Map<Integer, Integer> vehicles = order.vehicles().stream()
                .collect(Collectors.toMap(VehicleItem::vehicleTypeId, VehicleItem::quantity, Integer::sum, LinkedHashMap::new));
        List<String> shortages = tripCapacityGateway.findShortages(start, end, vehicles,
                order.workers() != null ? order.workers() : 0, booking.getId());
        if (!shortages.isEmpty()) {
            throw new AppException(ErrorCode.ERR_BOOKING_CAPACITY_SHORTAGE, String.join("; ", shortages));
        }
    }

    /**
     * Dữ liệu đơn thuê xe như lúc khách đặt (cùng cách dựng với BookingServiceImpl.createTruckOnly) để báo giá hệ thống
     * khớp giá khách đã xem: xe (booking_vehicles), số người (dòng LABOR), vật tư mua kèm (các dòng còn lại của
     * booking_services), giờ thuê, lầu và km (booking_routes).
     */
    private TruckOnlyBookingApprovedEvent toTruckOnlyApprovedEvent(Booking booking, Long staffUserId) {
        Integer bookingId = booking.getId();
        BookingRoute route = bookingRouteRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PRICE_INVALID_INPUT, "đơn chưa có lộ trình"));

        int workers = 0;
        List<ServiceItem> materials = new ArrayList<>();
        for (com.example.house_moving_service.modules.booking.entity.BookingService line
                : bookingServiceRepository.findAllByBookingId(bookingId)) {
            if (SystemServiceCode.LABOR.name().equals(line.getService().getCode())) {
                workers += line.getQuantity() != null ? line.getQuantity() : 0;
            } else {
                materials.add(new ServiceItem(line.getService().getId(),
                        BigDecimal.valueOf(line.getQuantity() != null ? line.getQuantity() : 0), line.getNote()));
            }
        }

        TruckOnlyOrder order = TruckOnlyOrder.builder()
                .vehicles(bookingVehicleRepository.findAllByBookingIdOrderByIdAsc(bookingId).stream()
                        .map(v -> new VehicleItem(v.getVehicleType().getId(), v.getQuantity()))
                        .toList())
                .workers(workers)
                .rentalHours(booking.getRentalHours())
                .floorsFrom(route.getPickupFloor())
                .floorsTo(route.getDropoffFloor())
                .materials(materials)
                .build();
        RouteDistances distances = RouteDistances.builder()
                .distanceKm(route.getEstimatedDistanceKm())
                .depotToPickupKm(route.getDepotToPickupKm())
                .depotToDropoffKm(route.getDepotToDropoffKm())
                .outOfServiceArea(route.isOutOfServiceArea())
                .build();
        return new TruckOnlyBookingApprovedEvent(bookingId, staffUserId, order, distances);
    }

    /**
     * Chi tiết đơn cho phía quản lý: toàn bộ nhật ký kèm tên người thao tác, tên chủ tài khoản, xe của đơn thuê xe.
     * Tên đọc bằng SQL (BookingPeopleLookup), không nạp entity tài khoản.
     */
    private BookingDetailResponse toManagementDetail(Booking booking, BookingRoute route,
            List<com.example.house_moving_service.modules.booking.entity.BookingService> services,
            List<BookingAuditLog> auditLogs) {
        BookingDetailResponse response = bookingMapper.toDetailResponse(booking, route, services, List.of());
        if (response != null) {
            response.setCustomerName(bookingPeopleLookup.customerAccountName(booking.getId()));
            response.setAuditLogs(bookingMapper.toAuditLogResponses(auditLogs,
                    bookingPeopleLookup.actorNames(auditLogs)));
        }
        return withVehicles(response, booking.getId());
    }

    /** Đơn thuê xe: gắn các xe khách chọn vào response (Điều phối cần xem khi duyệt). */
    private BookingDetailResponse withVehicles(BookingDetailResponse response, Integer bookingId) {
        if (response != null) {
            response.setVehicles(bookingMapper.toVehicleResponses(
                    bookingVehicleRepository.findAllByBookingIdOrderByIdAsc(bookingId)));
        }
        return response;
    }
}

