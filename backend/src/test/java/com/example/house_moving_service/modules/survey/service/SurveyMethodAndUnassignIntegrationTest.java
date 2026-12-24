package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.survey.SurveyDbFixture;
import com.example.house_moving_service.modules.survey.dto.request.CustomerRescheduleSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.UnassignSurveyorRequest;
import com.example.house_moving_service.modules.survey.dto.response.CustomerSurveyResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyDetailResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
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

/** Khách đổi hình thức khảo sát; Điều phối gỡ người khảo sát. PostgreSQL thật, rollback sau mỗi test. */
@SpringBootTest
@Transactional
class SurveyMethodAndUnassignIntegrationTest {

    private static final LocalDate DAY = LocalDate.of(2028, 2, 20);

    @Autowired private CustomerSurveyService customerSurveyService;
    @Autowired private SurveyManagementService surveyManagementService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingRouteRepository bookingRouteRepository;
    @Autowired private BookingSurveyRepository bookingSurveyRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    private SurveyDbFixture fixture;
    private Booking booking;
    private Integer slotId;

    @BeforeEach
    void setUp() {
        fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository, bookingSurveyRepository);
        booking = fixture.booking("BK-SVM-01", LocalDateTime.of(2028, 3, 1, 8, 0));
        slotId = jdbc.queryForObject("SELECT id FROM survey_time_slots WHERE label = 'Sáng'", Integer.class);
    }

    private CustomerSurveyResponse change(Integer surveyId, SurveyMethod method, LocalDate date, Integer slot) {
        CustomerSurveyResponse r = customerSurveyService.reschedule(booking.getId(), surveyId,
                CustomerRescheduleSurveyRequest.builder().surveyMethod(method).surveyDate(date).timeSlotId(slot).build(),
                fixture.userId(SurveyDbFixture.CUSTOMER_EMAIL));
        entityManager.flush();
        entityManager.clear();
        return r;
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(expected);
    }

    @Test
    @DisplayName("Qua ảnh → tận nơi (cần lịch hẹn) → gọi video → lại qua ảnh (bỏ lịch hẹn)")
    void customerChangesMethod() {
        BookingSurvey survey = fixture.survey(booking, SurveyMethod.PHOTO, SurveyStatus.PENDING, null, null, null);
        assertError(() -> change(survey.getId(), SurveyMethod.ON_SITE, null, null), ErrorCode.ERR_SURVEY_INVALID_DATE);
        assertError(() -> change(survey.getId(), null, DAY, slotId), ErrorCode.ERR_SURVEY_INVALID_STATUS);

        CustomerSurveyResponse onSite = change(survey.getId(), SurveyMethod.ON_SITE, DAY, slotId);
        assertThat(onSite.getSurveyMethod()).isEqualTo(SurveyMethod.ON_SITE);
        assertThat(onSite.getSurveyDate()).isEqualTo(DAY);
        assertThat(onSite.isCanChangeMethod()).isTrue();

        assertThat(change(survey.getId(), SurveyMethod.VIDEO_CALL, DAY.plusDays(1), slotId).getSurveyMethod()).isEqualTo(SurveyMethod.VIDEO_CALL);
        CustomerSurveyResponse photo = change(survey.getId(), SurveyMethod.PHOTO, DAY, slotId);
        assertThat(photo.getSurveyDate()).isNull();
        assertThat(photo.isCanUploadPhotos()).isTrue();
        assertThat(jdbc.queryForObject("SELECT detail FROM booking_audit_logs WHERE booking_id = ? AND action = 'SURVEY_RESCHEDULED' ORDER BY id LIMIT 1",
                String.class, booking.getId())).contains("qua ảnh → tận nơi 2028-02-20 Sáng");
    }

    @Test
    @DisplayName("Ngoài bán kính không đổi sang tận nơi được; đã phân người thì không tự đổi được")
    void customerChangeRejected() {
        BookingSurvey survey = fixture.survey(booking, SurveyMethod.PHOTO, SurveyStatus.PENDING, null, null, null);
        jdbc.update("UPDATE booking_routes SET depot_to_pickup_km = 80 WHERE booking_id = ?", booking.getId());
        entityManager.clear();
        assertError(() -> change(survey.getId(), SurveyMethod.ON_SITE, DAY, slotId), ErrorCode.ERR_BOOKING_SURVEY_METHOD_NOT_ALLOWED);

        jdbc.update("UPDATE booking_surveys SET status = 'ASSIGNED' WHERE id = ?", survey.getId());
        entityManager.clear();
        assertError(() -> change(survey.getId(), SurveyMethod.VIDEO_CALL, DAY, slotId), ErrorCode.ERR_SURVEY_INVALID_STATUS);
    }

    @Test
    @DisplayName("Gỡ người khảo sát → PENDING, hết người phân, giữ hình thức; gỡ lần nữa → 5002")
    void unassign() {
        BookingSurvey survey = fixture.survey(booking, SurveyMethod.PHOTO, SurveyStatus.ASSIGNED, null, null, SurveyDbFixture.HUNG);
        Long coordinator = fixture.userId(SurveyDbFixture.COORDINATOR);
        SurveyDetailResponse detail = surveyManagementService.unassign(survey.getId(), new UnassignSurveyorRequest("Anh Hùng ốm"), coordinator);
        entityManager.flush();
        entityManager.clear();
        assertThat(detail.getStatus()).isEqualTo(SurveyStatus.PENDING);
        assertThat(jdbc.queryForMap("SELECT status, survey_staff_id, assigned_by, assigned_at FROM booking_surveys WHERE id = ?", survey.getId()))
                .containsEntry("status", "PENDING").containsEntry("survey_staff_id", null)
                .containsEntry("assigned_by", null).containsEntry("assigned_at", null);
        assertError(() -> surveyManagementService.unassign(survey.getId(), null, coordinator), ErrorCode.ERR_SURVEY_INVALID_STATUS);
    }
}
