package com.example.house_moving_service.modules.booking.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.RouteAccessInfo;
import com.example.house_moving_service.modules.booking.dto.response.BookingItemSnapshot;
import com.example.house_moving_service.modules.booking.dto.response.BookingRouteResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingItem;
import com.example.house_moving_service.modules.booking.entity.BookingRoute;
import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.mapper.BookingMapper;
import com.example.house_moving_service.modules.booking.repository.BookingItemRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.booking.repository.BookingAuditLogRepository;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingPeopleLookup;
import com.example.house_moving_service.modules.booking.util.BookingAuditAction;
import com.example.house_moving_service.modules.booking.util.BookingStatusTransitions;
import com.example.house_moving_service.modules.pricing.engine.NoteFormat;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.booking.util.RouteAccessNoteCodec;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.EnumSet;
import java.util.Set;


@Service
@Slf4j
@RequiredArgsConstructor
public class BookingWorkflowServiceImpl implements BookingWorkflowService {

    private final BookingRepository bookingRepository;
    private final BookingRouteRepository bookingRouteRepository;
    private final BookingItemRepository bookingItemRepository;
    private final BookingAuditLogRepository bookingAuditLogRepository;
    private final BookingAuditLogger bookingAuditLogger;
    private final BookingMapper bookingMapper;
    private final BookingPeopleLookup bookingPeopleLookup;

    // Đơn đã có báo giá và chưa kết thúc: báo giá đầu, bản sửa tại điểm đi, bản quyết toán đều chốt lại giá được
    private static final Set<BookingStatus> QUOTE_ACCEPTABLE_STATUSES = EnumSet.of(
            BookingStatus.SURVEYED_PENDING_CONFIRM,
            BookingStatus.QUOTED_PENDING_SCHEDULE,
            BookingStatus.ASSIGNED,
            BookingStatus.IN_TRANSIT,
            BookingStatus.PENDING_PAYMENT_OR_CLAIM);

    @Override
    public Booking getReference(Integer bookingId) {
        ensureExists(bookingId);
        return bookingRepository.getReferenceById(bookingId);
    }

    @Override
    @Transactional(readOnly = true)
    public BookingSnapshot getSnapshot(Integer bookingId) {
        return toSnapshot(findBooking(bookingId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BookingSnapshot lockForUpdate(Integer bookingId) {
        return toSnapshot(findBookingForUpdate(bookingId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @Deprecated(forRemoval = true)
    public BigDecimal addToTotalAmount(Integer bookingId, BigDecimal amount) {
        Booking booking = findBookingForUpdate(bookingId);
        log.warn("addToTotalAmount is no longer applied (no total_amount column): booking id {} amount {} ignored, "
                + "final amount stays {}", bookingId, amount, booking.getFinalAmount());
        return booking.getFinalAmount();
    }

    // Chủ đơn đọc bằng SQL: entity Customer (phần tài khoản) còn theo schema cũ, và khóa của nó không phải users.id
    private BookingSnapshot toSnapshot(Booking booking) {
        Optional<BookingRepository.CustomerAccountView> account = bookingRepository.findCustomerAccount(booking.getId());
        Long customerUserId = account.map(BookingRepository.CustomerAccountView::getUserId).orElse(null);
        String customerName = account.map(BookingRepository.CustomerAccountView::getFullName).orElse(null);

        return BookingSnapshot.builder()
                .id(booking.getId())
                .bookingCode(booking.getBookingCode())
                .status(booking.getStatus())
                .customerUserId(customerUserId)
                .customerName(customerName)
                .contactName(booking.getContactName())
                .contactPhone(booking.getContactPhone())
                .desiredStartAt(booking.getDesiredStartAt())
                .note(booking.getNote())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    @Deprecated
    public List<BookingItemSnapshot> getItems(Integer bookingId) {
        ensureExists(bookingId);
        // Bảng booking_items không còn trong schema mới: không đọc DB, đơn nào cũng không có đồ đạc khai lúc đặt
        return List.of();
    }

    @Override
    @Deprecated
    public BookingItem getItemReference(Integer bookingItemId) {
        return bookingItemRepository.getReferenceById(bookingItemId);
    }

    @Override
    @Transactional(readOnly = true)
    public BookingRouteResponse getRoute(Integer bookingId) {
        return bookingMapper.toRouteResponse(findRoute(bookingId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateRouteAccess(Integer bookingId, RouteAccessInfo pickup, RouteAccessInfo dropoff) {
        BookingRoute route = findRoute(bookingId);

        if (pickup != null) {
            route.setPickupNote(RouteAccessNoteCodec.format(pickup));
            route.setPickupFloor(pickup.floorNumber());
        }
        if (dropoff != null) {
            route.setDropoffNote(RouteAccessNoteCodec.format(dropoff));
            route.setDropoffFloor(dropoff.floorNumber());
        }
        bookingRouteRepository.save(route);

        log.info("Updated route access for booking id: {}", bookingId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @Deprecated
    public void changeStatus(Integer bookingId, Set<BookingStatus> allowedFrom, BookingStatus to, Long actorUserId, String note) {
        // allowedFrom null trước đây nghĩa là không cho bước nào; giữ nguyên ý đó
        doChangeStatus(bookingId, allowedFrom != null ? allowedFrom : Set.of(), to, actorUserId,
                BookingAuditAction.STATUS_CHANGED, note);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transitionStatus(Integer bookingId, BookingStatus to, Long actorUserId, String action, String note) {
        doChangeStatus(bookingId, null, to, actorUserId,
                action != null && !action.isBlank() ? action : BookingAuditAction.STATUS_CHANGED, note);
    }

    /**
     * Khóa dòng đơn, kiểm bước chuyển theo {@link BookingStatusTransitions} (và allowedFrom của người gọi nếu có,
     * để chỗ nào đang chặt hơn bảng vẫn giữ nguyên), đổi trạng thái, ghi nhật ký.
     */
    private void doChangeStatus(Integer bookingId, Set<BookingStatus> allowedFrom, BookingStatus to, Long actorUserId,
            String action, String note) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, bookingId));

        BookingStatus oldStatus = booking.getStatus();
        if (oldStatus == to) {
            return;
        }
        if (!BookingStatusTransitions.isAllowed(oldStatus, to)
                || (allowedFrom != null && !allowedFrom.contains(oldStatus))) {
            log.warn("Rejected booking id: {} status change {} -> {} by user: {}", bookingId, oldStatus, to, actorUserId);
            throw new AppException(ErrorCode.ERR_BOOKING_INVALID_STATUS);
        }

        booking.setStatus(to);
        Booking updatedBooking = bookingRepository.save(booking);
        bookingAuditLogger.logStatusChange(updatedBooking.getId(), actorUserId, action, note, oldStatus, to);

        log.info("Booking id: {} changed status {} -> {} by user: {}", bookingId, oldStatus, to, actorUserId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean expire(Integer bookingId, String reason) {
        Booking booking = findBookingForUpdate(bookingId);
        BookingStatus oldStatus = booking.getStatus();
        // Khách vừa cọc / đã hủy trước lúc job tới: bỏ qua (đơn đã cọc không bao giờ hết hạn)
        if (oldStatus != BookingStatus.SURVEYED_PENDING_CONFIRM
                || !BookingStatusTransitions.isAllowed(oldStatus, BookingStatus.EXPIRED)) {
            log.info("Skip expiring booking id: {} in status {}", bookingId, oldStatus);
            return false;
        }

        booking.setStatus(BookingStatus.EXPIRED);
        bookingRepository.save(booking);
        // Không có người thao tác: logger ghi actor_role = SYSTEM
        bookingAuditLogger.logStatusChange(bookingId, null, BookingAuditAction.QUOTE_EXPIRED,
                reason != null && !reason.isBlank() ? reason.trim() : "Báo giá quá hạn, khách chưa cọc",
                oldStatus, BookingStatus.EXPIRED);
        log.info("Booking id: {} expired", bookingId);
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recordAcceptedQuote(Integer bookingId, BigDecimal finalAmount, Long actorUserId) {
        if (finalAmount == null || finalAmount.signum() < 0) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "giá chốt phải có và không được âm");
        }
        Booking booking = findBookingForUpdate(bookingId);
        if (!QUOTE_ACCEPTABLE_STATUSES.contains(booking.getStatus())) {
            throw new AppException(ErrorCode.ERR_BOOKING_INVALID_STATUS);
        }

        BigDecimal previous = booking.getFinalAmount();
        booking.setFinalAmount(finalAmount);
        bookingRepository.save(booking);
        bookingAuditLogger.log(bookingId, actorUserId, BookingAuditAction.FINAL_AMOUNT_SET,
                "Giá chốt: " + NoteFormat.money(finalAmount) + " đ"
                        + (previous != null ? " (trước đó " + NoteFormat.money(previous) + " đ)" : ""));
        log.info("Booking id: {} final amount {} -> {}", bookingId, previous, finalAmount);
    }

    private Booking findBookingForUpdate(Integer bookingId) {
        return bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, bookingId));
    }

    private Booking findBooking(Integer bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, bookingId));
    }

    private void ensureExists(Integer bookingId) {
        if (!bookingRepository.existsById(bookingId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, bookingId);
        }
    }

    private BookingRoute findRoute(Integer bookingId) {
        return bookingRouteRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, bookingId));
    }
}
