package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.survey.dto.response.CustomerSurveyResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyAttachment;
import com.example.house_moving_service.modules.survey.enums.AttachmentSource;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyAttachmentRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Khách xem khảo sát của đơn trên PostgreSQL thật, qua bean thật: chủ đơn xem được (kèm số ảnh, cờ thao tác), khách
 * khác bị chặn. Chủ đơn: lan.nguyen trong V2__seed.sql; khách khác tạo bằng SQL.
 */
@SpringBootTest
@Transactional
class CustomerSurveyIntegrationTest {

    @Autowired
    private CustomerSurveyService customerSurveyService;
    @Autowired
    private BookingSurveyRepository bookingSurveyRepository;
    @Autowired
    private SurveyAttachmentRepository surveyAttachmentRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private Booking booking;
    private Long ownerUserId;
    private Long otherUserId;

    @BeforeEach
    void setUp() {
        ownerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, ownerUserId);
        otherUserId = jdbc.queryForObject("""
                INSERT INTO users (email, password, full_name, phone_number, is_active, created_at)
                VALUES ('survey.other.customer@gmail.com', '$2a$10$dummyHashPassword123', 'Khách Khác', '0905555555', true, now())
                RETURNING id""", Long.class);
        jdbc.update("INSERT INTO customers (user_id, customer_code, created_at) VALUES (?, 'KH-SURVEY-OTHER', now())", otherUserId);
        booking = bookingRepository.saveAndFlush(Booking.builder()
                .bookingCode("BK-SURVEY-CUSTOMER-01")
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .desiredStartAt(LocalDateTime.of(2030, 3, 10, 8, 0))
                .contactName("Chị Lan")
                .contactPhone("0912345678")
                .build());
    }

    @Test
    @DisplayName("Chủ đơn xem khảo sát của đơn: có số ảnh, cờ gửi ảnh, không có ghi chú phân công")
    void testOwnerSeesSurveys() {
        BookingSurvey photo = bookingSurveyRepository.saveAndFlush(BookingSurvey.builder()
                .booking(booking).surveyMethod(SurveyMethod.PHOTO).status(SurveyStatus.PENDING)
                .assignNote("Ghi chú nội bộ").build());
        surveyAttachmentRepository.saveAndFlush(SurveyAttachment.builder().survey(photo)
                .fileUrl("surveys/1/1/a.jpg").source(AttachmentSource.CUSTOMER).build());
        entityManager.clear();

        List<CustomerSurveyResponse> result = customerSurveyService.getByBooking(booking.getId(), ownerUserId);

        assertThat(result).singleElement().satisfies(r -> {
            assertThat(r.getId()).isEqualTo(photo.getId());
            assertThat(r.getSurveyMethod()).isEqualTo(SurveyMethod.PHOTO);
            assertThat(r.getAttachmentCount()).isEqualTo(1);
            assertThat(r.isCanUploadPhotos()).isTrue();
            assertThat(r.isCanReschedule()).isFalse();
        });
        assertThat(CustomerSurveyResponse.class.getDeclaredFields())
                .extracting(java.lang.reflect.Field::getName).doesNotContain("assignNote", "note");
    }

    @Test
    @DisplayName("Khách khác xem khảo sát của đơn không phải của mình → ERR_BOOKING_FORBIDDEN")
    void testOtherCustomer_Forbidden() {
        bookingSurveyRepository.saveAndFlush(BookingSurvey.builder()
                .booking(booking).surveyMethod(SurveyMethod.PHOTO).status(SurveyStatus.PENDING).build());

        assertThatThrownBy(() -> customerSurveyService.getByBooking(booking.getId(), otherUserId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_FORBIDDEN);
    }
}
