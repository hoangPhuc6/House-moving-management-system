package com.example.house_moving_service.modules.survey.repository;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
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
 * Danh sách đồ (survey_items) trên PostgreSQL thật. Khách lấy từ V2__seed.sql (lan.nguyen); mỗi test tạo đơn và
 * 2 lần khảo sát của đơn đó.
 */
@SpringBootTest
@Transactional
class SurveyItemRepositoryTest {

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

    private BookingSurvey survey1;
    private BookingSurvey survey2;

    @BeforeEach
    void setUp() {
        Long customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
        Booking booking = bookingRepository.saveAndFlush(Booking.builder()
                .bookingCode("BK-SURVEY-ITEM-01")
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .desiredStartAt(LocalDateTime.of(2030, 3, 10, 8, 0))
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .build());
        survey1 = bookingSurveyRepository.saveAndFlush(BookingSurvey.builder()
                .booking(booking).surveyMethod(SurveyMethod.PHOTO).build());
        survey2 = bookingSurveyRepository.saveAndFlush(BookingSurvey.builder()
                .booking(booking).surveyMethod(SurveyMethod.PHOTO).build());
    }

    private SurveyItem item(BookingSurvey survey, String name) {
        return SurveyItem.builder().survey(survey).itemName(name).build();
    }

    @Test
    @DisplayName("Lưu món đồ đủ cột rồi đọc lại; tình trạng bốc / giao ghi được sau")
    void testSaveAndReload_AllFields() {
        SurveyItem saved = surveyItemRepository.saveAndFlush(SurveyItem.builder()
                .survey(survey1)
                .itemName("Tủ lạnh Samsung 2 cánh")
                .quantity(2)
                .isFragile(true)
                .disassemblyRequired(true)
                .note("Tháo cửa trước khi khiêng")
                .build());
        entityManager.clear();

        SurveyItem found = surveyItemRepository.findById(saved.getId()).orElseThrow();
        assertThat(found.getSurvey().getId()).isEqualTo(survey1.getId());
        assertThat(found.getItemName()).isEqualTo("Tủ lạnh Samsung 2 cánh");
        assertThat(found.getQuantity()).isEqualTo(2);
        assertThat(found.getIsFragile()).isTrue();
        assertThat(found.getDisassemblyRequired()).isTrue();
        assertThat(found.getNote()).isEqualTo("Tháo cửa trước khi khiêng");
        assertThat(found.getPickupCondition()).isNull();
        assertThat(found.getDropoffCondition()).isNull();

        found.setPickupCondition("Trầy nhẹ cánh trái");
        found.setDropoffCondition("Như lúc bốc");
        surveyItemRepository.saveAndFlush(found);

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT pickup_condition, dropoff_condition FROM survey_items WHERE id = ?", saved.getId());
        assertThat(row.get("pickup_condition")).isEqualTo("Trầy nhẹ cánh trái");
        assertThat(row.get("dropoff_condition")).isEqualTo("Như lúc bốc");
    }

    @Test
    @DisplayName("Chỉ có tên: số lượng mặc định 1, không dễ vỡ, không cần tháo lắp")
    void testSave_Defaults() {
        SurveyItem saved = surveyItemRepository.saveAndFlush(item(survey1, "Ghế nhựa"));
        entityManager.clear();

        SurveyItem found = surveyItemRepository.findById(saved.getId()).orElseThrow();
        assertThat(found.getQuantity()).isEqualTo(1);
        assertThat(found.getIsFragile()).isFalse();
        assertThat(found.getDisassemblyRequired()).isFalse();
    }

    @Test
    @DisplayName("Lấy theo lần khảo sát: đúng thứ tự ghi, đếm đúng, không lẫn đồ của lần khác")
    void testFindAndCountBySurvey() {
        SurveyItem bed = surveyItemRepository.save(item(survey1, "Giường"));
        SurveyItem sofa = surveyItemRepository.save(item(survey1, "Sofa"));
        SurveyItem other = surveyItemRepository.save(item(survey2, "Bàn học"));
        surveyItemRepository.flush();

        assertThat(surveyItemRepository.findAllBySurveyIdOrderByIdAsc(survey1.getId()))
                .extracting(SurveyItem::getItemName).containsExactly("Giường", "Sofa");
        assertThat(surveyItemRepository.countBySurveyId(survey1.getId())).isEqualTo(2);
        assertThat(surveyItemRepository.countBySurveyId(survey2.getId())).isEqualTo(1);

        assertThat(surveyItemRepository.findByIdAndSurveyId(sofa.getId(), survey1.getId())).isPresent();
        assertThat(surveyItemRepository.findByIdAndSurveyId(other.getId(), survey1.getId())).isEmpty();
        assertThat(bed.getId()).isLessThan(sofa.getId());
    }

    @Test
    @DisplayName("Thiếu tên món đồ vi phạm NOT NULL của item_name")
    void testMissingName_Violates() {
        assertThatThrownBy(() -> surveyItemRepository.saveAndFlush(SurveyItem.builder().survey(survey1).build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
