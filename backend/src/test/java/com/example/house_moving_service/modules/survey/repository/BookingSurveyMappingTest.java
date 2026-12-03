package com.example.house_moving_service.modules.survey.repository;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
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

/**
 * Entity BookingSurvey khớp bảng booking_surveys trên PostgreSQL thật: lưu rồi đọc lại các cột người phân, giờ phân,
 * ghi chú phân. Khách lấy từ V2__seed.sql (lan.nguyen); người phân tạo bằng SQL.
 */
@SpringBootTest
@Transactional
class BookingSurveyMappingTest {

    private static final LocalDateTime ASSIGNED_AT = LocalDateTime.of(2030, 3, 1, 9, 15);

    @Autowired
    private BookingSurveyRepository bookingSurveyRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private Booking booking;
    private Long dispatcherUserId;

    @BeforeEach
    void setUp() {
        Long customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
        dispatcherUserId = jdbc.queryForObject("""
                INSERT INTO users (email, password, full_name, phone_number, is_active, created_at)
                VALUES ('repo.test.dispatcher@housemoving.vn', '$2a$10$dummyHashPassword123', 'Điều Phối Test',
                        '0903333333', true, now())
                RETURNING id""", Long.class);
        booking = bookingRepository.saveAndFlush(Booking.builder()
                .bookingCode("BK-SURVEY-MAP-01")
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .desiredStartAt(LocalDateTime.of(2030, 3, 10, 8, 0))
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .build());
    }

    @Test
    @DisplayName("Lưu khảo sát qua ảnh (không ngày, không khung giờ) kèm người phân, giờ phân, ghi chú phân rồi đọc lại đủ")
    void testSaveAndReload_AssignFields() {
        BookingSurvey saved = bookingSurveyRepository.saveAndFlush(BookingSurvey.builder()
                .booking(booking)
                .surveyMethod(SurveyMethod.PHOTO)
                .assignedBy(dispatcherUserId)
                .assignedAt(ASSIGNED_AT)
                .assignNote("Xem kỹ ảnh tủ lạnh")
                .build());
        entityManager.clear();

        BookingSurvey found = bookingSurveyRepository.findById(saved.getId()).orElseThrow();
        assertThat(found.getBooking().getId()).isEqualTo(booking.getId());
        assertThat(found.getSurveyMethod()).isEqualTo(SurveyMethod.PHOTO);
        assertThat(found.getStatus()).isEqualTo(SurveyStatus.PENDING);
        assertThat(found.getSurveyDate()).isNull();
        assertThat(found.getTimeSlot()).isNull();
        assertThat(found.getAssignedBy()).isEqualTo(dispatcherUserId);
        assertThat(found.getAssignedAt()).isEqualTo(ASSIGNED_AT);
        assertThat(found.getAssignNote()).isEqualTo("Xem kỹ ảnh tủ lạnh");
        assertThat(found.getCreatedAt()).isNotNull();

        // Giá trị enum ghi xuống cột varchar đúng tên mới
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT survey_method, status, assigned_by, assign_note FROM booking_surveys WHERE id = ?", saved.getId());
        assertThat(row.get("survey_method")).isEqualTo("PHOTO");
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(((Number) row.get("assigned_by")).longValue()).isEqualTo(dispatcherUserId);
        assertThat(row.get("assign_note")).isEqualTo("Xem kỹ ảnh tủ lạnh");
    }

    @Test
    @DisplayName("Chưa phân người: assigned_by, assigned_at, assign_note để trống")
    void testSave_NotAssigned() {
        BookingSurvey saved = bookingSurveyRepository.saveAndFlush(BookingSurvey.builder()
                .booking(booking)
                .surveyMethod(SurveyMethod.VIDEO_CALL)
                .build());
        entityManager.clear();

        BookingSurvey found = bookingSurveyRepository.findById(saved.getId()).orElseThrow();
        assertThat(found.getAssignedBy()).isNull();
        assertThat(found.getAssignedAt()).isNull();
        assertThat(found.getAssignNote()).isNull();
        assertThat(found.getSurveyStaffId()).isNull();
        assertThat(found.getSurveyorUserId()).isNull();
    }
}
