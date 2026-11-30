package com.example.house_moving_service.modules.booking.repository;

import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import com.example.house_moving_service.modules.booking.enums.ActorRole;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.util.BookingAuditAction;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Nhật ký đơn trên DB thật (bảng booking_audit_logs), vai trò suy từ tài khoản mẫu trong V2__seed.sql:
 * lan.nguyen (CUSTOMER), chau.lm (COORDINATOR), trang.pt (ADMIN).
 */
@SpringBootTest
@Transactional
class BookingAuditLogRepositoryTest {

    @Autowired
    private BookingAuditLogger bookingAuditLogger;
    @Autowired
    private BookingAuditLogRepository bookingAuditLogRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private Long userId(String email) {
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
    }

    private Integer insertBooking() {
        Integer customerId = jdbc.queryForObject("SELECT MIN(id) FROM customers", Integer.class);
        return jdbc.queryForObject("""
                INSERT INTO bookings (booking_code, customer_id, service_mode, status, desired_start_at, created_at)
                VALUES ('BK-TEST-AUDIT', ?, 'FULL_PACKAGE', 'NEW_PENDING_SURVEY', now() + interval '3 day', now())
                RETURNING id""", Integer.class, customerId);
    }

    @Test
    @DisplayName("Vai trò suy từ tài khoản mẫu: khách → CUSTOMER, điều phối → COORDINATOR, admin → ADMIN, không ai → SYSTEM")
    void resolveRolesFromSeed() {
        assertThat(bookingAuditLogger.resolveActorRole(userId("lan.nguyen@gmail.com"))).isEqualTo(ActorRole.CUSTOMER);
        assertThat(bookingAuditLogger.resolveActorRole(userId("chau.lm@moveflow.vn"))).isEqualTo(ActorRole.COORDINATOR);
        assertThat(bookingAuditLogger.resolveActorRole(userId("trang.pt@moveflow.vn"))).isEqualTo(ActorRole.ADMIN);
        assertThat(bookingAuditLogger.resolveActorRole(null)).isEqualTo(ActorRole.SYSTEM);
    }

    @Test
    @DisplayName("Ghi 3 dòng (tạo đơn, phân khảo sát, hết hạn) rồi đọc lại đúng thứ tự, đúng cột; vai trò lưu dạng chuỗi")
    void writeAndReadTimeline() {
        Integer bookingId = insertBooking();
        Long customer = userId("lan.nguyen@gmail.com");
        Long coordinator = userId("chau.lm@moveflow.vn");

        bookingAuditLogger.logStatusChange(bookingId, customer, BookingAuditAction.CREATE, "Đặt đơn, khảo sát video call",
                null, BookingStatus.NEW_PENDING_SURVEY);
        bookingAuditLogger.log(bookingId, coordinator, "SURVEYOR_ASSIGNED", "Phân Trần Văn Hùng khảo sát");
        bookingAuditLogger.logStatusChange(bookingId, null, BookingAuditAction.QUOTE_EXPIRED, "Báo giá quá 24h",
                BookingStatus.SURVEYED_PENDING_CONFIRM, BookingStatus.EXPIRED);
        entityManager.flush();
        entityManager.clear();

        List<BookingAuditLog> timeline = bookingAuditLogRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(bookingId);
        assertThat(timeline).extracting(BookingAuditLog::getAction)
                .containsExactly("CREATE", "SURVEYOR_ASSIGNED", "QUOTE_EXPIRED");
        assertThat(timeline).extracting(BookingAuditLog::getActorRole)
                .containsExactly(ActorRole.CUSTOMER, ActorRole.COORDINATOR, ActorRole.SYSTEM);
        assertThat(timeline.get(0).getNewStatus()).isEqualTo(BookingStatus.NEW_PENDING_SURVEY);
        assertThat(timeline.get(1).getOldStatus()).isNull();
        assertThat(timeline.get(2).getNewStatus()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(timeline).allSatisfy(e -> assertThat(e.getCreatedAt()).isNotNull());

        // Người thao tác kiểm bằng SQL (entity tài khoản còn theo schema cũ, chưa nạp được)
        assertThat(jdbc.queryForList("SELECT actor_user_id FROM booking_audit_logs WHERE booking_id = ? ORDER BY id",
                Long.class, bookingId)).containsExactly(customer, coordinator, null);

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT actor_role, new_status FROM booking_audit_logs WHERE booking_id = ? AND action = 'CREATE'", bookingId);
        assertThat(row.get("actor_role")).isEqualTo("CUSTOMER");
        assertThat(row.get("new_status")).isEqualTo("NEW_PENDING_SURVEY");
    }
}
