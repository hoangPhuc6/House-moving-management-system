package com.example.house_moving_service.modules.booking.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.request.ManagementCancelBookingRequest;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.CancelCause;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.survey.SurveyDbFixture;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * D-06 trên PostgreSQL thật, mọi bên nghe BookingCancelledEvent chạy thật (không giả lập): Điều phối hủy đơn ASSIGNED do
 * khách khai sai. Khảo sát PHOTO đã chốt → đơn CANCELLED, REFUND_PARTIAL, mọi phân công người và xe của chuyến
 * CANCELLED, note chuyến có dòng [CANCEL]. Khảo sát ON_SITE → 4009, không đổi gì. Chuyến và phân công chèn bằng SQL
 * (entity MovingSchedule chưa map field_stage, is_leader). Rollback sau mỗi test.
 */
@SpringBootTest
@Transactional
class CustomerFaultCancelIntegrationTest {

    @Autowired private BookingManagementService bookingManagementService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingRouteRepository bookingRouteRepository;
    @Autowired private BookingSurveyRepository bookingSurveyRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    private Integer bookingId;
    private Integer scheduleId;

    /** Đơn ASSIGNED (đã cọc) có lần khảo sát đã chốt theo method, chuyến có Leader, người bốc xếp và 1 xe. */
    private void givenAssignedBooking(String code, SurveyMethod method) {
        SurveyDbFixture fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository,
                bookingSurveyRepository);
        Booking booking = fixture.booking(code, LocalDateTime.of(2030, 3, 1, 8, 0), BookingStatus.ASSIGNED);
        bookingId = booking.getId();
        fixture.survey(booking, method, SurveyStatus.SUBMITTED, LocalDate.of(2030, 2, 20), null, SurveyDbFixture.HUNG);
        scheduleId = jdbc.queryForObject("""
                INSERT INTO moving_schedules (booking_id, scheduled_start_at, scheduled_end_at, note, created_at)
                VALUES (?, ?, ?, '[2030-02-25 10:00][CREATE][user#1] Xếp lịch', now()) RETURNING id""", Integer.class,
                bookingId, LocalDateTime.of(2030, 3, 1, 8, 0), LocalDateTime.of(2030, 3, 1, 13, 0));
        assignStaff("NV-015", "DRIVER", true);
        assignStaff("NV-016", "LOADER", false);
        Integer vehicleId = jdbc.queryForObject("SELECT id FROM vehicles ORDER BY id LIMIT 1", Integer.class);
        jdbc.update("""
                INSERT INTO schedule_vehicle_assignments (moving_schedule_id, vehicle_id, status, created_at)
                VALUES (?, ?, 'ASSIGNED', now())""", scheduleId, vehicleId);
        entityManager.flush();
        entityManager.clear();
    }

    private void assignStaff(String staffCode, String role, boolean leader) {
        Integer staffId = jdbc.queryForObject("SELECT id FROM staff WHERE staff_code = ?", Integer.class, staffCode);
        jdbc.update("""
                INSERT INTO schedule_staff_assignments (moving_schedule_id, staff_id, role, is_leader, status, created_at)
                VALUES (?, ?, ?, ?, 'ASSIGNED', now())""", scheduleId, staffId, role, leader);
    }

    private Long coordinator() {
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, SurveyDbFixture.COORDINATOR);
    }

    private static ManagementCancelBookingRequest customerFault() {
        return ManagementCancelBookingRequest.builder()
                .cause(CancelCause.CUSTOMER_FAULT)
                .reason("Khách khai thiếu tủ, không đồng ý giá mới")
                .build();
    }

    private List<String> assignmentStatuses() {
        return jdbc.queryForList("""
                SELECT status FROM schedule_staff_assignments WHERE moving_schedule_id = ?
                UNION ALL
                SELECT status FROM schedule_vehicle_assignments WHERE moving_schedule_id = ?""",
                String.class, scheduleId, scheduleId);
    }

    @Test
    @DisplayName("Khảo sát PHOTO: hủy CUSTOMER_FAULT → CANCELLED, REFUND_PARTIAL, phân công người và xe CANCELLED, note [CANCEL]")
    void photoSurvey_CancelsAndReleasesCrew() {
        givenAssignedBooking("BK-D06-PHOTO", SurveyMethod.PHOTO);
        Long coordinator = coordinator();

        bookingManagementService.cancelBookingByManagement(bookingId, customerFault(), coordinator);
        entityManager.flush();

        assertThat(jdbc.queryForMap("SELECT status, cancel_mode FROM bookings WHERE id = ?", bookingId))
                .containsEntry("status", "CANCELLED")
                .containsEntry("cancel_mode", "REFUND_PARTIAL");
        assertThat(assignmentStatuses()).hasSize(3).containsOnly("CANCELLED");
        String note = jdbc.queryForObject("SELECT note FROM moving_schedules WHERE id = ?", String.class, scheduleId);
        assertThat(note.lines().toList()).hasSize(2);
        assertThat(note.lines().toList().get(1))
                .contains("[CANCEL][user#" + coordinator + "]")
                .endsWith("Đơn hàng bị hủy: Khách khai thiếu tủ, không đồng ý giá mới");
    }

    @Test
    @DisplayName("Khảo sát ON_SITE: hủy CUSTOMER_FAULT → 4009, đơn vẫn ASSIGNED, phân công giữ nguyên")
    void onSiteSurvey_Rejected() {
        givenAssignedBooking("BK-D06-ONSITE", SurveyMethod.ON_SITE);

        assertThatThrownBy(() -> bookingManagementService.cancelBookingByManagement(bookingId, customerFault(),
                coordinator()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.ERR_BOOKING_CUSTOMER_FAULT_NOT_ALLOWED);

        assertThat(jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, bookingId))
                .isEqualTo("ASSIGNED");
        assertThat(assignmentStatuses()).hasSize(3).containsOnly("ASSIGNED");
    }

    @Test
    @DisplayName("Đơn chưa có chuyến: hủy (COMPANY) vẫn chạy qua bên nghe của xếp lịch, không lỗi SQL")
    void noSchedule_CancelStillWorks() {
        SurveyDbFixture fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository,
                bookingSurveyRepository);
        Integer id = fixture.booking("BK-D06-NOSCHED", LocalDateTime.of(2030, 3, 1, 8, 0)).getId();

        bookingManagementService.cancelBookingByManagement(id, ManagementCancelBookingRequest.builder()
                .cause(CancelCause.COMPANY).reason("Hết xe").build(), coordinator());
        entityManager.flush();

        assertThat(jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, id))
                .isEqualTo("CANCELLED");
    }
}
