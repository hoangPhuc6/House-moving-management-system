package com.example.house_moving_service.modules.scheduling.repository;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Native SQL đọc / ghi field_stage, kiểm is_leader trên PostgreSQL thật (schema v4). Chuyến và phân công chèn bằng
 * SQL vì entity MovingSchedule chưa map field_stage; nhân viên lấy từ seed. Rollback sau mỗi test.
 */
@SpringBootTest
@Transactional
class MovingScheduleFieldStageRepositoryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 3, 1, 9, 0);

    @Autowired private MovingScheduleRepository movingScheduleRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entityManager;

    private Integer bookingId;
    private Integer scheduleId;
    private Long leaderUserId;
    private Long loaderUserId;

    @BeforeEach
    void setUp() {
        Long customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
        Booking booking = bookingRepository.saveAndFlush(Booking.builder()
                .bookingCode("BK-FSTAGE-1")
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.ASSIGNED)
                .desiredStartAt(NOW.plusDays(5))
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .build());
        bookingId = booking.getId();
        scheduleId = jdbc.queryForObject("""
                INSERT INTO moving_schedules (booking_id, scheduled_start_at, scheduled_end_at, created_at)
                VALUES (?, ?, ?, now()) RETURNING id
                """, Integer.class, bookingId, NOW.plusDays(5), NOW.plusDays(5).plusHours(4));

        Integer leaderStaffId = jdbc.queryForObject("SELECT id FROM staff WHERE staff_code = 'NV-014'", Integer.class);
        Integer loaderStaffId = jdbc.queryForObject("SELECT id FROM staff WHERE staff_code = 'NV-015'", Integer.class);
        leaderUserId = jdbc.queryForObject("SELECT user_id FROM staff WHERE id = ?", Long.class, leaderStaffId);
        loaderUserId = jdbc.queryForObject("SELECT user_id FROM staff WHERE id = ?", Long.class, loaderStaffId);
        assign(leaderStaffId, "DRIVER", true);
        assign(loaderStaffId, "LOADER", false);
    }

    private void assign(Integer staffId, String role, boolean leader) {
        jdbc.update("""
                INSERT INTO schedule_staff_assignments (moving_schedule_id, staff_id, role, is_leader, status, created_at)
                VALUES (?, ?, ?, ?, 'ASSIGNED', now())
                """, scheduleId, staffId, role, leader);
    }

    @Test
    @DisplayName("Tra đơn của chuyến, field_stage mặc định NOT_STARTED; chuyến / đơn không có → rỗng")
    void findBookingAndStage() {
        assertThat(movingScheduleRepository.findBookingIdById(scheduleId)).contains(bookingId);
        assertThat(movingScheduleRepository.findFieldStageByBookingId(bookingId)).contains("NOT_STARTED");
        assertThat(movingScheduleRepository.findBookingIdById(-1)).isEmpty();
        assertThat(movingScheduleRepository.findFieldStageByBookingId(-1)).isEmpty();
        // Bản khóa dòng (FOR UPDATE) tra theo id chuyến
        assertThat(movingScheduleRepository.lockFieldStageById(scheduleId)).contains("NOT_STARTED");
        assertThat(movingScheduleRepository.lockFieldStageById(-1)).isEmpty();
    }

    @Test
    @DisplayName("Leader = is_leader và phân công chưa CANCELLED; người không phải Leader → false")
    void isLeaderOfBooking() {
        assertThat(movingScheduleRepository.isLeaderOfBooking(bookingId, leaderUserId)).isTrue();
        assertThat(movingScheduleRepository.isLeaderOfBooking(bookingId, loaderUserId)).isFalse();

        jdbc.update("UPDATE schedule_staff_assignments SET status = 'CANCELLED' WHERE moving_schedule_id = ? AND is_leader",
                scheduleId);
        assertThat(movingScheduleRepository.isLeaderOfBooking(bookingId, leaderUserId)).isFalse();
    }

    @Test
    @DisplayName("Chuyển field_stage chỉ khi đang ở bước nguồn; chuyển lần 2 không đổi gì")
    void updateFieldStage() {
        assertThat(movingScheduleRepository.updateFieldStage(bookingId, "NOT_STARTED", "MATERIALS_PICKED", NOW)).isEqualTo(1);
        assertThat(movingScheduleRepository.findFieldStageByBookingId(bookingId)).contains("MATERIALS_PICKED");

        assertThat(movingScheduleRepository.updateFieldStage(bookingId, "NOT_STARTED", "MATERIALS_PICKED", NOW)).isZero();
    }
}
