package com.example.house_moving_service.modules.booking.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.booking.dto.request.BookingManagementFilterRequest;
import com.example.house_moving_service.modules.booking.dto.response.BookingAuditLogResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingDetailResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSummaryResponse;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.util.BookingAuditAction;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Phía quản lý xem đơn trên PostgreSQL thật: lọc theo gói / giờ đi, tên chủ tài khoản và tên người thao tác đọc từ
 * users.full_name (không qua entity tài khoản). Tài khoản mẫu trong V2__seed.sql: lan.nguyen (khách, "Nguyễn Thị Lan"),
 * chau.lm (Điều phối, "Lê Minh Châu").
 */
@SpringBootTest
@Transactional
class BookingManagementQueryIntegrationTest {

    private static final LocalDateTime DAY = LocalDateTime.of(2030, 1, 10, 8, 0);

    @Autowired
    private BookingManagementService bookingManagementService;
    @Autowired
    private BookingAuditLogger bookingAuditLogger;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private Integer fullPackage;
    private Integer truckPending;
    private Integer truckCancelled;

    private Long userId(String email) {
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
    }

    private Integer insertBooking(String code, ServiceMode mode, BookingStatus status, LocalDateTime startAt,
            String contactName) {
        Integer customerId = jdbc.queryForObject("""
                SELECT c.id FROM customers c JOIN users u ON u.id = c.user_id WHERE u.email = 'lan.nguyen@gmail.com'""",
                Integer.class);
        return jdbc.queryForObject("""
                INSERT INTO bookings (booking_code, customer_id, service_mode, status, desired_start_at, contact_name,
                                      contact_phone, rental_hours, created_at)
                VALUES (?, ?, ?, ?, ?, ?, '0909000111', ?, now())
                RETURNING id""", Integer.class,
                code, customerId, mode.name(), status.name(), startAt, contactName,
                mode == ServiceMode.TRUCK_ONLY ? new java.math.BigDecimal("4") : null);
    }

    @BeforeEach
    void setUp() {
        fullPackage = insertBooking("BK-MGT-0001", ServiceMode.FULL_PACKAGE, BookingStatus.NEW_PENDING_SURVEY, DAY,
                "Nguyễn Thị Bình");
        truckPending = insertBooking("BK-MGT-0002", ServiceMode.TRUCK_ONLY, BookingStatus.PENDING_REVIEW,
                DAY.plusDays(1), "Trần An");
        truckCancelled = insertBooking("BK-MGT-0003", ServiceMode.TRUCK_ONLY, BookingStatus.CANCELLED,
                DAY.plusDays(10), "Lê Cường");
    }

    private PageResponse<BookingSummaryResponse> search(BookingManagementFilterRequest filter) {
        filter.setBookingCode("BK-MGT-");
        return bookingManagementService.searchAllBookings(filter,
                PageRequest.of(0, 20, Sort.by("desiredStartAt")));
    }

    @Test
    @DisplayName("Lọc theo gói: chỉ thuê xe → 2 đơn; kèm trạng thái chờ duyệt → 1 đơn; dòng có người liên hệ, giờ thuê")
    void filterByServiceMode() {
        PageResponse<BookingSummaryResponse> truck = search(BookingManagementFilterRequest.builder()
                .serviceMode(ServiceMode.TRUCK_ONLY).build());
        assertThat(truck.getItems()).extracting(BookingSummaryResponse::getId).containsExactly(truckPending, truckCancelled);

        PageResponse<BookingSummaryResponse> pending = search(BookingManagementFilterRequest.builder()
                .serviceMode(ServiceMode.TRUCK_ONLY).status(BookingStatus.PENDING_REVIEW).build());
        assertThat(pending.getItems()).singleElement().satisfies(row -> {
            assertThat(row.getId()).isEqualTo(truckPending);
            assertThat(row.getContactName()).isEqualTo("Trần An");
            assertThat(row.getContactPhone()).isEqualTo("0909000111");
            assertThat(row.getRentalHours()).isEqualByComparingTo("4");
        });
    }

    @Test
    @DisplayName("Lọc theo khoảng giờ đi: các đơn chạy ngày 10–11/01/2030 → đơn trọn gói và đơn thuê xe chờ duyệt")
    void filterByStartRange() {
        PageResponse<BookingSummaryResponse> result = search(BookingManagementFilterRequest.builder()
                .startFrom(DAY.toLocalDate().atStartOfDay())
                .startTo(DAY.toLocalDate().plusDays(1).atTime(23, 59, 59))
                .build());
        assertThat(result.getItems()).extracting(BookingSummaryResponse::getId).containsExactly(fullPackage, truckPending);
    }

    @Test
    @DisplayName("Tìm theo tên người liên hệ (không phải chủ tài khoản)")
    void filterByContactName() {
        assertThat(search(BookingManagementFilterRequest.builder().customerName("bình").build()).getItems())
                .extracting(BookingSummaryResponse::getId).containsExactly(fullPackage);
        // Tên chủ tài khoản "Nguyễn Thị Lan" không phải người liên hệ của đơn nào → không ra
        assertThat(search(BookingManagementFilterRequest.builder().customerName("Thị Lan").build()).getItems()).isEmpty();
    }

    @Test
    @DisplayName("Chi tiết: tên chủ tài khoản và tên người thao tác đọc từ users.full_name; người liên hệ giữ riêng")
    void detailNamesFromUsers() {
        Long customer = userId("lan.nguyen@gmail.com");
        Long coordinator = userId("chau.lm@moveflow.vn");
        bookingAuditLogger.logStatusChange(fullPackage, customer, BookingAuditAction.CREATE, "Đặt đơn",
                null, BookingStatus.NEW_PENDING_SURVEY);
        bookingAuditLogger.log(fullPackage, coordinator, "SURVEYOR_ASSIGNED", "Phân Trần Văn Hùng khảo sát");
        bookingAuditLogger.log(fullPackage, null, BookingAuditAction.STATUS_CHANGED, "Hệ thống ghi chú");
        entityManager.flush();
        entityManager.clear();

        BookingDetailResponse detail = bookingManagementService.getBookingDetailByManagement(fullPackage);

        assertThat(detail.getCustomerName()).isEqualTo("Nguyễn Thị Lan");
        assertThat(detail.getContactName()).isEqualTo("Nguyễn Thị Bình");
        // Phía quản lý thấy toàn bộ nhật ký, kể cả dòng nội bộ và ghi chú
        assertThat(detail.getAuditLogs()).extracting(BookingAuditLogResponse::getAction)
                .containsExactly("CREATE", "SURVEYOR_ASSIGNED", "STATUS_CHANGED");
        assertThat(detail.getAuditLogs()).extracting(BookingAuditLogResponse::getActorName)
                .containsExactly("Nguyễn Thị Lan", "Lê Minh Châu", null);
        assertThat(detail.getAuditLogs().get(1).getDetail()).isEqualTo("Phân Trần Văn Hùng khảo sát");
    }
}
