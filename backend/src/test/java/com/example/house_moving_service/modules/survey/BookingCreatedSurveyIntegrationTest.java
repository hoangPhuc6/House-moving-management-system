package com.example.house_moving_service.modules.survey;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.event.BookingCreatedEvent;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Đặt đơn trọn gói trên PostgreSQL thật: trong một transaction lưu đơn rồi phát BookingCreatedEvent như phần đặt đơn
 * làm; phần khảo sát tạo lần khảo sát đầu tiên trong cùng transaction. Không dùng @Transactional để kiểm được
 * "lịch sai thì đơn không được lưu"; đơn tạo ra tự xóa sau test.
 * Chưa đi qua BookingService.createBooking: entity Customer (phần tài khoản) còn theo schema cũ nên đọc khách lỗi
 * trên DB mới. Khách: lan.nguyen trong V2__seed.sql.
 */
@SpringBootTest
class BookingCreatedSurveyIntegrationTest {

    private static final String CONTACT_PHONE = "0911222333";

    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private ApplicationEventPublisher eventPublisher;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private JdbcTemplate jdbc;

    private final List<Integer> createdBookingIds = new ArrayList<>();
    private Long customerId;
    private Integer morningSlotId;
    private LocalDate surveyDay;

    @BeforeEach
    void setUp() {
        Long customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
        morningSlotId = jdbc.queryForObject("SELECT id FROM survey_time_slots WHERE label = 'Sáng'", Integer.class);
        surveyDay = LocalDate.now().plusDays(3);
    }

    @AfterEach
    void cleanUp() {
        for (Integer id : createdBookingIds) {
            jdbc.update("DELETE FROM booking_surveys WHERE booking_id = ?", id);
            jdbc.update("DELETE FROM bookings WHERE id = ?", id);
        }
    }

    // Lưu đơn trọn gói rồi phát event trong cùng một transaction (như đặt đơn)
    private Integer placeBooking(String code, SurveyMethod method, LocalDate date, Integer slotId) {
        return transactionTemplate.execute(status -> {
            Booking booking = bookingRepository.saveAndFlush(Booking.builder()
                    .bookingCode(code)
                    .customer(entityManager.getReference(Customer.class, customerId))
                    .serviceMode(ServiceMode.FULL_PACKAGE)
                    .status(BookingStatus.NEW_PENDING_SURVEY)
                    .desiredStartAt(LocalDate.now().plusDays(10).atTime(8, 0))
                    .contactName("Test khảo sát lúc đặt đơn")
                    .contactPhone(CONTACT_PHONE)
                    .build());
            createdBookingIds.add(booking.getId());
            eventPublisher.publishEvent(BookingCreatedEvent.builder()
                    .bookingId(booking.getId()).customerUserId(1L).serviceMode(ServiceMode.FULL_PACKAGE)
                    .desiredStartAt(booking.getDesiredStartAt())
                    .surveyMethod(method).surveyDate(date).surveyTimeSlotId(slotId).build());
            return booking.getId();
        });
    }

    private int countBookingsWithCode(String code) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM bookings WHERE booking_code = ?", Integer.class, code);
    }

    @Test
    @DisplayName("Gọi video có ngày + khung giờ → 1 lần khảo sát PENDING đúng hình thức, ngày, khung giờ, chưa có người")
    void testVideoCall_SurveyCreated() {
        Integer bookingId = placeBooking("BK-SV-NEW-01", SurveyMethod.VIDEO_CALL, surveyDay, morningSlotId);

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT survey_method, status, survey_date, survey_time_slot_id, survey_staff_id FROM booking_surveys WHERE booking_id = ?",
                bookingId);
        assertThat(rows).hasSize(1);
        Map<String, Object> row = rows.get(0);
        assertThat(row.get("survey_method")).isEqualTo("VIDEO_CALL");
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(((java.sql.Date) row.get("survey_date")).toLocalDate()).isEqualTo(surveyDay);
        assertThat(((Number) row.get("survey_time_slot_id")).intValue()).isEqualTo(morningSlotId);
        assertThat(row.get("survey_staff_id")).isNull();
    }

    @Test
    @DisplayName("Qua ảnh → lần khảo sát PENDING không có ngày, khung giờ (bỏ qua nếu khách gửi kèm)")
    void testPhoto_NoSchedule() {
        Integer bookingId = placeBooking("BK-SV-NEW-02", SurveyMethod.PHOTO, surveyDay, morningSlotId);

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT survey_method, status, survey_date, survey_time_slot_id FROM booking_surveys WHERE booking_id = ?", bookingId);
        assertThat(row.get("survey_method")).isEqualTo("PHOTO");
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("survey_date")).isNull();
        assertThat(row.get("survey_time_slot_id")).isNull();
    }

    @Test
    @DisplayName("Không có hình thức khảo sát (chỉ thuê xe) → không tạo khảo sát")
    void testNoSurveyMethod_NoSurvey() {
        Integer bookingId = placeBooking("BK-SV-NEW-03", null, null, null);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM booking_surveys WHERE booking_id = ?", Integer.class, bookingId))
                .isZero();
    }

    @Test
    @DisplayName("Khung giờ không tồn tại → lỗi, đơn không được lưu")
    void testInvalidSlot_BookingNotSaved() {
        assertThatThrownBy(() -> placeBooking("BK-SV-NEW-04", SurveyMethod.ON_SITE, surveyDay, 999_999))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.ERR_SURVEY_TIME_SLOT_NOT_FOUND);

        assertThat(countBookingsWithCode("BK-SV-NEW-04")).isZero();
    }

    @Test
    @DisplayName("Gọi video thiếu ngày / khung giờ → ERR_SURVEY_INVALID_DATE, đơn không được lưu")
    void testVideoCallWithoutSchedule_BookingNotSaved() {
        assertThatThrownBy(() -> placeBooking("BK-SV-NEW-05", SurveyMethod.VIDEO_CALL, null, null))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.ERR_SURVEY_INVALID_DATE);

        assertThat(countBookingsWithCode("BK-SV-NEW-05")).isZero();
    }
}
