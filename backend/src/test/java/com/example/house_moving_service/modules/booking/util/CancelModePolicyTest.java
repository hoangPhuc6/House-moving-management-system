package com.example.house_moving_service.modules.booking.util;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.CancelCause;
import com.example.house_moving_service.modules.booking.enums.CancelMode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class CancelModePolicyTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 9, 0);

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"NEW_PENDING_SURVEY", "PENDING_REVIEW", "SURVEYED_PENDING_CONFIRM"})
    @DisplayName("Chưa cọc → không có loại hủy, dù sát giờ đi")
    void notDeposited(BookingStatus status) {
        assertThat(CancelModePolicy.forCustomer(status, NOW.plusMinutes(30), NOW, 12)).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"QUOTED_PENDING_SCHEDULE", "ASSIGNED", "IN_TRANSIT"})
    @DisplayName("Đã cọc: biên 12 giờ (đúng mốc → hoàn đủ, thiếu 1 phút → mất cọc)")
    void depositedBoundary(BookingStatus status) {
        assertThat(CancelModePolicy.forCustomer(status, NOW.plusHours(12), NOW, 12)).isEqualTo(CancelMode.REFUND_FULL);
        assertThat(CancelModePolicy.forCustomer(status, NOW.plusHours(12).minusMinutes(1), NOW, 12))
                .isEqualTo(CancelMode.FORFEIT);
    }

    @Test
    @DisplayName("Mốc giờ theo cấu hình: Admin đặt 24 giờ thì còn 20 giờ đã mất cọc; đặt 0 thì tới đúng giờ đi vẫn hoàn")
    void lockHoursFromSettings() {
        assertThat(CancelModePolicy.forCustomer(BookingStatus.ASSIGNED, NOW.plusHours(20), NOW, 24))
                .isEqualTo(CancelMode.FORFEIT);
        assertThat(CancelModePolicy.forCustomer(BookingStatus.ASSIGNED, NOW, NOW, 0)).isEqualTo(CancelMode.REFUND_FULL);
    }

    @Test
    @DisplayName("Đã quá giờ đi hoặc không có giờ đi → mất cọc")
    void pastOrMissingStart() {
        assertThat(CancelModePolicy.forCustomer(BookingStatus.ASSIGNED, NOW.minusHours(1), NOW, 12))
                .isEqualTo(CancelMode.FORFEIT);
        assertThat(CancelModePolicy.forCustomer(BookingStatus.ASSIGNED, null, NOW, 12)).isEqualTo(CancelMode.FORFEIT);
    }

    @Test
    @DisplayName("Khách hủy được từ lúc đặt tới trước khi xe chạy")
    void customerCancellableStatuses() {
        assertThat(CancelModePolicy.CUSTOMER_CANCELLABLE).containsExactlyInAnyOrder(
                BookingStatus.NEW_PENDING_SURVEY, BookingStatus.PENDING_REVIEW, BookingStatus.SURVEYED_PENDING_CONFIRM,
                BookingStatus.QUOTED_PENDING_SCHEDULE, BookingStatus.ASSIGNED);
        // Mọi trạng thái khách hủy được đều có bước sang CANCELLED trong bảng chuyển trạng thái
        CancelModePolicy.CUSTOMER_CANCELLABLE.forEach(s ->
                assertThat(BookingStatusTransitions.isAllowed(s, BookingStatus.CANCELLED)).isTrue());
    }

    @Test
    @DisplayName("Diễn giải loại hủy cho nhật ký")
    void describe() {
        assertThat(CancelModePolicy.describe(null)).isEqualTo("chưa cọc, hủy miễn phí");
        assertThat(CancelModePolicy.describe(CancelMode.REFUND_FULL)).isEqualTo("hoàn toàn bộ cọc");
        assertThat(CancelModePolicy.describe(CancelMode.FORFEIT)).isEqualTo("mất cọc (hủy sát giờ đi)");
    }

    @Test
    @DisplayName("Phía quản lý: chưa cọc → trống; yêu cầu khách như khách tự hủy; khai sai → hoàn một phần; công ty → hoàn đủ")
    void forManagement() {
        LocalDateTime soon = NOW.plusHours(2);
        assertThat(CancelModePolicy.forManagement(CancelCause.COMPANY, BookingStatus.SURVEYED_PENDING_CONFIRM, soon, NOW, 12))
                .isNull();
        assertThat(CancelModePolicy.forManagement(CancelCause.CUSTOMER_REQUEST, BookingStatus.ASSIGNED, soon, NOW, 12))
                .isEqualTo(CancelMode.FORFEIT);
        assertThat(CancelModePolicy.forManagement(CancelCause.CUSTOMER_REQUEST, BookingStatus.ASSIGNED, NOW.plusDays(2), NOW, 12))
                .isEqualTo(CancelMode.REFUND_FULL);
        assertThat(CancelModePolicy.forManagement(CancelCause.CUSTOMER_FAULT, BookingStatus.IN_TRANSIT, soon, NOW, 12))
                .isEqualTo(CancelMode.REFUND_PARTIAL);
        assertThat(CancelModePolicy.forManagement(CancelCause.COMPANY, BookingStatus.IN_TRANSIT, NOW.minusHours(1), NOW, 12))
                .isEqualTo(CancelMode.REFUND_FULL);
        // Không có nguyên nhân → như yêu cầu khách
        assertThat(CancelModePolicy.forManagement(null, BookingStatus.ASSIGNED, soon, NOW, 12)).isEqualTo(CancelMode.FORFEIT);
    }

    @Test
    @DisplayName("Điều phối, Admin hủy được tới hết khi xe đang chạy; mọi trạng thái đó có bước sang CANCELLED")
    void managementCancellableStatuses() {
        assertThat(CancelModePolicy.MANAGEMENT_CANCELLABLE).containsExactlyInAnyOrder(
                BookingStatus.NEW_PENDING_SURVEY, BookingStatus.PENDING_REVIEW, BookingStatus.SURVEYED_PENDING_CONFIRM,
                BookingStatus.QUOTED_PENDING_SCHEDULE, BookingStatus.ASSIGNED, BookingStatus.IN_TRANSIT);
        CancelModePolicy.MANAGEMENT_CANCELLABLE.forEach(s ->
                assertThat(BookingStatusTransitions.isAllowed(s, BookingStatus.CANCELLED)).isTrue());
        assertThat(CancelModePolicy.describeCause(CancelCause.CUSTOMER_FAULT)).isEqualTo("khách khai sai, không đồng ý giá mới");
    }
}
