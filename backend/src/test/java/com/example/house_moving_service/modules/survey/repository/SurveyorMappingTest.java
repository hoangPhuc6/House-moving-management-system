package com.example.house_moving_service.modules.survey.repository;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Người khảo sát trên PostgreSQL thật: cột survey_staff_id lưu staff.id (khóa ngoại tới staff), còn API và truy vấn
 * dùng users.id. Tài khoản mẫu trong V2__seed.sql: hung.tv (NV-014) và thinh.nd (NV-015), đều STAFF có hồ sơ staff.
 */
@SpringBootTest
@Transactional
class SurveyorMappingTest {

    private static final LocalDate DAY = LocalDate.of(2030, 3, 5);

    @Autowired
    private BookingSurveyRepository bookingSurveyRepository;
    @Autowired
    private SurveyTimeSlotRepository surveyTimeSlotRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private Booking booking;
    private Long hungUserId;
    private Integer hungStaffId;
    private Long thinhUserId;
    private SurveyTimeSlot morning;

    @BeforeEach
    void setUp() {
        hungUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'hung.tv@moveflow.vn'", Long.class);
        hungStaffId = jdbc.queryForObject("SELECT id FROM staff WHERE user_id = ?", Integer.class, hungUserId);
        thinhUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'thinh.nd@moveflow.vn'", Long.class);
        morning = surveyTimeSlotRepository.findAllByOrderByStartTimeAsc().get(0);

        Long customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
        booking = bookingRepository.saveAndFlush(Booking.builder()
                .bookingCode("BK-SURVEYOR-01")
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .desiredStartAt(LocalDateTime.of(2030, 3, 10, 8, 0))
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .build());
    }

    // Lưu lịch ASSIGNED của hung.tv như phần phân người làm: tra hồ sơ staff theo users.id rồi gán
    private BookingSurvey saveAssignedToHung() {
        BookingSurveyRepository.SurveyorView surveyor = bookingSurveyRepository.findSurveyorByUserId(hungUserId).orElseThrow();
        BookingSurvey survey = BookingSurvey.builder()
                .booking(booking).surveyMethod(SurveyMethod.ON_SITE).status(SurveyStatus.ASSIGNED)
                .surveyDate(DAY).timeSlot(morning).build();
        survey.assignSurveyor(surveyor.getStaffId(), hungUserId, surveyor.getFullName(), surveyor.getStaffCode());
        BookingSurvey saved = bookingSurveyRepository.saveAndFlush(survey);
        entityManager.clear();
        return saved;
    }

    @Test
    @DisplayName("findSurveyorByUserId: trả staff.id, họ tên, mã của hồ sơ staff; người không có hồ sơ staff → rỗng")
    void testFindSurveyorByUserId() {
        BookingSurveyRepository.SurveyorView hung = bookingSurveyRepository.findSurveyorByUserId(hungUserId).orElseThrow();
        assertThat(hung.getStaffId()).isEqualTo(hungStaffId);
        assertThat(hung.getStaffCode()).isEqualTo("NV-014");
        assertThat(hung.getFullName()).isEqualTo("Trần Văn Hùng");

        Long coordinator = jdbc.queryForObject("SELECT id FROM users WHERE email = 'chau.lm@moveflow.vn'", Long.class);
        assertThat(bookingSurveyRepository.findSurveyorByUserId(coordinator)).isEmpty();
    }

    @Test
    @DisplayName("Cột survey_staff_id lưu staff.id; đọc lại có users.id, họ tên, mã của người khảo sát")
    void testColumnStoresStaffId_ReadBackUserId() {
        BookingSurvey saved = saveAssignedToHung();

        Integer column = jdbc.queryForObject("SELECT survey_staff_id FROM booking_surveys WHERE id = ?", Integer.class, saved.getId());
        assertThat(column).isEqualTo(hungStaffId);

        BookingSurvey found = bookingSurveyRepository.findById(saved.getId()).orElseThrow();
        assertThat(found.getSurveyStaffId()).isEqualTo(hungStaffId);
        assertThat(found.getSurveyorUserId()).isEqualTo(hungUserId);
        assertThat(found.getSurveyorName()).isEqualTo("Trần Văn Hùng");
        assertThat(found.getSurveyorCode()).isEqualTo("NV-014");
        assertThat(found.hasSurveyor()).isTrue();
    }

    @Test
    @DisplayName("Kiểm trùng lịch và lịch theo người dùng users.id: đúng người thì thấy, người khác thì không")
    void testQueriesByUserId() {
        BookingSurvey saved = saveAssignedToHung();

        assertThat(bookingSurveyRepository.existsSurveySlotConflict(hungUserId, DAY, morning.getId(),
                SurveyStatus.OCCUPYING_SLOT, null)).isTrue();
        assertThat(bookingSurveyRepository.existsSurveySlotConflict(hungUserId, DAY, morning.getId(),
                SurveyStatus.OCCUPYING_SLOT, saved.getId())).isFalse();
        assertThat(bookingSurveyRepository.existsSurveySlotConflict(thinhUserId, DAY, morning.getId(),
                SurveyStatus.OCCUPYING_SLOT, null)).isFalse();

        assertThat(bookingSurveyRepository.findByStaffAndDateRange(hungUserId, DAY, DAY, EnumSet.allOf(SurveyStatus.class)))
                .extracting(BookingSurvey::getId).containsExactly(saved.getId());
        assertThat(bookingSurveyRepository.findByStaffAndDateRange(thinhUserId, DAY, DAY, EnumSet.allOf(SurveyStatus.class)))
                .isEmpty();
    }
}
