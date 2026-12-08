package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.quotation.dto.request.CreateQuoteRequest;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.service.QuoteService;
import com.example.house_moving_service.modules.survey.SurveyDbFixture;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Người khảo sát gửi báo giá trên PostgreSQL thật, qua bean thật của phần khảo sát và phần báo giá: lần khảo sát được
 * chốt SUBMITTED cùng lúc, quotations.survey_id ghi theo lần đó; nhân viên khác không gửi được. Kèm xem ngày còn xe
 * và người (chỉ phần kiểm quyền, khoảng ngày: số liệu xe / người do phần xếp lịch tính, truy vấn của phần đó còn theo
 * schema cũ nên chưa chạy được trên DB thật; phần gom theo ngày có unit test). Seed: xem SurveyDbFixture.
 * Rollback sau mỗi test.
 */
@SpringBootTest
@Transactional
class SurveyQuoteFlowIntegrationTest {

    @Autowired private QuoteService quoteService;
    @Autowired private SurveyResourceAvailabilityService availabilityService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingRouteRepository bookingRouteRepository;
    @Autowired private BookingSurveyRepository bookingSurveyRepository;
    @Autowired private SurveyItemRepository surveyItemRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    private SurveyDbFixture fixture;
    private Booking booking;
    private BookingSurvey survey;
    private Long hung;

    @BeforeEach
    void setUp() {
        fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository,
                bookingSurveyRepository);
        hung = fixture.userId(SurveyDbFixture.HUNG);
        booking = fixture.booking("BK-SV-QUOTE-01", LocalDateTime.of(2030, 3, 1, 8, 0));
        jdbc.update("""
                UPDATE booking_routes SET estimated_distance_km = 14.30, depot_to_pickup_km = 6.20,
                       depot_to_dropoff_km = 12.60 WHERE booking_id = ?""", booking.getId());
        survey = fixture.survey(booking, SurveyMethod.ON_SITE, SurveyStatus.ASSIGNED, LocalDate.of(2030, 2, 20),
                null, SurveyDbFixture.HUNG);
        surveyItemRepository.saveAndFlush(SurveyItem.builder().survey(survey).itemName("Tủ lạnh").build());
        // Lộ trình vừa sửa km bằng SQL: bỏ bản cũ trong persistence context để phần báo giá đọc lại
        entityManager.clear();
    }

    private CreateQuoteRequest request() {
        Integer vehicleTypeId = jdbc.queryForObject("SELECT id FROM vehicle_types WHERE capacity_tons = 2.00", Integer.class);
        return CreateQuoteRequest.builder()
                .vehicles(List.of(new CreateQuoteRequest.VehicleLine(vehicleTypeId, 1)))
                .workers(3)
                .estimatedHours(new BigDecimal("5"))
                .floorsFrom(0).floorsTo(5)
                .build();
    }

    @Test
    @DisplayName("Người khảo sát gửi báo giá → khảo sát SUBMITTED, quotations.survey_id = lần đó, đơn SURVEYED_PENDING_CONFIRM")
    void surveyorSendsQuote_SubmitsSurvey() {
        QuotationResponse quote = quoteService.createQuote(booking.getId(), request(), hung);
        entityManager.flush();

        assertThat(jdbc.queryForObject("SELECT status FROM booking_surveys WHERE id = ?", String.class, survey.getId()))
                .isEqualTo("SUBMITTED");
        assertThat(jdbc.queryForObject("SELECT survey_id FROM quotations WHERE id = ?", Integer.class, quote.getId()))
                .isEqualTo(survey.getId());
        assertThat(jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, booking.getId()))
                .isEqualTo("SURVEYED_PENDING_CONFIRM");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM booking_audit_logs WHERE booking_id = ? AND action = 'SURVEY_SUBMITTED'",
                Integer.class, booking.getId())).isEqualTo(1);

        // Báo giá lại: lần khảo sát đã SUBMITTED giữ nguyên, bản mới vẫn ghi cùng survey_id
        QuotationResponse requote = quoteService.createQuote(booking.getId(), request(), hung);
        entityManager.flush();
        assertThat(jdbc.queryForObject("SELECT survey_id FROM quotations WHERE id = ?", Integer.class, requote.getId()))
                .isEqualTo(survey.getId());
    }

    @Test
    @DisplayName("Nhân viên khác gửi báo giá cho đơn không phải mình khảo sát → 1006, khảo sát vẫn ASSIGNED")
    void otherStaff_Forbidden() {
        Long thinh = fixture.userId(SurveyDbFixture.THINH);

        assertThatThrownBy(() -> quoteService.createQuote(booking.getId(), request(), thinh))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(ErrorCode.ERR_FORBIDDEN);
        assertThat(jdbc.queryForObject("SELECT status FROM booking_surveys WHERE id = ?", String.class, survey.getId()))
                .isEqualTo("ASSIGNED");
    }

    @Test
    @DisplayName("Xem ngày còn xe và người: lịch của người khác → 5011; quá 14 ngày → 5010")
    void availability_Rules() {
        Long thinh = fixture.userId(SurveyDbFixture.THINH);
        LocalDate from = LocalDate.now();

        assertThatThrownBy(() -> availabilityService.getAvailability(survey.getId(), thinh, null, null, null, null))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(ErrorCode.ERR_SURVEY_FORBIDDEN);
        assertThatThrownBy(() -> availabilityService.getAvailability(survey.getId(), hung, from, from.plusDays(14),
                null, null))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(ErrorCode.ERR_SURVEY_INVALID_DATE);
    }
}
