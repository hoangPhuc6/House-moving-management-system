package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.scheduling.dto.request.CustomerRescheduleMovingRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.ManagementRescheduleBookingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.CustomerRescheduleMovingResponse;
import com.example.house_moving_service.modules.survey.SurveyDbFixture;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Khách tự dời lịch chuyển trên PostgreSQL thật; rollback sau mỗi test. */
@SpringBootTest
@Transactional
class CustomerRescheduleIntegrationTest {

    private static final LocalDateTime OLD = LocalDateTime.of(2028, 3, 1, 8, 0);
    private static final LocalDateTime NEW = LocalDateTime.of(2028, 3, 3, 13, 30);

    @Autowired private CustomerRescheduleService service;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingRouteRepository bookingRouteRepository;
    @Autowired private BookingSurveyRepository bookingSurveyRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    private SurveyDbFixture fixture;
    private Long owner;

    @BeforeEach
    void setUp() {
        fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository, bookingSurveyRepository);
        owner = fixture.userId(SurveyDbFixture.CUSTOMER_EMAIL);
    }

    private CustomerRescheduleMovingResponse move(Integer bookingId, LocalDateTime to) {
        CustomerRescheduleMovingResponse r = service.reschedule(bookingId, new CustomerRescheduleMovingRequest(to, "Chưa nhận nhà"), owner);
        entityManager.flush();
        entityManager.clear();
        return r;
    }

    private Integer trip(Integer bookingId, LocalDateTime start) {
        Integer id = jdbc.queryForObject("""
                INSERT INTO moving_schedules (booking_id, scheduled_start_at, scheduled_end_at, created_at)
                VALUES (?, ?, ?, now()) RETURNING id""", Integer.class, bookingId, start, start.plusHours(5));
        jdbc.update("""
                INSERT INTO schedule_vehicle_assignments (moving_schedule_id, vehicle_id, status, created_at)
                SELECT ?, id, 'ASSIGNED', now() FROM vehicles WHERE license_plate = '51C-123.45'""", id);
        jdbc.update("""
                INSERT INTO schedule_staff_assignments (moving_schedule_id, staff_id, role, is_leader, status, created_at)
                SELECT ?, id, 'DRIVER', true, 'ASSIGNED', now() FROM staff WHERE staff_code = 'NV-014'""", id);
        entityManager.clear();
        return id;
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(expected);
    }

    @Test
    @DisplayName("Chưa có chuyến: đổi giờ đi của đơn, có nhật ký cho khách")
    void withoutTrip() {
        Integer id = fixture.booking("BK-MOVE-01", OLD).getId();
        assertThat(move(id, NEW).teamReleased()).isFalse();
        assertThat(jdbc.queryForObject("SELECT desired_start_at FROM bookings WHERE id = ?", LocalDateTime.class, id)).isEqualTo(NEW);
        assertThat(jdbc.queryForObject("SELECT detail FROM booking_audit_logs WHERE booking_id = ? AND action = 'SCHEDULE_RESCHEDULED'",
                String.class, id)).isEqualTo("Khách dời lịch: 08:00 01/03/2028 → 13:30 03/03/2028. Lý do: Chưa nhận nhà");
    }

    @Test
    @DisplayName("Đã xếp đội và đội rảnh ở giờ mới: chuyến dời theo, giữ thời lượng và đội")
    void tripMovesWithTeam() {
        Integer id = fixture.booking("BK-MOVE-02", OLD, BookingStatus.ASSIGNED).getId();
        Integer tripId = trip(id, OLD);
        assertThat(move(id, NEW).teamReleased()).isFalse();
        assertThat(jdbc.queryForObject("SELECT scheduled_end_at FROM moving_schedules WHERE id = ?", LocalDateTime.class, tripId))
                .isEqualTo(NEW.plusHours(5));
        assertThat(jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, id)).isEqualTo("ASSIGNED");
    }

    @Test
    @DisplayName("Đội bận ở giờ mới: trả xe và người, đơn về chờ xếp lịch, chuyến kia không bị đụng")
    void busyTeamIsReleased() {
        Integer id = fixture.booking("BK-MOVE-03", OLD, BookingStatus.ASSIGNED).getId();
        Integer tripId = trip(id, OLD);
        Integer other = fixture.booking("BK-MOVE-04", NEW, BookingStatus.ASSIGNED).getId();
        Integer otherTrip = trip(other, NEW.minusHours(1));

        assertThat(move(id, NEW).teamReleased()).isTrue();
        assertThat(jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, id)).isEqualTo("QUOTED_PENDING_SCHEDULE");
        String active = "SELECT COUNT(*) FROM schedule_staff_assignments WHERE moving_schedule_id = ? AND status = 'ASSIGNED'";
        assertThat(jdbc.queryForObject(active, Integer.class, tripId)).isZero();
        assertThat(jdbc.queryForObject(active, Integer.class, otherTrip)).isEqualTo(1);
    }

    @Test
    @DisplayName("Chặn: sát giờ, giờ mới quá gần, trước ngày khảo sát, đơn đang chạy, đơn của người khác")
    void rejected() {
        Integer near = fixture.booking("BK-MOVE-05", LocalDateTime.now().plusHours(6)).getId();
        assertError(() -> move(near, NEW), ErrorCode.ERR_MOVING_RESCHEDULE_TOO_LATE);

        var booking = fixture.booking("BK-MOVE-06", OLD);
        assertError(() -> move(booking.getId(), LocalDateTime.now().plusHours(3)), ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME);
        assertError(() -> service.reschedule(booking.getId(), new CustomerRescheduleMovingRequest(NEW, null),
                fixture.userId(SurveyDbFixture.HUNG)), ErrorCode.ERR_BOOKING_FORBIDDEN);
        fixture.survey(booking, SurveyMethod.VIDEO_CALL, SurveyStatus.PENDING, LocalDate.of(2028, 2, 20), null, null);
        assertError(() -> move(booking.getId(), LocalDateTime.of(2028, 2, 20, 18, 0)), ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME);

        Integer running = fixture.booking("BK-MOVE-07", OLD, BookingStatus.IN_TRANSIT).getId();
        assertError(() -> move(running, NEW), ErrorCode.ERR_BOOKING_INVALID_STATUS);
    }

    @Test
    @DisplayName("Điều phối đổi giờ: được cả khi sát giờ hoặc giờ cũ đã qua, ghi rõ người đổi; giờ mới phải ở tương lai")
    void byCoordinator() {
        Long coordinator = jdbc.queryForObject("SELECT id FROM users WHERE email = 'chau.lm@moveflow.vn'", Long.class);
        Integer id = fixture.booking("BK-MOVE-08", LocalDateTime.now().minusHours(3), BookingStatus.ASSIGNED).getId();
        Integer tripId = trip(id, LocalDateTime.now().minusHours(3));
        service.rescheduleByManagement(id, new ManagementRescheduleBookingRequest(NEW, "Khách kẹt thang máy"), coordinator);
        entityManager.flush();
        entityManager.clear();
        assertThat(jdbc.queryForObject("SELECT scheduled_start_at FROM moving_schedules WHERE id = ?", LocalDateTime.class, tripId)).isEqualTo(NEW);
        assertThat(jdbc.queryForObject("SELECT detail FROM booking_audit_logs WHERE booking_id = ? AND action = 'SCHEDULE_RESCHEDULED'",
                String.class, id)).startsWith("Điều phối dời lịch: ").endsWith("Lý do: Khách kẹt thang máy");
        assertError(() -> service.rescheduleByManagement(id,
                new ManagementRescheduleBookingRequest(LocalDateTime.now().minusMinutes(5), "x"), coordinator),
                ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME);
    }
}
