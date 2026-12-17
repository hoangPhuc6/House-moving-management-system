package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveySnapshot;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyAttachment;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.modules.survey.enums.AttachmentSource;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyAttachmentRepository;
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

/**
 * Đọc kết quả khảo sát cho phần báo giá trên PostgreSQL thật, qua bean thật. Khách lấy từ V2__seed.sql (lan.nguyen);
 * người khảo sát hung.tv (STAFF có hồ sơ staff).
 */
@SpringBootTest
@Transactional
class SurveyLookupIntegrationTest {

    @Autowired
    private SurveyLookupService surveyLookupService;
    @Autowired
    private BookingSurveyRepository bookingSurveyRepository;
    @Autowired
    private SurveyItemRepository surveyItemRepository;
    @Autowired
    private SurveyAttachmentRepository surveyAttachmentRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private Booking booking;
    private Long hungUserId;

    @BeforeEach
    void setUp() {
        Long customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
        hungUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'hung.tv@moveflow.vn'", Long.class);
        booking = bookingRepository.saveAndFlush(Booking.builder()
                .bookingCode("BK-SURVEY-LOOKUP-01")
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .desiredStartAt(LocalDateTime.of(2030, 3, 10, 8, 0))
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .build());
    }

    private BookingSurvey save(SurveyStatus status) {
        BookingSurvey survey = BookingSurvey.builder().booking(booking).surveyMethod(SurveyMethod.PHOTO).status(status).build();
        if (status != SurveyStatus.PENDING) {
            BookingSurveyRepository.SurveyorView surveyor = bookingSurveyRepository.findSurveyorByUserId(hungUserId).orElseThrow();
            survey.assignSurveyor(surveyor.getStaffId(), hungUserId, surveyor.getFullName(), surveyor.getStaffCode());
        }
        return bookingSurveyRepository.saveAndFlush(survey);
    }

    @Test
    @DisplayName("Lần đã nộp và lần mới: đọc lần mới nhất, lần đã nộp gần nhất, đồ và ảnh của lần đã nộp")
    void testLookup() {
        BookingSurvey submitted = save(SurveyStatus.SUBMITTED);
        surveyItemRepository.saveAndFlush(SurveyItem.builder().survey(submitted).itemName("Tủ lạnh").quantity(1).build());
        surveyItemRepository.saveAndFlush(SurveyItem.builder().survey(submitted).itemName("Sofa").quantity(2).build());
        surveyAttachmentRepository.saveAndFlush(SurveyAttachment.builder().survey(submitted)
                .fileUrl("surveys/1/1/a.jpg").source(AttachmentSource.CUSTOMER).build());
        BookingSurvey resurvey = save(SurveyStatus.PENDING);
        entityManager.clear();

        SurveySnapshot latest = surveyLookupService.findLatestSurvey(booking.getId()).orElseThrow();
        assertThat(latest.id()).isEqualTo(resurvey.getId());
        assertThat(latest.status()).isEqualTo(SurveyStatus.PENDING);
        assertThat(latest.itemCount()).isZero();

        SurveySnapshot basis = surveyLookupService.findLatestSubmittedSurvey(booking.getId()).orElseThrow();
        assertThat(basis.id()).isEqualTo(submitted.getId());
        assertThat(basis.surveyorUserId()).isEqualTo(hungUserId);
        assertThat(basis.surveyorName()).isEqualTo("Trần Văn Hùng");
        assertThat(basis.itemCount()).isEqualTo(2);

        assertThat(surveyLookupService.getItems(submitted.getId()))
                .extracting(SurveyItemResponse::getItemName).containsExactly("Tủ lạnh", "Sofa");
        assertThat(surveyLookupService.getAttachments(submitted.getId())).hasSize(1);
    }

    @Test
    @DisplayName("Đơn chưa có lần khảo sát nào → rỗng")
    void testNoSurvey() {
        assertThat(surveyLookupService.findLatestSurvey(booking.getId())).isEmpty();
        assertThat(surveyLookupService.findLatestSubmittedSurvey(booking.getId())).isEmpty();
    }
}
