package com.example.house_moving_service.modules.booking.service;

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
import com.example.house_moving_service.modules.booking.util.BookingAuditAction;
import com.example.house_moving_service.modules.booking.service.impl.BookingWorkflowServiceImpl;
import com.example.house_moving_service.modules.booking.service.BookingPeopleLookup;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.mapper.UserMapper;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingWorkflowServiceTest {

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private BookingRouteRepository bookingRouteRepository;
    @Mock
    private BookingItemRepository bookingItemRepository;
    @Mock
    private BookingAuditLogRepository bookingAuditLogRepository;

    @Mock
    private BookingAuditLogger bookingAuditLogger;
    @Mock
    private UserLookupService userLookupService;
    @Mock
    private BookingPeopleLookup bookingPeopleLookup;

    private BookingWorkflowServiceImpl bookingWorkflowService;

    private Booking booking;

    @BeforeEach
    void setUp() {
        // BookingMapper thật để kiểm tra luôn phần tách chuỗi pickupAccess / dropoffAccess
        BookingMapper bookingMapper = new BookingMapper();
        bookingWorkflowService = new BookingWorkflowServiceImpl(
                bookingRepository,
                bookingRouteRepository,
                bookingItemRepository,
                bookingAuditLogRepository,
                bookingAuditLogger,
                bookingMapper,
                bookingPeopleLookup);

        Customer customer = Customer.builder().id(7L).fullName("Võ Minh Khách").build();
        booking = Booking.builder()
                .id(100)
                .bookingCode("BKG001")
                .customer(customer)
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .contactName("Anh Khách")
                .contactPhone("0901234567")
                .desiredStartAt(LocalDateTime.of(2026, 11, 5, 8, 0))
                .note("Gọi trước 30 phút")
                .build();
    }

    @Test
    @DisplayName("getSnapshot: Should map booking fields")
    void testGetSnapshot_Success() {
        when(bookingRepository.findById(100)).thenReturn(Optional.of(booking));
        when(bookingRepository.findCustomerAccount(100)).thenReturn(Optional.of(customerAccount(7L, "Võ Minh Khách")));

        BookingSnapshot snapshot = bookingWorkflowService.getSnapshot(100);

        assertThat(snapshot).isEqualTo(BookingSnapshot.builder()
                .id(100)
                .bookingCode("BKG001")
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .customerUserId(7L)
                .customerName("Võ Minh Khách")
                .contactName("Anh Khách")
                .contactPhone("0901234567")
                .desiredStartAt(LocalDateTime.of(2026, 11, 5, 8, 0))
                .note("Gọi trước 30 phút")
                .build());
    }

    private static BookingRepository.CustomerAccountView customerAccount(Long userId, String fullName) {
        return new BookingRepository.CustomerAccountView() {
            @Override
            public Long getUserId() {
                return userId;
            }

            @Override
            public String getFullName() {
                return fullName;
            }
        };
    }

    @Test
    @DisplayName("getSnapshot: chủ đơn lấy theo users.id, không theo khóa của entity Customer")
    void testGetSnapshot_CustomerFromAccountQuery() {
        // Entity Customer mang id khác (customers.id); snapshot phải dùng users.id đọc bằng SQL
        booking.setCustomer(Customer.builder().id(55L).build());
        when(bookingRepository.findById(100)).thenReturn(Optional.of(booking));
        when(bookingRepository.findCustomerAccount(100)).thenReturn(Optional.of(customerAccount(7L, "Võ Minh Khách")));

        BookingSnapshot snapshot = bookingWorkflowService.getSnapshot(100);

        assertThat(snapshot.customerUserId()).isEqualTo(7L);
        assertThat(snapshot.customerName()).isEqualTo("Võ Minh Khách");
    }

    @Test
    @DisplayName("getSnapshot: Should throw ERR_BOOKING_NOT_FOUND when booking does not exist")
    void testGetSnapshot_NotFound() {
        when(bookingRepository.findById(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingWorkflowService.getSnapshot(999))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_NOT_FOUND);
    }

    @Test
    @DisplayName("getReference: Should throw ERR_BOOKING_NOT_FOUND when booking does not exist")
    void testGetReference_NotFound() {
        when(bookingRepository.existsById(999)).thenReturn(false);

        assertThatThrownBy(() -> bookingWorkflowService.getReference(999))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_NOT_FOUND);
        verify(bookingRepository, never()).getReferenceById(any());
    }

    @Test
    @DisplayName("getItems: bảng booking_items đã bỏ nên trả rỗng, không đọc DB")
    void testGetItems_ReturnsEmptyWithoutQuery() {
        when(bookingRepository.existsById(100)).thenReturn(true);

        List<BookingItemSnapshot> items = bookingWorkflowService.getItems(100);

        assertThat(items).isEmpty();
        verify(bookingItemRepository, never()).findAllByBookingId(any());
    }

    @Test
    @DisplayName("getRoute: Should return route with access info parsed from note strings")
    void testGetRoute_ParsesAccessInfo() {
        BookingRoute route = BookingRoute.builder()
                .id(5).booking(booking)
                .pickupAddress("12 Lê Lợi")
                .pickupNote("Tầng: 3, Thang máy: Không, Cự ly hẻm: 15m (Phải vác thang bộ từ lầu 3 xuống)")
                .dropoffAddress("34 Nguyễn Huệ")
                .dropoffNote("Tầng: 12, Thang máy: Có, Cự ly hẻm: 0m")
                .build();
        when(bookingRouteRepository.findByBookingId(100)).thenReturn(Optional.of(route));

        BookingRouteResponse response = bookingWorkflowService.getRoute(100);

        assertThat(response.getPickupAccess())
                .isEqualTo(new RouteAccessInfo(3, false, 15, "Phải vác thang bộ từ lầu 3 xuống"));
        assertThat(response.getDropoffAccess()).isEqualTo(new RouteAccessInfo(12, true, 0, null));
        // Giữ chuỗi gốc cho FE cũ
        assertThat(response.getPickupNote()).startsWith("Tầng: 3");
    }

    @Test
    @DisplayName("updateRouteAccess: Should rewrite note strings and keep the side passed as null")
    void testUpdateRouteAccess_Success() {
        BookingRoute route = BookingRoute.builder()
                .id(5).booking(booking)
                .pickupNote("Tầng: 0, Thang máy: Không, Cự ly hẻm: 0m")
                .dropoffNote("Tầng: 2, Thang máy: Có, Cự ly hẻm: 0m")
                .build();
        when(bookingRouteRepository.findByBookingId(100)).thenReturn(Optional.of(route));

        bookingWorkflowService.updateRouteAccess(100, new RouteAccessInfo(4, false, 20, "Hẻm xe máy"), null);

        assertThat(route.getPickupNote()).isEqualTo("Tầng: 4, Thang máy: Không, Cự ly hẻm: 20m (Hẻm xe máy)");
        assertThat(route.getDropoffNote()).isEqualTo("Tầng: 2, Thang máy: Có, Cự ly hẻm: 0m");
        verify(bookingRouteRepository).save(route);
    }

    @Test
    @DisplayName("updateRouteAccess: Should throw ERR_BOOKING_NOT_FOUND when route does not exist")
    void testUpdateRouteAccess_NotFound() {
        when(bookingRouteRepository.findByBookingId(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingWorkflowService.updateRouteAccess(999, RouteAccessInfo.EMPTY, null))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_NOT_FOUND);
    }

    @Test
    @DisplayName("changeStatus: Should change status with row lock and record history")
    void testChangeStatus_Success() {
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        bookingWorkflowService.changeStatus(100, Set.of(BookingStatus.NEW_PENDING_SURVEY), BookingStatus.SURVEYED_PENDING_CONFIRM, 3L, "Gửi báo giá");

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.SURVEYED_PENDING_CONFIRM);
        // Ghi nhật ký đơn: mã chung STATUS_CHANGED, kèm trạng thái cũ / mới, vai trò do logger suy từ tài khoản
        verify(bookingAuditLogger).logStatusChange(100, 3L, BookingAuditAction.STATUS_CHANGED, "Gửi báo giá",
                BookingStatus.NEW_PENDING_SURVEY, BookingStatus.SURVEYED_PENDING_CONFIRM);
    }

    @Test
    @DisplayName("changeStatus: Should throw ERR_BOOKING_INVALID_STATUS when current status is not allowed")
    void testChangeStatus_InvalidFromStatus() {
        booking.setStatus(BookingStatus.CANCELLED);
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingWorkflowService.changeStatus(
                100, Set.of(BookingStatus.NEW_PENDING_SURVEY), BookingStatus.NEW_PENDING_SURVEY, 3L, null))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
        verify(bookingRepository, never()).save(any());
        verify(bookingAuditLogger, never()).logStatusChange(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("changeStatus: Should do nothing when booking is already in the target status")
    void testChangeStatus_AlreadyInTargetStatus() {
        booking.setStatus(BookingStatus.NEW_PENDING_SURVEY);
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));

        bookingWorkflowService.changeStatus(100, Set.of(BookingStatus.NEW_PENDING_SURVEY), BookingStatus.NEW_PENDING_SURVEY, 3L, null);

        verify(bookingRepository, never()).save(any());
        verify(bookingAuditLogger, never()).logStatusChange(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("changeStatus: Should throw ERR_BOOKING_NOT_FOUND when booking does not exist")
    void testChangeStatus_NotFound() {
        when(bookingRepository.findByIdForUpdate(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingWorkflowService.changeStatus(
                999, Set.of(BookingStatus.NEW_PENDING_SURVEY), BookingStatus.NEW_PENDING_SURVEY, 3L, null))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_NOT_FOUND);
    }

    // ==================== Bảng chuyển trạng thái ====================

    @Test
    @DisplayName("transitionStatus: bước có trong bảng → đổi trạng thái, ghi nhật ký với mã của module gọi")
    void testTransitionStatus_WithOwnAction() {
        booking.setStatus(BookingStatus.SURVEYED_PENDING_CONFIRM);
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        bookingWorkflowService.transitionStatus(100, BookingStatus.QUOTED_PENDING_SCHEDULE, 1L, "DEPOSIT_CONFIRMED",
                "Admin xác nhận đã nhận cọc");

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.QUOTED_PENDING_SCHEDULE);
        verify(bookingAuditLogger).logStatusChange(100, 1L, "DEPOSIT_CONFIRMED", "Admin xác nhận đã nhận cọc",
                BookingStatus.SURVEYED_PENDING_CONFIRM, BookingStatus.QUOTED_PENDING_SCHEDULE);
    }

    @Test
    @DisplayName("transitionStatus: mã nhật ký trống → dùng mã chung STATUS_CHANGED")
    void testTransitionStatus_BlankActionFallsBack() {
        booking.setStatus(BookingStatus.QUOTED_PENDING_SCHEDULE);
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        bookingWorkflowService.transitionStatus(100, BookingStatus.ASSIGNED, 2L, " ", "Gán xe");

        verify(bookingAuditLogger).logStatusChange(100, 2L, BookingAuditAction.STATUS_CHANGED, "Gán xe",
                BookingStatus.QUOTED_PENDING_SCHEDULE, BookingStatus.ASSIGNED);
    }

    @Test
    @DisplayName("transitionStatus: bước không có trong bảng (đơn đã hủy → gán xe) → ERR_BOOKING_INVALID_STATUS, không đổi gì")
    void testTransitionStatus_StepNotInTable() {
        booking.setStatus(BookingStatus.CANCELLED);
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingWorkflowService.transitionStatus(100, BookingStatus.ASSIGNED, 2L, null, null))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("changeStatus cũ: người gọi khai cho phép nhưng bảng không có bước (chưa gán xe mà chạy) → vẫn từ chối")
    void testChangeStatus_TableOverridesLooseAllowedFrom() {
        booking.setStatus(BookingStatus.QUOTED_PENDING_SCHEDULE);
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingWorkflowService.changeStatus(100,
                Set.of(BookingStatus.ASSIGNED, BookingStatus.QUOTED_PENDING_SCHEDULE), BookingStatus.IN_TRANSIT, 5L, "Bắt đầu"))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
        verify(bookingRepository, never()).save(any());
    }

    // ==================== Hết hạn và giá đã chốt (hàm cho phần báo giá) ====================

    @Test
    @DisplayName("expire: đơn chờ cọc → EXPIRED, nhật ký QUOTE_EXPIRED không có người thao tác (hệ thống), trả true")
    void testExpire_PendingDeposit() {
        booking.setStatus(BookingStatus.SURVEYED_PENDING_CONFIRM);
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));

        boolean expired = bookingWorkflowService.expire(100, "  Báo giá v2 quá 24h  ");

        assertThat(expired).isTrue();
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.EXPIRED);
        verify(bookingRepository).save(booking);
        verify(bookingAuditLogger).logStatusChange(100, null, BookingAuditAction.QUOTE_EXPIRED, "Báo giá v2 quá 24h",
                BookingStatus.SURVEYED_PENDING_CONFIRM, BookingStatus.EXPIRED);
    }

    @Test
    @DisplayName("expire: không ghi lý do → câu mặc định")
    void testExpire_DefaultReason() {
        booking.setStatus(BookingStatus.SURVEYED_PENDING_CONFIRM);
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));

        bookingWorkflowService.expire(100, null);

        verify(bookingAuditLogger).logStatusChange(100, null, BookingAuditAction.QUOTE_EXPIRED,
                "Báo giá quá hạn, khách chưa cọc", BookingStatus.SURVEYED_PENDING_CONFIRM, BookingStatus.EXPIRED);
    }

    @org.junit.jupiter.params.ParameterizedTest(name = "{0} → bỏ qua")
    @org.junit.jupiter.params.provider.EnumSource(value = BookingStatus.class, names = {"QUOTED_PENDING_SCHEDULE", "ASSIGNED",
            "IN_TRANSIT", "CANCELLED", "EXPIRED", "COMPLETED", "NEW_PENDING_SURVEY", "PENDING_REVIEW"})
    @DisplayName("expire: đơn đã cọc / đã hủy / đã hết hạn / chưa có báo giá → bỏ qua, trả false, không ghi gì, không báo lỗi")
    void testExpire_SkipsOtherStatuses(BookingStatus status) {
        booking.setStatus(status);
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));

        assertThat(bookingWorkflowService.expire(100, "Quá hạn")).isFalse();
        assertThat(booking.getStatus()).isEqualTo(status);
        verify(bookingRepository, never()).save(any());
        verify(bookingAuditLogger, never()).logStatusChange(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("expire: đơn không tồn tại → ERR_BOOKING_NOT_FOUND")
    void testExpire_NotFound() {
        when(bookingRepository.findByIdForUpdate(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingWorkflowService.expire(999, null))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_NOT_FOUND);
    }

    @Test
    @DisplayName("recordAcceptedQuote: lần đầu ghi giá chốt, trạng thái không đổi, nhật ký FINAL_AMOUNT_SET")
    void testRecordAcceptedQuote_First() {
        booking.setStatus(BookingStatus.SURVEYED_PENDING_CONFIRM);
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));

        bookingWorkflowService.recordAcceptedQuote(100, new BigDecimal("3500000.00"), 7L);

        assertThat(booking.getFinalAmount()).isEqualByComparingTo("3500000");
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.SURVEYED_PENDING_CONFIRM);
        verify(bookingRepository).save(booking);
        verify(bookingAuditLogger).log(100, 7L, BookingAuditAction.FINAL_AMOUNT_SET, "Giá chốt: 3.500.000 đ");
    }

    @Test
    @DisplayName("recordAcceptedQuote: bản sửa khi xe đang chạy → ghi giá mới kèm giá trước đó")
    void testRecordAcceptedQuote_Revised() {
        booking.setStatus(BookingStatus.IN_TRANSIT);
        booking.setFinalAmount(new BigDecimal("3200000"));
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));

        bookingWorkflowService.recordAcceptedQuote(100, new BigDecimal("3500000"), 8L);

        assertThat(booking.getFinalAmount()).isEqualByComparingTo("3500000");
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.IN_TRANSIT);
        verify(bookingAuditLogger).log(100, 8L, BookingAuditAction.FINAL_AMOUNT_SET,
                "Giá chốt: 3.500.000 đ (trước đó 3.200.000 đ)");
    }

    @org.junit.jupiter.params.ParameterizedTest(name = "{0} → lỗi")
    @org.junit.jupiter.params.provider.EnumSource(value = BookingStatus.class, names = {"NEW_PENDING_SURVEY", "PENDING_REVIEW",
            "COMPLETED", "CANCELLED", "EXPIRED"})
    @DisplayName("recordAcceptedQuote: đơn chưa có báo giá hoặc đã kết thúc → ERR_BOOKING_INVALID_STATUS, không ghi gì")
    void testRecordAcceptedQuote_InvalidStatus(BookingStatus status) {
        booking.setStatus(status);
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingWorkflowService.recordAcceptedQuote(100, new BigDecimal("100000"), 7L))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
        assertThat(booking.getFinalAmount()).isNull();
        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("recordAcceptedQuote: số tiền trống hoặc âm → ERR_INVALID_INPUT, không đọc đơn; 0 đồng vẫn hợp lệ")
    void testRecordAcceptedQuote_InvalidAmount() {
        for (BigDecimal amount : new BigDecimal[]{null, new BigDecimal("-1")}) {
            assertThatThrownBy(() -> bookingWorkflowService.recordAcceptedQuote(100, amount, 7L))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_INVALID_INPUT);
        }
        verify(bookingRepository, never()).findByIdForUpdate(any());

        booking.setStatus(BookingStatus.SURVEYED_PENDING_CONFIRM);
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));
        bookingWorkflowService.recordAcceptedQuote(100, BigDecimal.ZERO, 7L);
        assertThat(booking.getFinalAmount()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("changeStatus cũ: bước có trong bảng nhưng người gọi khai chặt hơn → giữ chặt (từ chối)")
    void testChangeStatus_StricterAllowedFromKept() {
        booking.setStatus(BookingStatus.SURVEYED_PENDING_CONFIRM);
        when(bookingRepository.findByIdForUpdate(100)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingWorkflowService.changeStatus(100,
                Set.of(BookingStatus.NEW_PENDING_SURVEY), BookingStatus.CANCELLED, 5L, null))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
    }
}
