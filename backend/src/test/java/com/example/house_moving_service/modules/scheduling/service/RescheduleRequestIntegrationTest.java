package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.scheduling.dto.request.CustomerRescheduleMovingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.RescheduleRequestResponse;
import com.example.house_moving_service.modules.scheduling.enums.RescheduleRequestStatus;
import com.example.house_moving_service.modules.scheduling.service.impl.RescheduleRequestServiceImpl;
import com.example.house_moving_service.modules.survey.SurveyDbFixture;
import com.example.house_moving_service.modules.survey.dto.request.CustomerRescheduleSurveyRequest;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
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

/** Khách xin đổi lịch, Điều phối duyệt / từ chối. PostgreSQL thật, rollback sau mỗi test. */
@SpringBootTest
@Transactional
class RescheduleRequestIntegrationTest {

    private static final LocalDateTime OLD = LocalDateTime.of(2028, 3, 1, 8, 0);
    private static final LocalDateTime NEW = LocalDateTime.of(2028, 3, 3, 13, 30);
    private static final LocalDate SURVEY_DAY = LocalDate.of(2028, 2, 20);

    @Autowired private RescheduleRequestService service;
    @Autowired private RescheduleRequestServiceImpl listener;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingRouteRepository bookingRouteRepository;
    @Autowired private BookingSurveyRepository bookingSurveyRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    private SurveyDbFixture fixture;
    private Long customer;
    private Long coordinator;
    private Integer morning;

    @BeforeEach
    void setUp() {
        fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository, bookingSurveyRepository);
        customer = fixture.userId(SurveyDbFixture.CUSTOMER_EMAIL);
        coordinator = fixture.userId(SurveyDbFixture.COORDINATOR);
        morning = jdbc.queryForObject("SELECT id FROM survey_time_slots WHERE label = 'Sáng'", Integer.class);
    }

    private void clear() {
        entityManager.flush();
        entityManager.clear();
    }

    private RescheduleRequestResponse askMoving(Integer bookingId, LocalDateTime to) {
        RescheduleRequestResponse r = service.requestMoving(bookingId, new CustomerRescheduleMovingRequest(to, "Chưa nhận nhà"), customer);
        clear();
        return r;
    }

    private RescheduleRequestResponse askSurvey(Integer bookingId, Integer surveyId, SurveyMethod method, LocalDate day, Integer slot) {
        RescheduleRequestResponse r = service.requestSurvey(bookingId, surveyId,
                CustomerRescheduleSurveyRequest.builder().surveyMethod(method).surveyDate(day).timeSlotId(slot).build(), customer);
        clear();
        return r;
    }

    private LocalDateTime startOf(Integer bookingId) {
        return jdbc.queryForObject("SELECT desired_start_at FROM bookings WHERE id = ?", LocalDateTime.class, bookingId);
    }

    private String auditOf(Integer bookingId, String action) {
        return jdbc.queryForObject("SELECT detail FROM booking_audit_logs WHERE booking_id = ? AND action = ?", String.class, bookingId, action);
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(expected);
    }

    @Test
    @DisplayName("Xin dời giờ chuyển: lịch cũ giữ nguyên tới khi duyệt; duyệt xong thì đổi, không duyệt lại được")
    void movingApproved() {
        Integer id = fixture.booking("BK-REQ-01", OLD).getId();
        RescheduleRequestResponse r = askMoving(id, NEW);
        assertThat(startOf(id)).isEqualTo(OLD);
        assertThat(service.getPending()).extracting(RescheduleRequestResponse::id).contains(r.id());
        assertThat(auditOf(id, "RESCHEDULE_REQUESTED")).isEqualTo("Khách xin dời giờ chuyển sang 13:30 03/03/2028. Lý do: Chưa nhận nhà");

        assertThat(service.approve(r.id(), null, coordinator).status()).isEqualTo(RescheduleRequestStatus.APPROVED);
        clear();
        assertThat(startOf(id)).isEqualTo(NEW);
        assertThat(auditOf(id, "SCHEDULE_RESCHEDULED")).endsWith("Lý do: Duyệt yêu cầu của khách: Chưa nhận nhà");
        assertError(() -> service.approve(r.id(), null, coordinator), ErrorCode.ERR_RESCHEDULE_REQUEST_CLOSED);
        assertError(() -> service.reject(r.id(), "Trễ rồi", coordinator), ErrorCode.ERR_RESCHEDULE_REQUEST_CLOSED);
    }

    @Test
    @DisplayName("Từ chối: lịch giữ nguyên, khách thấy lý do và gửi lại được")
    void movingRejected() {
        Integer id = fixture.booking("BK-REQ-02", OLD, BookingStatus.ASSIGNED).getId();
        RescheduleRequestResponse r = askMoving(id, NEW);
        assertError(() -> askMoving(id, NEW.plusDays(1)), ErrorCode.ERR_RESCHEDULE_REQUEST_PENDING);

        service.reject(r.id(), " Hôm đó hết xe ", coordinator);
        clear();
        assertThat(startOf(id)).isEqualTo(OLD);
        RescheduleRequestResponse seen = service.getByBooking(id, customer).getFirst();
        assertThat(seen.status()).isEqualTo(RescheduleRequestStatus.REJECTED);
        assertThat(seen.rejectReason()).isEqualTo("Hôm đó hết xe");
        assertThat(askMoving(id, NEW.plusDays(1)).status()).isEqualTo(RescheduleRequestStatus.PENDING);
    }

    @Test
    @DisplayName("Sát giờ đi vẫn gửi được; giờ đã qua, trùng giờ cũ, đơn đang chạy, đơn của người khác thì không")
    void movingGuards() {
        Integer near = fixture.booking("BK-REQ-03", LocalDateTime.now().plusHours(3)).getId();
        assertThat(askMoving(near, NEW).status()).isEqualTo(RescheduleRequestStatus.PENDING);

        Integer id = fixture.booking("BK-REQ-04", OLD).getId();
        assertError(() -> askMoving(id, LocalDateTime.now().minusMinutes(5)), ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME);
        assertError(() -> askMoving(id, OLD), ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME);
        assertError(() -> service.requestMoving(id, new CustomerRescheduleMovingRequest(NEW, null), coordinator), ErrorCode.ERR_BOOKING_FORBIDDEN);
        Integer running = fixture.booking("BK-REQ-05", OLD, BookingStatus.IN_TRANSIT).getId();
        assertError(() -> askMoving(running, NEW), ErrorCode.ERR_BOOKING_INVALID_STATUS);
    }

    @Test
    @DisplayName("Khách rút yêu cầu; đơn bị hủy thì yêu cầu đang chờ tự đóng")
    void withdrawnOrBookingCancelled() {
        Integer id = fixture.booking("BK-REQ-06", OLD).getId();
        Integer first = askMoving(id, NEW).id();
        Integer other = fixture.booking("BK-REQ-07", OLD).getId();
        assertError(() -> service.withdraw(other, first, customer), ErrorCode.ERR_RESCHEDULE_REQUEST_NOT_FOUND);
        assertThat(service.withdraw(id, first, customer).status()).isEqualTo(RescheduleRequestStatus.CANCELLED);
        assertError(() -> service.withdraw(id, first, customer), ErrorCode.ERR_RESCHEDULE_REQUEST_CLOSED);

        Integer second = askMoving(id, NEW).id();
        listener.onBookingCancelled(new BookingCancelledEvent(id, customer, "Khách hủy"));
        clear();
        assertThat(service.getPending()).extracting(RescheduleRequestResponse::id).doesNotContain(second);
    }

    @Test
    @DisplayName("Khảo sát đã phân người: xin đổi giờ, người đang phân bận thì phải chọn người khác mới duyệt được")
    void surveyApprovedWithAnotherSurveyor() {
        SurveyTimeSlot slot = entityManager.find(SurveyTimeSlot.class, morning);
        Booking booking = fixture.booking("BK-REQ-08", OLD);
        BookingSurvey survey = fixture.survey(booking, SurveyMethod.VIDEO_CALL, SurveyStatus.ASSIGNED, SURVEY_DAY, slot, SurveyDbFixture.HUNG);
        // Hùng đã có lịch khác đúng ngày giờ khách muốn dời tới
        fixture.survey(fixture.booking("BK-REQ-09", OLD), SurveyMethod.VIDEO_CALL, SurveyStatus.ASSIGNED, SURVEY_DAY.plusDays(1), slot, SurveyDbFixture.HUNG);

        Integer requestId = askSurvey(booking.getId(), survey.getId(), null, SURVEY_DAY.plusDays(1), morning).id();
        assertThat(jdbc.queryForObject("SELECT survey_date FROM booking_surveys WHERE id = ?", LocalDate.class, survey.getId())).isEqualTo(SURVEY_DAY);
        assertError(() -> service.approve(requestId, null, coordinator), ErrorCode.ERR_SURVEY_STAFF_CONFLICT);
        clear();

        service.approve(requestId, fixture.userId(SurveyDbFixture.THINH), coordinator);
        clear();
        BookingSurvey moved = bookingSurveyRepository.findById(survey.getId()).orElseThrow();
        assertThat(moved.getSurveyDate()).isEqualTo(SURVEY_DAY.plusDays(1));
        assertThat(moved.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        assertThat(moved.getSurveyorUserId()).isEqualTo(fixture.userId(SurveyDbFixture.THINH));
    }

    @Test
    @DisplayName("Đổi hình thức khảo sát: tận nơi cần lịch hẹn và trong bán kính; sang qua ảnh thì bỏ lịch hẹn khi duyệt")
    void surveyMethodChange() {
        Booking booking = fixture.booking("BK-REQ-10", OLD);
        Integer id = booking.getId();
        SurveyTimeSlot slot = entityManager.find(SurveyTimeSlot.class, morning);
        Integer surveyId = fixture.survey(booking, SurveyMethod.VIDEO_CALL, SurveyStatus.PENDING, SURVEY_DAY, slot, null).getId();
        assertError(() -> askSurvey(id, surveyId, SurveyMethod.ON_SITE, null, null), ErrorCode.ERR_SURVEY_INVALID_DATE);
        assertError(() -> askSurvey(id, surveyId, null, OLD.toLocalDate(), morning), ErrorCode.ERR_SURVEY_INVALID_DATE);
        jdbc.update("UPDATE booking_routes SET depot_to_pickup_km = 80 WHERE booking_id = ?", id);
        entityManager.clear();
        assertError(() -> askSurvey(id, surveyId, SurveyMethod.ON_SITE, SURVEY_DAY, morning), ErrorCode.ERR_BOOKING_SURVEY_METHOD_NOT_ALLOWED);

        RescheduleRequestResponse r = askSurvey(id, surveyId, SurveyMethod.PHOTO, SURVEY_DAY, morning);
        assertThat(r.newSurveyDate()).isNull();
        // Yêu cầu khảo sát đang chờ không chặn yêu cầu dời giờ chuyển
        assertThat(askMoving(id, NEW).status()).isEqualTo(RescheduleRequestStatus.PENDING);
        service.approve(r.id(), null, coordinator);
        clear();
        BookingSurvey photo = bookingSurveyRepository.findById(surveyId).orElseThrow();
        assertThat(photo.getSurveyMethod()).isEqualTo(SurveyMethod.PHOTO);
        assertThat(photo.getSurveyDate()).isNull();
        assertThat(photo.getTimeSlot()).isNull();
    }
}
