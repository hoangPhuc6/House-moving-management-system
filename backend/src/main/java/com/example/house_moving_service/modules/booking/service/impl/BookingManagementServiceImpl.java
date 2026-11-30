package com.example.house_moving_service.modules.booking.service.impl;

import com.example.house_moving_service.modules.booking.dto.request.BookingManagementFilterRequest;
import com.example.house_moving_service.modules.booking.dto.request.CancelBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.ReviewBookingRequest;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingDetailResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSummaryResponse;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingRoute;
import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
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
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.util.BookingAuditAction;
import com.example.house_moving_service.modules.booking.util.BookingStatusTransitions;
import com.example.house_moving_service.modules.identity.repository.UserRepository;
import com.example.house_moving_service.modules.booking.repository.specification.BookingSpecification;
import com.example.house_moving_service.modules.booking.service.BookingManagementService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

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
    private final UserRepository userRepository;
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

        return withVehicles(bookingMapper.toDetailResponse(
                booking,
                route,
                services,
                histories
        ), bookingId);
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
    public BookingDetailResponse cancelBookingByManagement(Integer bookingId, CancelBookingRequest request, Long staffUserId) {
        log.info("Management cancelling booking id: {} by staff user: {}", bookingId, staffUserId);

        User staffUser = userRepository.findById(staffUserId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_UNAUTHORIZED));

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, bookingId));

        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new AppException(ErrorCode.ERR_BOOKING_INVALID_STATUS);
        }

        String cancelReason = (request != null && request.getReason() != null && !request.getReason().trim().isEmpty())
                ? request.getReason().trim()
                : "Quản trị viên / Điều phối viên hủy đơn";

        // Cập nhật trạng thái Booking sang CANCELLED, ghi lý do và thời điểm hủy
        // (cancel_mode do Điều phối chọn / tính theo đã cọc làm ở bước hủy đơn mới)
        BookingStatus oldStatus = booking.getStatus();
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancelReason(cancelReason);
        booking.setCancelledAt(LocalDateTime.now());
        Booking updatedBooking = bookingRepository.save(booking);

        // Ghi nhật ký đơn: hủy đơn, kèm trạng thái cũ / mới (vai trò Điều phối / Admin suy từ tài khoản)
        bookingAuditLogger.logStatusChange(bookingId, staffUserId, BookingAuditAction.CANCELLED,
                cancelReason, oldStatus, BookingStatus.CANCELLED);

        // Báo cho module khác (survey...) dọn dữ liệu liên quan, chạy cùng transaction này
        eventPublisher.publishEvent(new BookingCancelledEvent(bookingId, staffUserId, cancelReason));

        // TODO(M5): voucher nay áp trên báo giá (quotations.voucher_id); hủy đơn sau khi khách đã chấp nhận
        //  báo giá thì hoàn lượt voucher của báo giá đó ở phần báo giá

        // Nạp đầy đủ các quan hệ con để trả về BookingDetailResponse chuẩn
        BookingRoute route = bookingRouteRepository.findByBookingId(bookingId).orElse(null);
        List<com.example.house_moving_service.modules.booking.entity.BookingService> services = bookingServiceRepository.findAllByBookingId(bookingId);
        List<BookingAuditLog> histories = bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(bookingId);

        log.info("Successfully cancelled booking code: {} by management", updatedBooking.getBookingCode());

        return withVehicles(bookingMapper.toDetailResponse(
                updatedBooking,
                route,
                services,
                histories
        ), bookingId);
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
            // TODO(M6): kiểm khung giờ còn đủ xe (đúng loại, số lượng) và đủ người bằng hàm của phần xếp lịch;
            //  chưa có thì Điều phối tự xác nhận trước khi bấm duyệt
            booking.setStatus(BookingStatus.SURVEYED_PENDING_CONFIRM);
            bookingRepository.save(booking);
            bookingAuditLogger.logStatusChange(bookingId, staffUserId, BookingAuditAction.REVIEW_APPROVED,
                    reason != null ? reason : "Điều phối xác nhận còn xe và người", oldStatus,
                    BookingStatus.SURVEYED_PENDING_CONFIRM);
            // TODO(M5): gọi hàm lập báo giá hệ thống cho đơn thuê xe (created_by = null) trong transaction này,
            //  từ xe, số người, số giờ, km, vật tư đã lưu; lỗi thì thao tác duyệt rollback
        } else {
            // Từ chối: hủy đơn; chưa cọc nên không có cancel_mode
            booking.setStatus(BookingStatus.CANCELLED);
            booking.setCancelReason(reason);
            booking.setCancelledAt(LocalDateTime.now());
            bookingRepository.save(booking);
            bookingAuditLogger.logStatusChange(bookingId, staffUserId, BookingAuditAction.REVIEW_REJECTED,
                    reason, oldStatus, BookingStatus.CANCELLED);
            // Báo module khác dọn dữ liệu liên quan, chạy cùng transaction này
            eventPublisher.publishEvent(new BookingCancelledEvent(bookingId, staffUserId, reason));
        }

        BookingRoute route = bookingRouteRepository.findByBookingId(bookingId).orElse(null);
        List<com.example.house_moving_service.modules.booking.entity.BookingService> services = bookingServiceRepository.findAllByBookingId(bookingId);
        List<BookingAuditLog> histories = bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(bookingId);
        return withVehicles(bookingMapper.toDetailResponse(booking, route, services, histories), bookingId);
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

