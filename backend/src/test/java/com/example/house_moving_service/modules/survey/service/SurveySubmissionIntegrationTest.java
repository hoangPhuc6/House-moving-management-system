package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.quotation.service.SurveyCompletionChecker;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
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

/**
 * Chốt kết quả khảo sát và hỏi "đủ căn cứ lập báo giá chưa" trên PostgreSQL thật, qua bean thật.
 * Khách lấy từ V2__seed.sql (lan.nguyen).
 */
@SpringBootTest
@Transactional
class SurveySubmissionIntegrationTest {

    @Autowired
    private SurveySubmissionService surveySubmissionService;
    @Autowired
    private SurveyCompletionChecker surveyCompletionChecker;
    @Autowired
    private BookingSurveyRepository bookingSurveyRepository;
    @Autowired
    private SurveyItemRepository surveyItemRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private Booking booking;
    private BookingSurvey survey;

    @BeforeEach
    void setUp() {
        Long customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
        booking = bookingRepository.saveAndFlush(Booking.builder()
                .bookingCode("BK-SURVEY-SUBMIT-01")
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .desiredStartAt(LocalDateTime.of(2030, 3, 10, 8, 0))
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .build());
        survey = bookingSurveyRepository.saveAndFlush(BookingSurvey.builder()
                .booking(booking).surveyMethod(SurveyMethod.PHOTO).status(SurveyStatus.PENDING).build());
    }

    @Test
    @DisplayName("Qua ảnh có đồ: checker true → markSubmitted chốt SUBMITTED, ghi nhật ký đơn; checker vẫn true")
    void testSubmitPhotoSurvey() {
        surveyItemRepository.saveAndFlush(SurveyItem.builder().survey(survey).itemName("Tủ lạnh").build());
        assertThat(surveyCompletionChecker.isLatestSurveyCompleted(booking.getId())).isTrue();

        surveySubmissionService.markSubmitted(survey.getId(), null);
        entityManager.flush();
        entityManager.clear();

        assertThat(bookingSurveyRepository.findById(survey.getId()).orElseThrow().getStatus()).isEqualTo(SurveyStatus.SUBMITTED);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM booking_audit_logs WHERE booking_id = ? AND action = 'SURVEY_SUBMITTED'",
                Integer.class, booking.getId())).isEqualTo(1);
        assertThat(surveyCompletionChecker.isLatestSurveyCompleted(booking.getId())).isTrue();
    }

    @Test
    @DisplayName("Chưa có đồ: checker false; markSubmitted → ERR_SURVEY_RESULT_INCOMPLETE, vẫn PENDING")
    void testSubmitWithoutItems() {
        assertThat(surveyCompletionChecker.isLatestSurveyCompleted(booking.getId())).isFalse();

        assertThatThrownBy(() -> surveySubmissionService.markSubmitted(survey.getId(), null))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_SURVEY_RESULT_INCOMPLETE);
        assertThat(bookingSurveyRepository.findById(survey.getId()).orElseThrow().getStatus()).isEqualTo(SurveyStatus.PENDING);
    }
}
