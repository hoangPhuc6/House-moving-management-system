package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.survey.SurveyDbFixture;
import com.example.house_moving_service.modules.survey.dto.request.UnassignSurveyorRequest;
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

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Điều phối gỡ người khảo sát. PostgreSQL thật, rollback sau mỗi test. */
@SpringBootTest
@Transactional
class SurveyMethodAndUnassignIntegrationTest {

    @Autowired private SurveyManagementService surveyManagementService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingRouteRepository bookingRouteRepository;
    @Autowired private BookingSurveyRepository bookingSurveyRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    private SurveyDbFixture fixture;
    private Booking booking;

    @BeforeEach
    void setUp() {
        fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository, bookingSurveyRepository);
        booking = fixture.booking("BK-SVM-01", LocalDateTime.of(2028, 3, 1, 8, 0));
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(expected);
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
