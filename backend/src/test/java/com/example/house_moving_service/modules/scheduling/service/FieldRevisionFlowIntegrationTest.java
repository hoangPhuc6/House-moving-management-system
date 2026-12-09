package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import com.example.house_moving_service.modules.quotation.dto.request.CreateQuoteRequest;
import com.example.house_moving_service.modules.quotation.dto.request.RejectQuotationRequest;
import com.example.house_moving_service.modules.quotation.dto.response.EffectiveQuotation;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
import com.example.house_moving_service.modules.quotation.service.QuoteService;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateRevisionRequest;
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
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * D-04 cả luồng trên PostgreSQL thật, qua bean thật của khảo sát, báo giá và vận chuyển: người khảo sát gửi báo giá,
 * khách chấp nhận (bản hiệu lực), đơn ASSIGNED; Leader lập bản phát sinh kèm đồ phát sinh tại điểm đi, rồi khách
 * chấp nhận hoặc từ chối. Chặn bắt đầu chuyến kiểm qua hasPendingRevision (điều kiện start() dùng): entity
 * MovingSchedule còn map cột status của schema cũ nên chưa gọi start() trên DB thật được.
 * Chuyến và phân công chèn bằng SQL (entity chưa map field_stage, is_leader). Rollback sau mỗi test.
 */
@SpringBootTest
@Transactional
class FieldRevisionFlowIntegrationTest {

    @Autowired private FieldRevisionService fieldRevisionService;
    @Autowired private QuoteService quoteService;
    @Autowired private QuotationLookupService quotationLookupService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingRouteRepository bookingRouteRepository;
    @Autowired private BookingSurveyRepository bookingSurveyRepository;
    @Autowired private SurveyItemRepository surveyItemRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    private SurveyDbFixture fixture;
    private Integer bookingId;
    private Integer surveyId;
    private Integer scheduleId;
    private Long ownerId;
    private Long leaderUserId;
    private Long loaderUserId;
    private QuotationResponse v1;

    @BeforeEach
    void setUp() {
        fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository,
                bookingSurveyRepository);
        Long hung = fixture.userId(SurveyDbFixture.HUNG);
        // Khóa của khách trên đơn (bookings.customer_id), cùng giá trị phần đặt đơn dùng để kiểm chủ đơn
        ownerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class,
                fixture.userId(SurveyDbFixture.CUSTOMER_EMAIL));

        Booking booking = fixture.booking("BK-D04-FLOW-01", LocalDateTime.of(2030, 3, 1, 8, 0));
        bookingId = booking.getId();
        jdbc.update("""
                UPDATE booking_routes SET estimated_distance_km = 14.30, depot_to_pickup_km = 6.20,
                       depot_to_dropoff_km = 12.60 WHERE booking_id = ?""", bookingId);
        BookingSurvey survey = fixture.survey(booking, SurveyMethod.ON_SITE, SurveyStatus.ASSIGNED,
                LocalDate.of(2030, 2, 20), null, SurveyDbFixture.HUNG);
        surveyId = survey.getId();
        surveyItemRepository.saveAndFlush(SurveyItem.builder().survey(survey).itemName("Tủ lạnh").quantity(1).build());
        entityManager.clear();

        // Báo giá đầu: người khảo sát gửi (chốt khảo sát SUBMITTED), khách chấp nhận → bản hiệu lực
        v1 = quoteService.createQuote(bookingId, quoteRequest(), hung);
        v1 = quoteService.acceptQuotation(bookingId, v1.getId(), ownerId);

        // Đã cọc và xếp lịch: đơn ASSIGNED, chuyến có Leader (thinh.nd) và một người bốc xếp (khoi.pm)
        jdbc.update("UPDATE bookings SET status = 'ASSIGNED' WHERE id = ?", bookingId);
        scheduleId = jdbc.queryForObject("""
                INSERT INTO moving_schedules (booking_id, scheduled_start_at, scheduled_end_at, created_at)
                VALUES (?, ?, ?, now()) RETURNING id""", Integer.class,
                bookingId, LocalDateTime.of(2030, 3, 1, 8, 0), LocalDateTime.of(2030, 3, 1, 13, 0));
        leaderUserId = assign("NV-015", "DRIVER", true);
        loaderUserId = assign("NV-016", "LOADER", false);
        entityManager.flush();
        entityManager.clear();
    }

    private Long assign(String staffCode, String role, boolean leader) {
        Integer staffId = jdbc.queryForObject("SELECT id FROM staff WHERE staff_code = ?", Integer.class, staffCode);
        jdbc.update("""
                INSERT INTO schedule_staff_assignments (moving_schedule_id, staff_id, role, is_leader, status, created_at)
                VALUES (?, ?, ?, ?, 'ASSIGNED', now())""", scheduleId, staffId, role, leader);
        return jdbc.queryForObject("SELECT user_id FROM staff WHERE id = ?", Long.class, staffId);
    }

    private CreateQuoteRequest quoteRequest() {
        Integer vehicleTypeId = jdbc.queryForObject("SELECT id FROM vehicle_types WHERE capacity_tons = 2.00", Integer.class);
        return CreateQuoteRequest.builder()
                .vehicles(List.of(new CreateQuoteRequest.VehicleLine(vehicleTypeId, 1)))
                .workers(3)
                .estimatedHours(new BigDecimal("5"))
                .floorsFrom(0).floorsTo(5)
                .build();
    }

    /** Khách khai thiếu tủ quần áo: thêm 1 người, 1 khoản ngoài danh mục 300.000, kèm món đồ phát sinh. */
    private CreateRevisionRequest revisionRequest() {
        return CreateRevisionRequest.builder()
                .note("Khách khai thiếu tủ quần áo")
                .workers(4)
                .offCatalog(List.of(CreateRevisionRequest.OffCatalogLine.builder()
                        .name("Tháo lắp tủ quần áo").category(QuoteItemCategory.SURCHARGE).unit("cái")
                        .quantity(BigDecimal.ONE).unitPrice(new BigDecimal("300000"))
                        .note("Tủ 3 cánh phải tháo mới qua cửa").build()))
                .newItems(List.of(CreateRevisionRequest.NewItem.builder()
                        .itemName("Tủ quần áo").quantity(1).disassemblyRequired(true)
                        .pickupCondition("Trầy nhẹ cánh trái").build()))
                .build();
    }

    private Map<String, Object> quotationRow(Integer quotationId) {
        entityManager.flush();
        return jdbc.queryForMap("SELECT status, version, valid_until, final_amount, note FROM quotations WHERE id = ?",
                quotationId);
    }

    private QuotationResponse leaderCreatesRevision() {
        QuotationResponse v2 = fieldRevisionService.createRevision(scheduleId, revisionRequest(), leaderUserId);
        entityManager.flush();
        entityManager.clear();
        return v2;
    }

    @Test
    @DisplayName("Leader lập bản phát sinh → v2 SENT không hạn, đồ phát sinh vào lần khảo sát đã chốt, chặn bắt đầu; khách chấp nhận → v2 hiệu lực, hết chặn")
    void revision_CustomerAccepts() {
        QuotationResponse v2 = leaderCreatesRevision();

        Map<String, Object> row = quotationRow(v2.getId());
        assertThat(row.get("status")).isEqualTo("SENT");
        assertThat(row.get("version")).isEqualTo(2);
        assertThat(row.get("valid_until")).isNull();
        assertThat((BigDecimal) row.get("final_amount")).isGreaterThan(v1.getFinalAmount());
        assertThat((String) row.get("note"))
                .isEqualTo("Khách khai thiếu tủ quần áo. Đồ phát sinh: Tủ quần áo x1");
        assertThat(jdbc.queryForMap("""
                SELECT survey_id, quantity, disassembly_required, pickup_condition FROM survey_items
                WHERE item_name = 'Tủ quần áo' AND survey_id = ?""", surveyId))
                .containsEntry("quantity", 1)
                .containsEntry("disassembly_required", true)
                .containsEntry("pickup_condition", "Trầy nhẹ cánh trái");
        assertThat(jdbc.queryForObject("SELECT status FROM booking_surveys WHERE id = ?", String.class, surveyId))
                .isEqualTo("SUBMITTED");
        // Bản hiệu lực vẫn là v1 tới khi khách chấp nhận; start() chặn (8015) khi còn bản chờ
        assertThat(quotationLookupService.findEffective(bookingId)).map(EffectiveQuotation::id).contains(v1.getId());
        assertThat(quotationLookupService.hasPendingRevision(bookingId)).isTrue();

        quoteService.acceptQuotation(bookingId, v2.getId(), ownerId);

        assertThat(quotationRow(v2.getId())).containsEntry("status", "ACCEPTED");
        assertThat(quotationRow(v1.getId())).containsEntry("status", "SUPERSEDED");
        assertThat(quotationLookupService.findEffective(bookingId)).map(EffectiveQuotation::id).contains(v2.getId());
        assertThat(quotationLookupService.hasPendingRevision(bookingId)).isFalse();
        assertThat(jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, bookingId))
                .isEqualTo("ASSIGNED");
    }

    @Test
    @DisplayName("Khách từ chối bản phát sinh → v2 REJECTED, v1 vẫn hiệu lực, hết chặn bắt đầu chuyến")
    void revision_CustomerRejects() {
        QuotationResponse v2 = leaderCreatesRevision();
        assertThat(quotationLookupService.hasPendingRevision(bookingId)).isTrue();

        RejectQuotationRequest reject = new RejectQuotationRequest();
        reject.setReason("Không đồng ý phí tháo lắp");
        quoteService.rejectQuotation(bookingId, v2.getId(), reject, ownerId);

        assertThat(quotationRow(v2.getId())).containsEntry("status", "REJECTED");
        assertThat(quotationRow(v1.getId())).containsEntry("status", "ACCEPTED");
        assertThat(quotationLookupService.findEffective(bookingId)).map(EffectiveQuotation::id).contains(v1.getId());
        assertThat(quotationLookupService.hasPendingRevision(bookingId)).isFalse();
    }

    @Test
    @DisplayName("Người trong chuyến không phải Leader → không phải Leader, không có bản mới")
    void notLeader_Forbidden() {
        assertThatThrownBy(() -> fieldRevisionService.createRevision(scheduleId, revisionRequest(), loaderUserId))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(ErrorCode.ERR_MOVING_NOT_SUPERVISOR);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM quotations WHERE booking_id = ?", Integer.class, bookingId))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Đã qua điểm đi (field_stage WORKING) → không lập bản phát sinh được, không có bản mới")
    void pastPickup_Rejected() {
        jdbc.update("UPDATE moving_schedules SET field_stage = 'WORKING' WHERE id = ?", scheduleId);

        assertThatThrownBy(() -> fieldRevisionService.createRevision(scheduleId, revisionRequest(), leaderUserId))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(ErrorCode.ERR_MOVING_INVALID_STATUS);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM quotations WHERE booking_id = ?", Integer.class, bookingId))
                .isEqualTo(1);
    }
}
