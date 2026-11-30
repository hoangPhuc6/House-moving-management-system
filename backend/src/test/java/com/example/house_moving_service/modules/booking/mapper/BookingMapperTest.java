package com.example.house_moving_service.modules.booking.mapper;

import com.example.house_moving_service.modules.booking.dto.response.BookingAuditLogResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSummaryResponse;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import com.example.house_moving_service.modules.booking.enums.ActorRole;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.util.BookingAuditAction;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class BookingMapperTest {

    private UserMapper userMapper;
    private BookingMapper mapper;

    private final User customerUser = User.builder().id(7L).build();
    private final User coordinator = User.builder().id(3L).build();
    private final LocalDateTime at = LocalDateTime.of(2026, 12, 1, 9, 0);

    @BeforeEach
    void setUp() {
        userMapper = mock(UserMapper.class);
        mapper = new BookingMapper(userMapper);
    }

    private BookingAuditLog entry(int id, User actor, ActorRole role, String action, String detail,
            BookingStatus from, BookingStatus to) {
        return BookingAuditLog.builder().id(id).actorUser(actor).actorRole(role).action(action).detail(detail)
                .oldStatus(from).newStatus(to).createdAt(at.plusMinutes(id)).build();
    }

    @Test
    @DisplayName("Dòng thời gian của khách: giữ dòng đổi trạng thái và dòng giá chốt, bỏ dòng nội bộ; không lộ người thao tác")
    void customerTimelineFiltersAndMasks() {
        List<BookingAuditLog> entries = List.of(
                entry(1, customerUser, ActorRole.CUSTOMER, BookingAuditAction.CREATE, "Khách hàng đặt đơn thuê xe",
                        null, BookingStatus.PENDING_REVIEW),
                // Dòng nội bộ không đổi trạng thái → ẩn
                entry(2, coordinator, ActorRole.COORDINATOR, "SURVEYOR_ASSIGNED", "Phân Trần Văn Hùng khảo sát",
                        null, null),
                // Duyệt: hiện dòng nhưng ẩn ghi chú nội bộ của Điều phối
                entry(3, coordinator, ActorRole.COORDINATOR, BookingAuditAction.REVIEW_APPROVED, "Xe 5 tấn số 2 rảnh",
                        BookingStatus.PENDING_REVIEW, BookingStatus.SURVEYED_PENDING_CONFIRM),
                // Giá chốt: không đổi trạng thái nhưng khách cần thấy, giữ ghi chú
                entry(4, customerUser, ActorRole.CUSTOMER, BookingAuditAction.FINAL_AMOUNT_SET, "Giá chốt: 3.500.000 đ",
                        null, null),
                // Hủy: giữ lý do
                entry(5, coordinator, ActorRole.COORDINATOR, BookingAuditAction.CANCELLED,
                        "Điều phối hủy, công ty hủy (hoàn toàn bộ cọc): Xe hỏng",
                        BookingStatus.SURVEYED_PENDING_CONFIRM, BookingStatus.CANCELLED));

        List<BookingAuditLogResponse> timeline = mapper.toCustomerTimeline(entries);

        assertThat(timeline).extracting(BookingAuditLogResponse::getAction).containsExactly(
                BookingAuditAction.CREATE, BookingAuditAction.REVIEW_APPROVED, BookingAuditAction.FINAL_AMOUNT_SET,
                BookingAuditAction.CANCELLED);
        assertThat(timeline).extracting(BookingAuditLogResponse::getDetail).containsExactly(
                null, null, "Giá chốt: 3.500.000 đ", "Điều phối hủy, công ty hủy (hoàn toàn bộ cọc): Xe hỏng");
        assertThat(timeline).extracting(BookingAuditLogResponse::getActorRole).containsExactly(
                ActorRole.CUSTOMER, ActorRole.COORDINATOR, ActorRole.CUSTOMER, ActorRole.COORDINATOR);
        assertThat(timeline).allSatisfy(line -> {
            assertThat(line.getActorUserId()).isNull();
            assertThat(line.getActorName()).isNull();
            assertThat(line.getCreatedAt()).isNotNull();
        });
        assertThat(timeline.get(1).getOldStatus()).isEqualTo(BookingStatus.PENDING_REVIEW);
        assertThat(timeline.get(1).getNewStatus()).isEqualTo(BookingStatus.SURVEYED_PENDING_CONFIRM);
        // Không nạp tài khoản người thao tác
        verify(userMapper, never()).getFullName(any());
    }

    @Test
    @DisplayName("Dòng hết hạn và từ chối giữ lý do; dòng đổi trạng thái chung (STATUS_CHANGED) ẩn ghi chú")
    void customerTimelineDetailRules() {
        List<BookingAuditLogResponse> timeline = mapper.toCustomerTimeline(List.of(
                entry(1, null, ActorRole.SYSTEM, BookingAuditAction.QUOTE_EXPIRED, "Báo giá quá 24h",
                        BookingStatus.SURVEYED_PENDING_CONFIRM, BookingStatus.EXPIRED),
                entry(2, coordinator, ActorRole.COORDINATOR, BookingAuditAction.REVIEW_REJECTED, "Hết xe 5 tấn",
                        BookingStatus.PENDING_REVIEW, BookingStatus.CANCELLED),
                entry(3, coordinator, ActorRole.COORDINATOR, BookingAuditAction.STATUS_CHANGED, "Lập lịch chuyến #12, xe 51C",
                        BookingStatus.QUOTED_PENDING_SCHEDULE, BookingStatus.ASSIGNED)));

        assertThat(timeline).extracting(BookingAuditLogResponse::getDetail)
                .containsExactly("Báo giá quá 24h", "Hết xe 5 tấn", null);
    }

    @Test
    @DisplayName("Không có nhật ký → danh sách rỗng")
    void customerTimelineNull() {
        assertThat(mapper.toCustomerTimeline(null)).isEmpty();
    }

    @Test
    @DisplayName("Danh sách đơn có số giờ thuê của đơn thuê xe")
    void summaryHasRentalHours() {
        BookingSummaryResponse summary = mapper.toSummaryResponse(Booking.builder().id(1).bookingCode("BK-2026-0001")
                .serviceMode(ServiceMode.TRUCK_ONLY).status(BookingStatus.PENDING_REVIEW)
                .rentalHours(new BigDecimal("4.0")).build());

        assertThat(summary.getRentalHours()).isEqualByComparingTo("4");
        assertThat(summary.getServiceMode()).isEqualTo(ServiceMode.TRUCK_ONLY);
    }
}
