package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.scheduling.dto.response.WaitStatusResponse;
import com.example.house_moving_service.modules.survey.SurveyDbFixture;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * D-05 đồng hồ chờ khách trên PostgreSQL thật (seed: 30 phút miễn phí, WAIT_FEE 150.000 / giờ): bắt đầu / dừng, cộng
 * dồn nhiều lần chờ, phần miễn phí tính trên tổng. Giờ bắt đầu chờ lùi bằng giờ của Clock bên Java rồi ghi qua JDBC
 * (không dùng now() của Postgres vì múi giờ DB và app có thể lệch). Chuyến và phân công chèn bằng SQL (entity chưa map
 * field_stage, is_leader, cột đồng hồ chờ). Rollback sau mỗi test.
 */
@SpringBootTest
@Transactional
class FieldWaitFlowIntegrationTest {

    @Autowired private FieldWaitService fieldWaitService;
    @Autowired private MovingScheduleLookupService movingScheduleLookupService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingRouteRepository bookingRouteRepository;
    @Autowired private BookingSurveyRepository bookingSurveyRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private Clock clock;

    private Integer bookingId;
    private Integer scheduleId;
    private Long leaderUserId;
    private Long loaderUserId;

    @BeforeEach
    void setUp() {
        SurveyDbFixture fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository,
                bookingSurveyRepository);
        bookingId = fixture.booking("BK-D05-WAIT-01", LocalDateTime.of(2030, 3, 1, 8, 0), BookingStatus.ASSIGNED)
                .getId();
        scheduleId = jdbc.queryForObject("""
                INSERT INTO moving_schedules (booking_id, scheduled_start_at, scheduled_end_at, created_at)
                VALUES (?, ?, ?, now()) RETURNING id""", Integer.class,
                bookingId, LocalDateTime.of(2030, 3, 1, 8, 0), LocalDateTime.of(2030, 3, 1, 13, 0));
        leaderUserId = assign("NV-015", "DRIVER", true);
        loaderUserId = assign("NV-016", "LOADER", false);
    }

    private Long assign(String staffCode, String role, boolean leader) {
        Integer staffId = jdbc.queryForObject("SELECT id FROM staff WHERE staff_code = ?", Integer.class, staffCode);
        jdbc.update("""
                INSERT INTO schedule_staff_assignments (moving_schedule_id, staff_id, role, is_leader, status, created_at)
                VALUES (?, ?, ?, ?, 'ASSIGNED', now())""", scheduleId, staffId, role, leader);
        return jdbc.queryForObject("SELECT user_id FROM staff WHERE id = ?", Long.class, staffId);
    }

    /** Bắt đầu chờ, lùi giờ bắt đầu {@code minutes} phút (giờ của Clock bên Java), rồi dừng. */
    private WaitStatusResponse waitFor(int minutes) {
        fieldWaitService.start(scheduleId, leaderUserId);
        jdbc.update("UPDATE moving_schedules SET wait_started_at = ? WHERE id = ?",
                LocalDateTime.now(clock).minusMinutes(minutes), scheduleId);
        return fieldWaitService.stop(scheduleId, leaderUserId);
    }

    private Map<String, Object> waitRow() {
        return jdbc.queryForMap("SELECT wait_started_at, waiting_minutes, wait_fee FROM moving_schedules WHERE id = ?",
                scheduleId);
    }

    @Test
    @DisplayName("Bắt đầu, lùi 50 phút, dừng → waiting_minutes = 50, wait_fee = 50.000, đồng hồ dừng, có nhật ký")
    void wait50Minutes() {
        WaitStatusResponse started = fieldWaitService.start(scheduleId, leaderUserId);
        assertThat(started.running()).isTrue();
        assertThat(started.freeMinutes()).isEqualTo(30);
        assertThat(waitRow().get("wait_started_at")).isNotNull();

        jdbc.update("UPDATE moving_schedules SET wait_started_at = ? WHERE id = ?",
                LocalDateTime.now(clock).minusMinutes(50), scheduleId);
        WaitStatusResponse running = fieldWaitService.get(scheduleId, leaderUserId);
        assertThat(running.runningMinutes()).isEqualTo(50);
        // Phí đã ghi chưa gồm lần đang chạy; phí tạm tính thì có
        assertThat(running.waitFee()).isEqualByComparingTo("0");
        assertThat(running.estimatedFee()).isEqualByComparingTo("50000");

        WaitStatusResponse stopped = fieldWaitService.stop(scheduleId, leaderUserId);

        assertThat(stopped.running()).isFalse();
        assertThat(stopped.waitingMinutes()).isEqualTo(50);
        assertThat(stopped.waitFee()).isEqualByComparingTo("50000");
        Map<String, Object> row = waitRow();
        assertThat(row.get("wait_started_at")).isNull();
        assertThat(row.get("waiting_minutes")).isEqualTo(50);
        assertThat((BigDecimal) row.get("wait_fee")).isEqualByComparingTo("50000");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM booking_audit_logs WHERE booking_id = ? AND action IN ('WAIT_STARTED', 'WAIT_STOPPED')""",
                Integer.class, bookingId)).isEqualTo(2);
    }

    @Test
    @DisplayName("Chờ 20 phút rồi thêm 30 phút → tổng 50 phút, phí 50.000 (miễn phí tính trên tổng)")
    void cumulativeWaits() {
        WaitStatusResponse first = waitFor(20);
        assertThat(first.waitingMinutes()).isEqualTo(20);
        assertThat(first.waitFee()).isEqualByComparingTo("0");

        WaitStatusResponse second = waitFor(30);

        assertThat(second.waitingMinutes()).isEqualTo(50);
        assertThat(second.waitFee()).isEqualByComparingTo("50000");
        assertThat((BigDecimal) waitRow().get("wait_fee")).isEqualByComparingTo("50000");
    }

    @Test
    @DisplayName("findWaitFee cho thanh toán cuối: đơn có chuyến → wait_fee; đơn không có chuyến → 0")
    void lookupWaitFee() {
        waitFor(50);
        assertThat(movingScheduleLookupService.findWaitFee(bookingId)).isEqualByComparingTo("50000");
        assertThat(movingScheduleLookupService.findWaitFee(-1)).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Chờ 25 phút → phí 0 (còn trong 30 phút miễn phí)")
    void withinFreeMinutes() {
        WaitStatusResponse stopped = waitFor(25);

        assertThat(stopped.waitingMinutes()).isEqualTo(25);
        assertThat(stopped.waitFee()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Ở điểm đến (field_stage ARRIVED) → bắt đầu chờ được; đang chạy (MOVING) → 8002")
    void stageRules() {
        jdbc.update("UPDATE moving_schedules SET field_stage = 'MOVING' WHERE id = ?", scheduleId);
        assertThatThrownBy(() -> fieldWaitService.start(scheduleId, leaderUserId))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(ErrorCode.ERR_MOVING_INVALID_STATUS);

        jdbc.update("UPDATE moving_schedules SET field_stage = 'ARRIVED' WHERE id = ?", scheduleId);
        assertThat(fieldWaitService.start(scheduleId, leaderUserId).running()).isTrue();
    }

    @Test
    @DisplayName("Người bốc xếp bấm bắt đầu / dừng → 8004, DB không đổi")
    void loaderForbidden() {
        assertThatThrownBy(() -> fieldWaitService.start(scheduleId, loaderUserId))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(ErrorCode.ERR_MOVING_NOT_SUPERVISOR);
        assertThatThrownBy(() -> fieldWaitService.stop(scheduleId, loaderUserId))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(ErrorCode.ERR_MOVING_NOT_SUPERVISOR);

        Map<String, Object> row = waitRow();
        assertThat(row.get("wait_started_at")).isNull();
        assertThat(row.get("waiting_minutes")).isEqualTo(0);
        assertThat((BigDecimal) row.get("wait_fee")).isEqualByComparingTo("0");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM booking_audit_logs WHERE booking_id = ? AND action LIKE 'WAIT_%'",
                Integer.class, bookingId)).isZero();
    }
}
