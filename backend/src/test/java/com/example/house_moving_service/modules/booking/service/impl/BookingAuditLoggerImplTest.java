package com.example.house_moving_service.modules.booking.service.impl;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import com.example.house_moving_service.modules.booking.enums.ActorRole;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.repository.BookingAuditLogRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.util.BookingAuditAction;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingAuditLoggerImplTest {

    @Mock
    private BookingAuditLogRepository bookingAuditLogRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private UserLookupService userLookupService;

    @InjectMocks
    private BookingAuditLoggerImpl logger;

    @Test
    @DisplayName("Không có người thao tác → SYSTEM, không đọc vai trò trong DB")
    void systemWhenNoActor() {
        assertThat(logger.resolveActorRole(null)).isEqualTo(ActorRole.SYSTEM);
        verify(bookingAuditLogRepository, never()).findRoleCodesByUserId(any());
    }

    @ParameterizedTest(name = "vai trò {0} → {1}")
    @CsvSource({
            "CUSTOMER, CUSTOMER",
            "STAFF, STAFF",
            "COORDINATOR, COORDINATOR",
            "ADMIN, ADMIN",
            // Tên vai trò cũ của phần tài khoản
            "DISPATCHER, COORDINATOR",
            "MOVER, STAFF",
            // Nhiều vai trò: ưu tiên ADMIN > COORDINATOR > STAFF > CUSTOMER
            "STAFF|ADMIN, ADMIN",
            "CUSTOMER|COORDINATOR, COORDINATOR",
            "CUSTOMER|STAFF, STAFF"
    })
    @DisplayName("Suy vai trò từ mã vai trò của tài khoản")
    void resolveFromRoleCodes(String codes, ActorRole expected) {
        when(bookingAuditLogRepository.findRoleCodesByUserId(5L)).thenReturn(Arrays.asList(codes.split("\\|")));
        assertThat(logger.resolveActorRole(5L)).isEqualTo(expected);
    }

    @Test
    @DisplayName("Tài khoản không có vai trò nào → CUSTOMER")
    void noRoleFallsBackToCustomer() {
        when(bookingAuditLogRepository.findRoleCodesByUserId(9L)).thenReturn(List.of());
        assertThat(logger.resolveActorRole(9L)).isEqualTo(ActorRole.CUSTOMER);
    }

    @Test
    @DisplayName("logStatusChange lưu đủ đơn, người thao tác, vai trò, mã, mô tả, trạng thái cũ / mới")
    void logStatusChangeSavesEntry() {
        Booking booking = Booking.builder().id(100).build();
        User actor = User.builder().id(3L).build();
        when(bookingRepository.getReferenceById(100)).thenReturn(booking);
        when(userLookupService.getUserReference(3L)).thenReturn(actor);
        when(bookingAuditLogRepository.findRoleCodesByUserId(3L)).thenReturn(List.of("COORDINATOR"));
        when(bookingAuditLogRepository.save(any(BookingAuditLog.class))).thenAnswer(inv -> inv.getArgument(0));

        logger.logStatusChange(100, 3L, BookingAuditAction.CANCELLED, "Hết xe khung giờ này",
                BookingStatus.PENDING_REVIEW, BookingStatus.CANCELLED);

        ArgumentCaptor<BookingAuditLog> captor = ArgumentCaptor.forClass(BookingAuditLog.class);
        verify(bookingAuditLogRepository).save(captor.capture());
        BookingAuditLog entry = captor.getValue();
        assertThat(entry.getBooking()).isSameAs(booking);
        assertThat(entry.getActorUser()).isSameAs(actor);
        assertThat(entry.getActorRole()).isEqualTo(ActorRole.COORDINATOR);
        assertThat(entry.getAction()).isEqualTo("CANCELLED");
        assertThat(entry.getDetail()).isEqualTo("Hết xe khung giờ này");
        assertThat(entry.getOldStatus()).isEqualTo(BookingStatus.PENDING_REVIEW);
        assertThat(entry.getNewStatus()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    @DisplayName("log (không đổi trạng thái) do hệ thống làm: không người thao tác, vai trò SYSTEM, không trạng thái")
    void logWithoutActor() {
        when(bookingRepository.getReferenceById(100)).thenReturn(Booking.builder().id(100).build());
        when(bookingAuditLogRepository.save(any(BookingAuditLog.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingAuditLog entry = logger.log(100, null, BookingAuditAction.QUOTE_EXPIRED, "Báo giá quá 24h");

        assertThat(entry.getActorUser()).isNull();
        assertThat(entry.getActorRole()).isEqualTo(ActorRole.SYSTEM);
        assertThat(entry.getOldStatus()).isNull();
        assertThat(entry.getNewStatus()).isNull();
        verify(userLookupService, never()).getUserReference(any());
    }
}
