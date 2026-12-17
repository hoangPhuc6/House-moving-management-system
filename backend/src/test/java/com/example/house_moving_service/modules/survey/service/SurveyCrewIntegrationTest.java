package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.modules.survey.enums.AttachmentStage;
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
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Hàm cho phần vận chuyển trên PostgreSQL thật: tình trạng đồ ghi vào lần đã nộp gần nhất của đơn.
 * Khách lấy từ V2__seed.sql (lan.nguyen).
 */
@SpringBootTest
@Transactional
class SurveyCrewIntegrationTest {

    @Autowired
    private SurveyCrewService surveyCrewService;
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

    private SurveyItem oldFridge;
    private SurveyItem fridge;
    private Integer bookingId;

    @BeforeEach
    void setUp() {
        Long customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
        Booking booking = bookingRepository.saveAndFlush(Booking.builder()
                .bookingCode("BK-SURVEY-CREW-01")
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.QUOTED_PENDING_SCHEDULE)
                .desiredStartAt(LocalDateTime.of(2030, 3, 10, 8, 0))
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .build());
        bookingId = booking.getId();
        // Lần nộp trước (đã bị khảo sát lại) và lần nộp sau: căn cứ của báo giá khách cọc là lần sau
        BookingSurvey first = bookingSurveyRepository.saveAndFlush(BookingSurvey.builder()
                .booking(booking).surveyMethod(SurveyMethod.PHOTO).status(SurveyStatus.SUBMITTED).build());
        oldFridge = surveyItemRepository.saveAndFlush(SurveyItem.builder().survey(first).itemName("Tủ lạnh").build());
        jdbc.update("UPDATE booking_surveys SET created_at = created_at - interval '1 day' WHERE id = ?", first.getId());
        BookingSurvey second = bookingSurveyRepository.saveAndFlush(BookingSurvey.builder()
                .booking(booking).surveyMethod(SurveyMethod.PHOTO).status(SurveyStatus.SUBMITTED).build());
        fridge = surveyItemRepository.saveAndFlush(SurveyItem.builder().survey(second).itemName("Tủ lạnh").build());
        entityManager.clear();
    }

    @Test
    @DisplayName("Ghi tình trạng lúc bốc, sau khi giao vào món đồ của lần đã nộp gần nhất; đọc lại danh sách có tình trạng")
    void testRecordConditions() {
        surveyCrewService.recordCondition(bookingId, fridge.getId(), AttachmentStage.PICKUP, "Trầy nhẹ cánh trái", 1L);
        surveyCrewService.recordCondition(bookingId, fridge.getId(), AttachmentStage.DROPOFF, "Như lúc bốc", 1L);
        entityManager.clear();

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT pickup_condition, dropoff_condition FROM survey_items WHERE id = ?", fridge.getId());
        assertThat(row.get("pickup_condition")).isEqualTo("Trầy nhẹ cánh trái");
        assertThat(row.get("dropoff_condition")).isEqualTo("Như lúc bốc");
        assertThat(surveyCrewService.getItemsForMoving(bookingId))
                .extracting(SurveyItemResponse::getId).containsExactly(fridge.getId());
    }

    @Test
    @DisplayName("Món đồ của lần nộp cũ hơn → ERR_SURVEY_ITEM_NOT_FOUND, không ghi")
    void testItemOfOlderSubmittedSurvey_Rejected() {
        assertThatThrownBy(() -> surveyCrewService.recordCondition(bookingId, oldFridge.getId(), AttachmentStage.PICKUP, "x", 1L))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_SURVEY_ITEM_NOT_FOUND);
        assertThat(jdbc.queryForObject("SELECT pickup_condition FROM survey_items WHERE id = ?", String.class, oldFridge.getId()))
                .isNull();
    }
}
