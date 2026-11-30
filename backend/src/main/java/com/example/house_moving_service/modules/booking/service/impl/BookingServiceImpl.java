package com.example.house_moving_service.modules.booking.service.impl;

import com.example.house_moving_service.common.enums.PropertyType;
import com.example.house_moving_service.modules.booking.dto.request.CancelBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.CreateBookingRequest;
import com.example.house_moving_service.modules.booking.dto.RouteAccessInfo;
import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.booking.util.RouteAccessNoteCodec;
import com.example.house_moving_service.modules.pricing.dto.request.LocationDto;
import com.example.house_moving_service.modules.pricing.dto.request.PricingCalculationRequest;
import com.example.house_moving_service.modules.pricing.dto.request.ServiceItemDto;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingDetailResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSummaryResponse;
import com.example.house_moving_service.modules.pricing.dto.response.PricingCalculationResponse;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingRoute;
import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.HouseType;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.mapper.BookingMapper;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.booking.repository.BookingServiceRepository;
import com.example.house_moving_service.modules.booking.repository.BookingAuditLogRepository;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.util.BookingAuditAction;
import com.example.house_moving_service.modules.identity.repository.CustomerRepository;
import com.example.house_moving_service.modules.catalog.service.ServiceLookupService;
import com.example.house_moving_service.modules.identity.repository.UserRepository;
import com.example.house_moving_service.modules.booking.service.BookingService;
import com.example.house_moving_service.modules.pricing.service.PricingService;
import com.example.house_moving_service.modules.booking.util.BookingCodeGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    private final PricingService pricingService;
    private final BookingCodeGenerator bookingCodeGenerator;
    private final BookingMapper bookingMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BookingDetailResponse createBooking(CreateBookingRequest request, Long currentUserId) {
        log.info("Starting createBooking transaction for user: {}", currentUserId);

        // 1. Xác thực danh tính người dùng và khách hàng
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_UNAUTHORIZED));

        Customer customer = customerRepository.findById(currentUserId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_CUSTOMER_NOT_FOUND));

        // 2. Gọi PricingService để tính giá tham khảo (báo giá chính thức lập sau khảo sát, ở module Quotation)
        PricingCalculationRequest pricingRequest = PricingCalculationRequest.builder()
                .schedule(request.getSchedule())
                .route(request.getRoute())
                .serviceItems(request.getServiceItems())
                .build();

        PricingCalculationResponse pricingResponse = pricingService.calculatePrice(pricingRequest, currentUserId);

        // TODO: bỏ engine giá cũ khi đổi sang luồng đặt đơn mới; hiện chỉ còn dùng để lấy km.
        //  Đơn trọn gói không có giá trước khảo sát nên giá tính ra không lưu vào đơn (bảng không còn total_amount).
        BigDecimal calculatedDistanceKm = pricingResponse.getCalculatedDistanceKm();

        // 3. Khởi tạo & Lưu bảng chính: bookings
        String bookingCode = bookingCodeGenerator.generateUniqueBookingCode();

        Booking booking = Booking.builder()
                .bookingCode(bookingCode)
                .customer(customer)
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .note(request.getNote())
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .desiredStartAt(request.getSchedule().getDesiredStartAt())
                .contactName(request.getContactName())
                .contactPhone(request.getContactPhone())
                .build();

        Booking savedBooking = bookingRepository.save(booking);
        log.debug("Saved booking header with id: {}, code: {}", savedBooking.getId(), savedBooking.getBookingCode());

        // 4. Lưu booking_routes
        var pickup = request.getRoute().getPickup();
        var dropoff = request.getRoute().getDropoff();

        String pickupNote = pickup != null ? RouteAccessNoteCodec.format(toRouteAccessInfo(pickup)) : null;
        String dropoffNote = dropoff != null ? RouteAccessNoteCodec.format(toRouteAccessInfo(dropoff)) : null;

        // TODO: request cũ không có tỉnh / phường / đường; đổi sang request đặt đơn mới (địa chỉ tách cấp, loại nhà, tầng)
        //  và tính km từ bãi khi làm luồng đặt đơn mới. Tạm chuyển loại nhà cũ sang HouseType, lấy tầng từ floorNumber.
        BookingRoute route = BookingRoute.builder()
                .booking(savedBooking)
                .pickupAddress(pickup != null ? pickup.getAddress() : null)
                .pickupLat(pickup != null ? pickup.getLat() : null)
                .pickupLng(pickup != null ? pickup.getLng() : null)
                .pickupHouseType(pickup != null ? toHouseType(pickup.getPropertyType()) : null)
                .pickupFloor(pickup != null ? floorOf(pickup) : 0)
                .pickupNote(pickupNote)
                .dropoffAddress(dropoff != null ? dropoff.getAddress() : null)
                .dropoffLat(dropoff != null ? dropoff.getLat() : null)
                .dropoffLng(dropoff != null ? dropoff.getLng() : null)
                .dropoffHouseType(dropoff != null ? toHouseType(dropoff.getPropertyType()) : null)
                .dropoffFloor(dropoff != null ? floorOf(dropoff) : 0)
                .dropoffNote(dropoffNote)
                .estimatedDistanceKm(calculatedDistanceKm)
                .build();

        BookingRoute savedRoute = bookingRouteRepository.save(route);

        // Đồ đạc không còn lưu theo đơn (schema mới bỏ booking_items): khách kể đồ khi khảo sát,
        // nhân viên ghi vào survey_items. Trường items của request cũ bị bỏ qua.

        // 5. Lưu booking_services = dịch vụ khách chọn lúc đặt, không có giá (giá nằm ở báo giá).
        // Mỗi dịch vụ một dòng: khách chọn trùng thì gộp số lượng
        Map<Integer, Integer> requestedQuantities = new LinkedHashMap<>();
        if (request.getServiceItems() != null) {
            for (ServiceItemDto item : request.getServiceItems()) {
                if (item.getServiceId() == null) {
                    continue;
                }
                int quantity = item.getQuantity() != null ? item.getQuantity() : 1;
                requestedQuantities.merge(item.getServiceId(), quantity, Integer::sum);
            }
        }
        List<com.example.house_moving_service.modules.booking.entity.BookingService> bookingServicesToSave = new ArrayList<>();
        requestedQuantities.forEach((serviceId, quantity) -> bookingServicesToSave.add(
                com.example.house_moving_service.modules.booking.entity.BookingService.builder()
                        .booking(savedBooking)
                        .service(serviceLookupService.getReference(serviceId))
                        .quantity(quantity)
                        .build()));
        List<com.example.house_moving_service.modules.booking.entity.BookingService> savedServices = bookingServiceRepository.saveAll(bookingServicesToSave);

        // Voucher không gắn lúc đặt đơn (schema mới bỏ booking_vouchers): voucher áp trên báo giá
        // (quotations.voucher_id). Trường voucherCode của request cũ bị bỏ qua.

        // 6. Ghi nhật ký đơn (booking_audit_logs): dòng CREATE đầu tiên cho biết ai tạo đơn
        BookingAuditLog created = bookingAuditLogger.logStatusChange(savedBooking.getId(), currentUserId,
                BookingAuditAction.CREATE, "Khách hàng tạo đơn", null, BookingStatus.NEW_PENDING_SURVEY);
        List<BookingAuditLog> savedHistories = created != null ? List.of(created) : Collections.emptyList();

        log.info("Successfully created booking code: {} with route, services and audit log", savedBooking.getBookingCode());

        return bookingMapper.toDetailResponse(
                savedBooking,
                savedRoute,
                savedServices,
                savedHistories
        );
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

    /**
     * Tạm chuyển loại nhà của request cũ sang loại nhà của schema mới, bỏ khi đổi request đặt đơn.
     * HOUSE, OFFICE, OTHER → GROUND_FLOOR; APARTMENT → APARTMENT; ALLEY → DEEP_ALLEY; không khai → GROUND_FLOOR.
     */
    private static HouseType toHouseType(PropertyType propertyType) {
        if (propertyType == null) {
            return HouseType.GROUND_FLOOR;
        }
        return switch (propertyType) {
            case APARTMENT -> HouseType.APARTMENT;
            case ALLEY -> HouseType.DEEP_ALLEY;
            case HOUSE, OFFICE, OTHER -> HouseType.GROUND_FLOOR;
        };
    }

    private static int floorOf(LocationDto location) {
        return location.getFloorNumber() != null ? location.getFloorNumber() : 0;
    }

    private RouteAccessInfo toRouteAccessInfo(LocationDto location) {
        return new RouteAccessInfo(
                location.getFloorNumber() != null ? location.getFloorNumber() : 0,
                Boolean.TRUE.equals(location.getHasElevator()),
                location.getWalkingDistanceMeters() != null ? location.getWalkingDistanceMeters() : 0,
                null);
    }
}
