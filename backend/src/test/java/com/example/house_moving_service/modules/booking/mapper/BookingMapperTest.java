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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BookingMapperTest {

    private BookingMapper mapper;

    private final User customerUser = User.builder().id(7L).build();
    private final User coordinator = User.builder().id(3L).build();
    private final LocalDateTime at = LocalDateTime.of(2026, 12, 1, 9, 0);

    @BeforeEach
    void setUp() {
        mapper = new BookingMapper();
    }

    private BookingAuditLog entry(int id, User actor, ActorRole role, String action, String detail,
            BookingStatus from, BookingStatus to) {
        return BookingAuditLog.builder().id(id).actorUser(actor).actorRole(role).action(action).detail(detail)
                .oldStatus(from).newStatus(to).createdAt(at.plusMinutes(id)).build();
    }

    @Test
    @DisplayName("Dòng thời gian của khách: giữ dòng đổi trạng thái, giá chốt và phân người khảo sát, bỏ dòng nội bộ; không lộ người thao tác")
    void customerTimelineFiltersAndMasks() {
        List<BookingAuditLog> entries = List.of(
                entry(1, customerUser, ActorRole.CUSTOMER, BookingAuditAction.CREATE, "Khách hàng đặt đơn thuê xe",
                        null, BookingStatus.PENDING_REVIEW),
                // Phân người khảo sát: khách được báo, nhưng ẩn ghi chú nội bộ
                entry(2, coordinator, ActorRole.COORDINATOR, "SURVEYOR_ASSIGNED", "Phân Trần Văn Hùng khảo sát",
                        null, null),
                // Dòng nội bộ không đổi trạng thái → ẩn
                entry(6, coordinator, ActorRole.COORDINATOR, "TEAM_CHANGED", "Xếp xe: 51C-123.45", null, null),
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
                BookingAuditAction.CREATE, "SURVEYOR_ASSIGNED", BookingAuditAction.REVIEW_APPROVED,
                BookingAuditAction.FINAL_AMOUNT_SET, BookingAuditAction.CANCELLED);
        assertThat(timeline).extracting(BookingAuditLogResponse::getDetail).containsExactly(
                null, null, null, "Giá chốt: 3.500.000 đ", "Điều phối hủy, công ty hủy (hoàn toàn bộ cọc): Xe hỏng");
        assertThat(timeline).extracting(BookingAuditLogResponse::getActorRole).containsExactly(
                ActorRole.CUSTOMER, ActorRole.COORDINATOR, ActorRole.COORDINATOR, ActorRole.CUSTOMER,
                ActorRole.COORDINATOR);
        assertThat(timeline).allSatisfy(line -> {
            assertThat(line.getActorUserId()).isNull();
            assertThat(line.getActorName()).isNull();
            assertThat(line.getCreatedAt()).isNotNull();
        });
        assertThat(timeline.get(2).getOldStatus()).isEqualTo(BookingStatus.PENDING_REVIEW);
        assertThat(timeline.get(2).getNewStatus()).isEqualTo(BookingStatus.SURVEYED_PENDING_CONFIRM);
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

    @Test
    @DisplayName("Nhật ký phía quản lý: giữ mọi dòng và ghi chú, gắn tên người thao tác từ bảng tên tra sẵn")
    void managementAuditLogsWithNames() {
        List<BookingAuditLogResponse> logs = mapper.toAuditLogResponses(List.of(
                entry(1, customerUser, ActorRole.CUSTOMER, BookingAuditAction.CREATE, "Đặt đơn", null,
                        BookingStatus.NEW_PENDING_SURVEY),
                entry(2, coordinator, ActorRole.COORDINATOR, "SURVEYOR_ASSIGNED", "Phân người khảo sát", null, null),
                entry(3, null, ActorRole.SYSTEM, BookingAuditAction.QUOTE_EXPIRED, "Quá hạn",
                        BookingStatus.SURVEYED_PENDING_CONFIRM, BookingStatus.EXPIRED)),
                java.util.Map.of(7L, "Nguyễn Thị Lan", 3L, "Lê Minh Châu"));

        assertThat(logs).extracting(BookingAuditLogResponse::getActorUserId).containsExactly(7L, 3L, null);
        assertThat(logs).extracting(BookingAuditLogResponse::getActorName)
                .containsExactly("Nguyễn Thị Lan", "Lê Minh Châu", null);
        assertThat(logs).extracting(BookingAuditLogResponse::getDetail)
                .containsExactly("Đặt đơn", "Phân người khảo sát", "Quá hạn");
    }

    @Test
    @DisplayName("Chi tiết đơn: chỉ lấy mã khách từ quan hệ, không đọc tên khách (service điền tên chủ tài khoản)")
    void detailDoesNotReadCustomerEntity() {
        com.example.house_moving_service.modules.identity.entity.Customer customer =
                org.mockito.Mockito.mock(com.example.house_moving_service.modules.identity.entity.Customer.class);
        org.mockito.Mockito.when(customer.getId()).thenReturn(5L);

        var detail = mapper.toDetailResponse(Booking.builder().id(1).customer(customer).contactName("Bình").build(),
                null, List.of(), List.of());

        assertThat(detail.getCustomerId()).isEqualTo(5L);
        assertThat(detail.getCustomerName()).isNull();
        assertThat(detail.getContactName()).isEqualTo("Bình");
        // Schema v4: họ tên nằm ở users, mapper không đọc qua quan hệ Customer.user
        org.mockito.Mockito.verify(customer, org.mockito.Mockito.never()).getUser();
    }
}
