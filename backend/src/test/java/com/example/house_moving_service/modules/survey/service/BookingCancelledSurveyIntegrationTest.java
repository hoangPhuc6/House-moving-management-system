package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.inventory.service.impl.BookingCancelledInventoryListener;
import com.example.house_moving_service.modules.scheduling.service.impl.BookingCancelledMovingListener;
import com.example.house_moving_service.modules.quotation.service.QuotationDraftService;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

/**
 * Đơn bị hủy trên PostgreSQL thật: phát BookingCancelledEvent như phần đặt đơn làm, phần khảo sát hủy lần khảo sát đang mở
 * và giữ nguyên lần đã nộp. Phần báo giá giả lập (chỉ kiểm có được gọi); bên nghe của kho, xếp lịch giả lập.
 * Khách lấy từ V2__seed.sql (lan.nguyen).
 */
@SpringBootTest
@Transactional
class BookingCancelledSurveyIntegrationTest {

    @Autowired
    private ApplicationEventPublisher eventPublisher;
    @Autowired
    private BookingSurveyRepository bookingSurveyRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    @MockitoBean
    private QuotationDraftService quotationDraftService;
    // Bên nghe của phần kho và xếp lịch còn theo schema cũ: giả lập để chỉ kiểm phần khảo sát
    @MockitoBean
    private BookingCancelledInventoryListener bookingCancelledInventoryListener;
    @MockitoBean
    private BookingCancelledMovingListener bookingCancelledMovingListener;

    private Booking booking;

    @BeforeEach
    void setUp() {
        Long customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
        booking = bookingRepository.saveAndFlush(Booking.builder()
                .bookingCode("BK-SURVEY-CANCEL-01")
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .desiredStartAt(LocalDateTime.of(2030, 3, 10, 8, 0))
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .build());
    }

    private BookingSurvey save(SurveyStatus status) {
        return bookingSurveyRepository.saveAndFlush(BookingSurvey.builder()
                .booking(booking).surveyMethod(SurveyMethod.PHOTO).status(status).build());
    }

    private SurveyStatus statusOf(BookingSurvey survey) {
        return SurveyStatus.valueOf(jdbc.queryForObject("SELECT status FROM booking_surveys WHERE id = ?", String.class, survey.getId()));
    }

    @Test
    @DisplayName("Hủy đơn: lần đang mở (PENDING) → CANCELLED, lần đã nộp trước đó giữ SUBMITTED; nhật ký SURVEY_CANCELLED; báo giá đang mở hết hiệu lực")
    void testCancelBooking_CancelsOpenSurveyOnly() {
        BookingSurvey submitted = save(SurveyStatus.SUBMITTED);
        BookingSurvey open = save(SurveyStatus.PENDING);

        eventPublisher.publishEvent(new BookingCancelledEvent(booking.getId(), null, "Khách đổi ý"));
        entityManager.flush();

        assertThat(statusOf(open)).isEqualTo(SurveyStatus.CANCELLED);
        assertThat(statusOf(submitted)).isEqualTo(SurveyStatus.SUBMITTED);
        assertThat(jdbc.queryForObject("SELECT detail FROM booking_audit_logs WHERE booking_id = ? AND action = 'SURVEY_CANCELLED'",
                String.class, booking.getId())).isEqualTo("Lịch #" + open.getId() + ": Đơn hàng bị hủy: Khách đổi ý");
        verify(quotationDraftService).expireOpenQuotations(booking.getId(), "Đơn hàng bị hủy: Khách đổi ý");
    }

    @Test
    @DisplayName("Hủy đơn: lần ASSIGNED → CANCELLED")
    void testCancelBooking_AssignedSurvey() {
        BookingSurvey assigned = save(SurveyStatus.ASSIGNED);

        eventPublisher.publishEvent(new BookingCancelledEvent(booking.getId(), null, null));
        entityManager.flush();

        assertThat(statusOf(assigned)).isEqualTo(SurveyStatus.CANCELLED);
    }

    @Test
    @DisplayName("Hủy đơn chỉ có lần đã nộp → không đổi khảo sát, không ghi nhật ký khảo sát")
    void testCancelBooking_OnlySubmitted() {
        BookingSurvey submitted = save(SurveyStatus.SUBMITTED);

        eventPublisher.publishEvent(new BookingCancelledEvent(booking.getId(), null, "Khách đổi ý"));
        entityManager.flush();

        assertThat(statusOf(submitted)).isEqualTo(SurveyStatus.SUBMITTED);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM booking_audit_logs WHERE booking_id = ? AND action = 'SURVEY_CANCELLED'",
                Integer.class, booking.getId())).isZero();
    }
}
