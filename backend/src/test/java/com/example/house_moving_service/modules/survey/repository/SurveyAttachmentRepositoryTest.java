package com.example.house_moving_service.modules.survey.repository;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyAttachment;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.modules.survey.enums.AttachmentSource;
import com.example.house_moving_service.modules.survey.enums.AttachmentStage;
import com.example.house_moving_service.modules.survey.enums.AttachmentType;
import com.example.house_moving_service.modules.survey.enums.PhotoCategory;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tệp đính kèm khảo sát (survey_attachments) trên PostgreSQL thật: các cột mới và ảnh gắn vào một món đồ.
 * Khách lấy từ V2__seed.sql (lan.nguyen).
 */
@SpringBootTest
@Transactional
class SurveyAttachmentRepositoryTest {

    @Autowired
    private SurveyAttachmentRepository surveyAttachmentRepository;
    @Autowired
    private SurveyItemRepository surveyItemRepository;
    @Autowired
    private BookingSurveyRepository bookingSurveyRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private BookingSurvey survey;
    private SurveyItem fridge;

    @BeforeEach
    void setUp() {
        Long customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
        Booking booking = bookingRepository.saveAndFlush(Booking.builder()
                .bookingCode("BK-SURVEY-ATT-01")
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .desiredStartAt(LocalDateTime.of(2030, 3, 10, 8, 0))
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .build());
        survey = bookingSurveyRepository.saveAndFlush(BookingSurvey.builder()
                .booking(booking).surveyMethod(SurveyMethod.PHOTO).build());
        fridge = surveyItemRepository.saveAndFlush(SurveyItem.builder().survey(survey).itemName("Tủ lạnh").build());
    }

    private SurveyAttachment attachment(String key, SurveyItem item, AttachmentSource source) {
        return SurveyAttachment.builder().survey(survey).surveyItem(item).fileUrl(key).source(source).build();
    }

    @Test
    @DisplayName("Ảnh gắn vào một món đồ: lưu đủ cột mới rồi đọc lại")
    void testSaveAndReload_LinkedToItem() {
        SurveyAttachment saved = surveyAttachmentRepository.saveAndFlush(SurveyAttachment.builder()
                .survey(survey)
                .surveyItem(fridge)
                .fileUrl("surveys/1/1/fridge.jpg")
                .fileType(AttachmentType.IMAGE)
                .category(PhotoCategory.BIG)
                .stage(AttachmentStage.SURVEY)
                .subject("Tủ lạnh - mặt trước")
                .source(AttachmentSource.CUSTOMER)
                .build());
        entityManager.clear();

        SurveyAttachment found = surveyAttachmentRepository.findById(saved.getId()).orElseThrow();
        assertThat(found.getSurvey().getId()).isEqualTo(survey.getId());
        assertThat(found.getSurveyItem().getId()).isEqualTo(fridge.getId());
        assertThat(found.getCategory()).isEqualTo(PhotoCategory.BIG);
        assertThat(found.getStage()).isEqualTo(AttachmentStage.SURVEY);
        assertThat(found.getSubject()).isEqualTo("Tủ lạnh - mặt trước");
        assertThat(found.getSource()).isEqualTo(AttachmentSource.CUSTOMER);
        assertThat(found.getCreatedAt()).isNotNull();

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT survey_item_id, category, stage, source FROM survey_attachments WHERE id = ?", saved.getId());
        assertThat(((Number) row.get("survey_item_id")).intValue()).isEqualTo(fridge.getId());
        assertThat(row.get("category")).isEqualTo("BIG");
        assertThat(row.get("stage")).isEqualTo("SURVEY");
        assertThat(row.get("source")).isEqualTo("CUSTOMER");
    }

    @Test
    @DisplayName("Ảnh chung không gắn món đồ: loại ảnh mặc định OTHER, giai đoạn mặc định SURVEY, loại tệp IMAGE")
    void testSave_GeneralPhoto_Defaults() {
        SurveyAttachment saved = surveyAttachmentRepository.saveAndFlush(
                attachment("surveys/1/1/room.jpg", null, AttachmentSource.SURVEYOR));
        entityManager.clear();

        SurveyAttachment found = surveyAttachmentRepository.findById(saved.getId()).orElseThrow();
        assertThat(found.getSurveyItem()).isNull();
        assertThat(found.getCategory()).isEqualTo(PhotoCategory.OTHER);
        assertThat(found.getStage()).isEqualTo(AttachmentStage.SURVEY);
        assertThat(found.getFileType()).isEqualTo(AttachmentType.IMAGE);
        assertThat(found.getSubject()).isNull();
    }

    @Test
    @DisplayName("Lấy ảnh theo món đồ: chỉ ảnh của món đó; lấy theo lần khảo sát: mọi ảnh")
    void testFindByItem() {
        surveyAttachmentRepository.save(attachment("surveys/1/1/a.jpg", fridge, AttachmentSource.CUSTOMER));
        surveyAttachmentRepository.save(attachment("surveys/1/1/b.jpg", fridge, AttachmentSource.SURVEYOR));
        surveyAttachmentRepository.save(attachment("surveys/1/1/c.jpg", null, AttachmentSource.SURVEYOR));
        surveyAttachmentRepository.flush();

        assertThat(surveyAttachmentRepository.findAllBySurveyItemIdOrderByCreatedAtAsc(fridge.getId()))
                .extracting(SurveyAttachment::getFileUrl).containsExactlyInAnyOrder("surveys/1/1/a.jpg", "surveys/1/1/b.jpg");
        assertThat(surveyAttachmentRepository.findAllBySurveyIdOrderByCreatedAtAsc(survey.getId())).hasSize(3);
    }

    @Test
    @DisplayName("Thiếu người tải (source) vi phạm NOT NULL")
    void testMissingSource_Violates() {
        assertThatThrownBy(() -> surveyAttachmentRepository.saveAndFlush(attachment("surveys/1/1/x.jpg", null, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
