package com.example.house_moving_service.modules.booking.util;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.EnumSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BookingStatusTransitionsTest {

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
            // Trọn gói: khảo sát xong gửi báo giá; thuê xe: Điều phối duyệt
            "NEW_PENDING_SURVEY, SURVEYED_PENDING_CONFIRM",
            "PENDING_REVIEW, SURVEYED_PENDING_CONFIRM",
            // Chờ cọc: cọc / hết hạn / khảo sát lại
            "SURVEYED_PENDING_CONFIRM, QUOTED_PENDING_SCHEDULE",
            "SURVEYED_PENDING_CONFIRM, EXPIRED",
            "SURVEYED_PENDING_CONFIRM, NEW_PENDING_SURVEY",
            // Xếp lịch, hủy chuyến, chạy, giao xong, hoàn tất
            "QUOTED_PENDING_SCHEDULE, ASSIGNED",
            "ASSIGNED, QUOTED_PENDING_SCHEDULE",
            "ASSIGNED, IN_TRANSIT",
            "IN_TRANSIT, PENDING_PAYMENT_OR_CLAIM",
            "PENDING_PAYMENT_OR_CLAIM, COMPLETED",
            // Hủy được từ mọi trạng thái chưa kết thúc tới hết IN_TRANSIT
            "NEW_PENDING_SURVEY, CANCELLED",
            "PENDING_REVIEW, CANCELLED",
            "SURVEYED_PENDING_CONFIRM, CANCELLED",
            "QUOTED_PENDING_SCHEDULE, CANCELLED",
            "ASSIGNED, CANCELLED",
            "IN_TRANSIT, CANCELLED"
    })
    @DisplayName("Các bước hợp lệ trong bảng")
    void allowed(BookingStatus from, BookingStatus to) {
        assertThat(BookingStatusTransitions.isAllowed(from, to)).isTrue();
    }

    @ParameterizedTest(name = "{0} → {1} bị từ chối")
    @CsvSource({
            // Chưa gán xe, người thì không được chạy
            "QUOTED_PENDING_SCHEDULE, IN_TRANSIT",
            // Nhảy cóc
            "NEW_PENDING_SURVEY, IN_TRANSIT",
            "NEW_PENDING_SURVEY, QUOTED_PENDING_SCHEDULE",
            "PENDING_REVIEW, ASSIGNED",
            "SURVEYED_PENDING_CONFIRM, ASSIGNED",
            // Đi lùi
            "IN_TRANSIT, ASSIGNED",
            "QUOTED_PENDING_SCHEDULE, SURVEYED_PENDING_CONFIRM",
            // Đơn thuê xe không quay về khảo sát; trọn gói không vào hàng chờ duyệt thuê xe
            "PENDING_REVIEW, NEW_PENDING_SURVEY",
            "NEW_PENDING_SURVEY, PENDING_REVIEW",
            // Đã giao xong, chờ quyết toán thì không hủy
            "PENDING_PAYMENT_OR_CLAIM, CANCELLED",
            // Trạng thái kết thúc không đi đâu nữa
            "CANCELLED, ASSIGNED",
            "CANCELLED, NEW_PENDING_SURVEY",
            "EXPIRED, SURVEYED_PENDING_CONFIRM",
            "COMPLETED, CANCELLED"
    })
    @DisplayName("Các bước sai bị từ chối")
    void rejected(BookingStatus from, BookingStatus to) {
        assertThat(BookingStatusTransitions.isAllowed(from, to)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(BookingStatus.class)
    @DisplayName("Đứng yên (from = to) không phải là một bước; mọi trạng thái đều có trong bảng")
    void sameStatusIsNotAStepAndEveryStatusListed(BookingStatus status) {
        assertThat(BookingStatusTransitions.isAllowed(status, status)).isFalse();
        assertThat(BookingStatusTransitions.nextStatuses(status)).isNotNull();
    }

    @Test
    @DisplayName("Trạng thái kết thúc: COMPLETED, CANCELLED, EXPIRED")
    void terminalStatuses() {
        Set<BookingStatus> terminal = EnumSet.noneOf(BookingStatus.class);
        for (BookingStatus s : BookingStatus.values()) {
            if (BookingStatusTransitions.isTerminal(s)) {
                terminal.add(s);
            }
        }
        assertThat(terminal).containsExactlyInAnyOrder(BookingStatus.COMPLETED, BookingStatus.CANCELLED, BookingStatus.EXPIRED);
    }

    @Test
    @DisplayName("Không nhận null; danh sách bước tiếp theo không sửa được từ bên ngoài")
    void nullsAndImmutability() {
        assertThat(BookingStatusTransitions.isAllowed(null, BookingStatus.CANCELLED)).isFalse();
        assertThat(BookingStatusTransitions.isAllowed(BookingStatus.IN_TRANSIT, null)).isFalse();
        assertThat(BookingStatusTransitions.nextStatuses(null)).isEmpty();
        assertThatThrownBy(() -> BookingStatusTransitions.nextStatuses(BookingStatus.ASSIGNED).add(BookingStatus.COMPLETED))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
