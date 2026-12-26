package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.quotation.dto.request.CreateQuoteRequest;
import com.example.house_moving_service.modules.quotation.dto.request.RejectQuotationRequest;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.service.QuoteService;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateRevisionRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateSettlementRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.RecordItemConditionRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.SettlementResponse;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.survey.SurveyDbFixture;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * D-07 cả luồng trên PostgreSQL thật: báo giá đầu được chấp nhận, đơn ASSIGNED có chuyến và Leader (dựng giống D-04);
 * Leader chuyển NOT_STARTED → WORKING → MOVING → ARRIVED, ghi tình trạng lúc giao, gửi quyết toán; khách xác nhận.
 * Chuyến và phân công chèn bằng SQL (entity chưa map field_stage, is_leader). Rollback sau mỗi test.
 */
@SpringBootTest
@Transactional
class SettlementFlowIntegrationTest {

    @Autowired private FieldStageService fieldStageService;
    @Autowired private FieldRevisionService fieldRevisionService;
    @Autowired private FieldSettlementService fieldSettlementService;
    @Autowired private CustomerSettlementService customerSettlementService;
    @Autowired private MovingScheduleLookupService movingScheduleLookupService;
    @Autowired private QuoteService quoteService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingRouteRepository bookingRouteRepository;
    @Autowired private BookingSurveyRepository bookingSurveyRepository;
    @Autowired private SurveyItemRepository surveyItemRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    private Integer bookingId;
    private Integer scheduleId;
    private Long ownerId;
    private Long leaderUserId;
    private QuotationResponse v1;
    private List<Integer> itemIds;

    @BeforeEach
    void setUp() {
        SurveyDbFixture fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository,
                bookingSurveyRepository);
        Long hung = fixture.userId(SurveyDbFixture.HUNG);
        // Khóa của khách trên đơn (bookings.customer_id), cùng giá trị phần đặt đơn dùng để kiểm chủ đơn
        ownerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class,
                fixture.userId(SurveyDbFixture.CUSTOMER_EMAIL));

        Booking booking = fixture.booking("BK-D07-FLOW-01", LocalDateTime.of(2030, 3, 1, 8, 0));
        bookingId = booking.getId();
        jdbc.update("""
                UPDATE booking_routes SET estimated_distance_km = 14.30, depot_to_pickup_km = 6.20,
                       depot_to_dropoff_km = 12.60 WHERE booking_id = ?""", bookingId);
        BookingSurvey survey = fixture.survey(booking, SurveyMethod.ON_SITE, SurveyStatus.ASSIGNED,
                LocalDate.of(2030, 2, 20), null, SurveyDbFixture.HUNG);
        itemIds = List.of(
                surveyItemRepository.saveAndFlush(SurveyItem.builder().survey(survey).itemName("Tủ lạnh").quantity(1)
                        .build()).getId(),
                surveyItemRepository.saveAndFlush(SurveyItem.builder().survey(survey).itemName("Máy giặt").quantity(1)
                        .build()).getId());
        entityManager.clear();

        v1 = quoteService.createQuote(bookingId, quoteRequest(), hung);
        v1 = quoteService.acceptQuotation(bookingId, v1.getId(), ownerId);

        jdbc.update("UPDATE bookings SET status = 'ASSIGNED' WHERE id = ?", bookingId);
        scheduleId = jdbc.queryForObject("""
                INSERT INTO moving_schedules (booking_id, scheduled_start_at, scheduled_end_at, created_at)
                VALUES (?, ?, ?, now()) RETURNING id""", Integer.class,
                // Giờ hẹn = bây giờ: chỉ được bắt đầu sớm tối đa app.moving.early-start-minutes
                bookingId, LocalDateTime.now(), LocalDateTime.now().plusHours(5));
        Integer staffId = jdbc.queryForObject("SELECT id FROM staff WHERE staff_code = 'NV-015'", Integer.class);
        jdbc.update("""
                INSERT INTO schedule_staff_assignments (moving_schedule_id, staff_id, role, is_leader, status, created_at)
                VALUES (?, ?, 'DRIVER', true, 'ASSIGNED', now())""", scheduleId, staffId);
        leaderUserId = jdbc.queryForObject("SELECT user_id FROM staff WHERE id = ?", Long.class, staffId);
        entityManager.flush();
        entityManager.clear();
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

    private void driveToArrived() {
        fieldStageService.advance(scheduleId, FieldStage.WORKING, leaderUserId);
        fieldStageService.advance(scheduleId, FieldStage.MOVING, leaderUserId);
        fieldStageService.advance(scheduleId, FieldStage.ARRIVED, leaderUserId);
        itemIds.forEach(id -> fieldRevisionService.recordCondition(scheduleId, id,
                new RecordItemConditionRequest(AttachmentStage.DROPOFF, "Nguyên vẹn"), leaderUserId));
        entityManager.flush();
        entityManager.clear();
    }

    private void payDeposit(BigDecimal amount) {
        jdbc.update("""
                INSERT INTO payments (booking_id, payment_type, payment_method, amount, status, created_at)
                VALUES (?, 'DEPOSIT', 'CASH', ?, 'SUCCESS', now())""", bookingId, amount);
    }

    private Map<String, Object> scheduleRow() {
        entityManager.flush();
        return jdbc.queryForMap("""
                SELECT field_stage, actual_start_at, actual_end_at, handover_confirmed_at
                FROM moving_schedules WHERE id = ?""", scheduleId);
    }

    private String bookingStatus() {
        entityManager.flush();
        return jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, bookingId);
    }

    private int auditCount(String action) {
        entityManager.flush();
        return jdbc.queryForObject("SELECT COUNT(*) FROM booking_audit_logs WHERE booking_id = ? AND action = ?",
                Integer.class, bookingId, action);
    }

    private int quotationCount() {
        entityManager.flush();
        return jdbc.queryForObject("SELECT COUNT(*) FROM quotations WHERE booking_id = ?", Integer.class, bookingId);
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(expected);
    }

    @Test
    @DisplayName("Leader NOT_STARTED → WORKING → MOVING → ARRIVED → đơn IN_TRANSIT, có actual_start_at và nhật ký FIELD_STAGE:*")
    void advanceStages() {
        driveToArrived();

        Map<String, Object> row = scheduleRow();
        assertThat(row.get("field_stage")).isEqualTo("ARRIVED");
        assertThat(row.get("actual_start_at")).isNotNull();
        assertThat(bookingStatus()).isEqualTo("IN_TRANSIT");
        assertThat(auditCount("FIELD_STAGE:WORKING")).isEqualTo(1);
        assertThat(auditCount("FIELD_STAGE:MOVING")).isEqualTo(1);
        assertThat(auditCount("FIELD_STAGE:ARRIVED")).isEqualTo(1);
    }

    @Test
    @DisplayName("Quyết toán không đổi tiền → không tạo version mới, có SETTLEMENT_SENT; khách xác nhận → HANDED_OVER, đơn PENDING_PAYMENT_OR_CLAIM, trong hạn khiếu nại")
    void settleWithoutChange_ThenConfirm() {
        driveToArrived();
        payDeposit(v1.getDepositRequired());

        QuotationResponse settled = fieldSettlementService.send(scheduleId, new CreateSettlementRequest(), leaderUserId);

        assertThat(settled.getId()).isEqualTo(v1.getId());
        assertThat(quotationCount()).isEqualTo(1);
        assertThat(auditCount("SETTLEMENT_SENT")).isEqualTo(1);
        SettlementResponse before = customerSettlementService.get(bookingId, ownerId);
        assertThat(before.isSent()).isTrue();
        assertThat(before.isConfirmed()).isFalse();
        assertThat(before.isPendingAcceptance()).isFalse();
        assertThat(before.getAmountDue()).isEqualByComparingTo(
                v1.getFinalAmount().subtract(v1.getDepositRequired()));
        assertThat(movingScheduleLookupService.isHandoverConfirmed(bookingId)).isFalse();

        SettlementResponse confirmed = customerSettlementService.confirm(bookingId, ownerId);

        Map<String, Object> row = scheduleRow();
        assertThat(row.get("field_stage")).isEqualTo("HANDED_OVER");
        assertThat(row.get("handover_confirmed_at")).isNotNull();
        assertThat(row.get("actual_end_at")).isNotNull();
        assertThat(bookingStatus()).isEqualTo("PENDING_PAYMENT_OR_CLAIM");
        assertThat(auditCount("SETTLEMENT_CONFIRMED")).isEqualTo(1);
        assertThat(confirmed.isConfirmed()).isTrue();
        assertThat(movingScheduleLookupService.isHandoverConfirmed(bookingId)).isTrue();
        assertThat(movingScheduleLookupService.isWithinClaimWindow(bookingId)).isTrue();
    }

    @Test
    @DisplayName("Khách không bấm xác nhận: Admin xác nhận thay kèm lý do → HANDED_OVER, bản quyết toán được chấp nhận, nhật ký ghi rõ")
    void adminConfirmsOnBehalf() {
        driveToArrived();
        Long admin = jdbc.queryForObject("SELECT id FROM users WHERE email = 'trang.pt@moveflow.vn'", Long.class);
        assertThatThrownBy(() -> customerSettlementService.confirmOnBehalf(bookingId, "Khách đã ký biên bản giấy", admin))
                .isInstanceOf(AppException.class);
        Integer cartonId = jdbc.queryForObject("SELECT id FROM services WHERE name = 'Thùng carton 60x40x40 (vừa)'",
                Integer.class);
        QuotationResponse v2 = fieldSettlementService.send(scheduleId, CreateSettlementRequest.builder()
                .materials(List.of(CreateRevisionRequest.ServiceLine.builder().serviceId(cartonId).quantity(BigDecimal.TEN)
                        .build())).build(), leaderUserId);

        SettlementResponse confirmed = customerSettlementService.confirmOnBehalf(bookingId, "Khách đã ký biên bản giấy", admin);

        assertThat(confirmed.isConfirmed()).isTrue();
        assertThat(bookingStatus()).isEqualTo("PENDING_PAYMENT_OR_CLAIM");
        assertThat(jdbc.queryForObject("SELECT status FROM quotations WHERE id = ?", String.class, v2.getId())).isEqualTo("ACCEPTED");
        assertThat(jdbc.queryForObject("SELECT detail FROM booking_audit_logs WHERE booking_id = ? AND action = 'SETTLEMENT_CONFIRMED'",
                String.class, bookingId)).contains("Admin xác nhận quyết toán thay khách").contains("Khách đã ký biên bản giấy");
    }

    @Test
    @DisplayName("Admin nhận cọc thiếu: số khách phải trả trừ đúng số cọc đã thu, không trừ theo cọc yêu cầu")
    void amountDue_UsesCollectedDeposit() {
        driveToArrived();
        payDeposit(new BigDecimal("100000"));

        fieldSettlementService.send(scheduleId, new CreateSettlementRequest(), leaderUserId);

        SettlementResponse view = customerSettlementService.get(bookingId, ownerId);
        assertThat(view.getDepositAmount()).isEqualByComparingTo("100000");
        assertThat(view.getAmountDue()).isEqualByComparingTo(v1.getFinalAmount().subtract(new BigDecimal("100000")));
    }

    @Test
    @DisplayName("Quyết toán dùng thêm vật tư → v2 SENT; khách xác nhận → v2 ACCEPTED, final_amount của đơn cập nhật")
    void settleWithMoreMaterials_ConfirmAcceptsV2() {
        driveToArrived();
        Integer cartonId = jdbc.queryForObject("SELECT id FROM services WHERE name = 'Thùng carton 60x40x40 (vừa)'",
                Integer.class);

        QuotationResponse v2 = fieldSettlementService.send(scheduleId, CreateSettlementRequest.builder()
                .note("Dùng thêm 10 thùng")
                .materials(List.of(CreateRevisionRequest.ServiceLine.builder()
                        .serviceId(cartonId).quantity(BigDecimal.TEN).build()))
                .build(), leaderUserId);

        assertThat(v2.getVersion()).isEqualTo(2);
        assertThat(v2.getFinalAmount()).isEqualByComparingTo(v1.getFinalAmount().add(new BigDecimal("250000")));
        assertThat(jdbc.queryForObject("SELECT status FROM quotations WHERE id = ?", String.class, v2.getId()))
                .isEqualTo("SENT");
        SettlementResponse before = customerSettlementService.get(bookingId, ownerId);
        assertThat(before.isPendingAcceptance()).isTrue();
        assertThat(before.getQuotation().getId()).isEqualTo(v2.getId());

        customerSettlementService.confirm(bookingId, ownerId);

        entityManager.flush();
        assertThat(jdbc.queryForObject("SELECT status FROM quotations WHERE id = ?", String.class, v2.getId()))
                .isEqualTo("ACCEPTED");
        assertThat(jdbc.queryForObject("SELECT status FROM quotations WHERE id = ?", String.class, v1.getId()))
                .isEqualTo("SUPERSEDED");
        assertThat(jdbc.queryForObject("SELECT final_amount FROM bookings WHERE id = ?", BigDecimal.class, bookingId))
                .isEqualByComparingTo(v2.getFinalAmount());
        assertThat(bookingStatus()).isEqualTo("PENDING_PAYMENT_OR_CLAIM");
    }

    @Test
    @DisplayName("Leader gửi v2 rồi gửi lại không đổi tiền → v2 SUPERSEDED; khách xác nhận giữ v1, không chấp nhận nhầm v2")
    void resendWithoutChange_SupersedesPendingSettlement() {
        driveToArrived();
        Integer cartonId = jdbc.queryForObject("SELECT id FROM services WHERE name = 'Thùng carton 60x40x40 (vừa)'",
                Integer.class);
        QuotationResponse v2 = fieldSettlementService.send(scheduleId, CreateSettlementRequest.builder()
                .materials(List.of(CreateRevisionRequest.ServiceLine.builder()
                        .serviceId(cartonId).quantity(BigDecimal.TEN).build()))
                .build(), leaderUserId);

        QuotationResponse resent = fieldSettlementService.send(scheduleId, new CreateSettlementRequest(), leaderUserId);

        assertThat(resent.getId()).isEqualTo(v1.getId());
        entityManager.flush();
        assertThat(jdbc.queryForObject("SELECT status FROM quotations WHERE id = ?", String.class, v2.getId()))
                .isEqualTo("SUPERSEDED");
        customerSettlementService.confirm(bookingId, ownerId);
        entityManager.flush();
        assertThat(jdbc.queryForObject("SELECT status FROM quotations WHERE id = ?", String.class, v1.getId()))
                .isEqualTo("ACCEPTED");
        assertThat(bookingStatus()).isEqualTo("PENDING_PAYMENT_OR_CLAIM");
    }

    private QuotationResponse sendWithCartons(int cartons) {
        Integer cartonId = jdbc.queryForObject("SELECT id FROM services WHERE name = 'Thùng carton 60x40x40 (vừa)'",
                Integer.class);
        return fieldSettlementService.send(scheduleId, CreateSettlementRequest.builder()
                .materials(List.of(CreateRevisionRequest.ServiceLine.builder()
                        .serviceId(cartonId).quantity(BigDecimal.valueOf(cartons)).build()))
                .build(), leaderUserId);
    }

    private String quotationStatus(Integer quotationId) {
        entityManager.flush();
        return jdbc.queryForObject("SELECT status FROM quotations WHERE id = ?", String.class, quotationId);
    }

    @Test
    @DisplayName("Khách từ chối v2 rồi xác nhận → 8020, không bàn giao theo giá v1; Leader gửi lại v3 → khách xác nhận được, v3 ACCEPTED")
    void rejectThenConfirm_BlockedUntilResent() {
        driveToArrived();
        QuotationResponse v2 = sendWithCartons(10);
        quoteService.rejectQuotation(bookingId, v2.getId(), new RejectQuotationRequest(), ownerId);

        assertThat(customerSettlementService.get(bookingId, ownerId).isRejected()).isTrue();
        assertError(() -> customerSettlementService.confirm(bookingId, ownerId), ErrorCode.ERR_SETTLEMENT_REJECTED);

        assertThat(scheduleRow()).containsEntry("field_stage", "ARRIVED").containsEntry("handover_confirmed_at", null);
        assertThat(bookingStatus()).isEqualTo("IN_TRANSIT");
        assertThat(quotationStatus(v1.getId())).isEqualTo("ACCEPTED");
        assertThat(auditCount("SETTLEMENT_CONFIRMED")).isZero();

        QuotationResponse v3 = sendWithCartons(8);
        assertThat(v3.getVersion()).isEqualTo(3);
        assertThat(customerSettlementService.get(bookingId, ownerId).isRejected()).isFalse();

        customerSettlementService.confirm(bookingId, ownerId);

        assertThat(quotationStatus(v3.getId())).isEqualTo("ACCEPTED");
        // Lập v3 thì bản REJECTED trước → SUPERSEDED (QuotationVersionWriter)
        assertThat(quotationStatus(v2.getId())).isEqualTo("SUPERSEDED");
        assertThat(jdbc.queryForObject("SELECT final_amount FROM bookings WHERE id = ?", BigDecimal.class, bookingId))
                .isEqualByComparingTo(v3.getFinalAmount());
        assertThat(bookingStatus()).isEqualTo("PENDING_PAYMENT_OR_CLAIM");
    }

    @Test
    @DisplayName("Khách từ chối v2, Leader gửi lại không đổi tiền → v2 SUPERSEDED, khách xác nhận theo v1")
    void rejectThenResendWithoutChange_ConfirmKeepsV1() {
        driveToArrived();
        QuotationResponse v2 = sendWithCartons(10);
        quoteService.rejectQuotation(bookingId, v2.getId(), new RejectQuotationRequest(), ownerId);

        fieldSettlementService.send(scheduleId, new CreateSettlementRequest(), leaderUserId);

        assertThat(quotationStatus(v2.getId())).isEqualTo("SUPERSEDED");
        customerSettlementService.confirm(bookingId, ownerId);
        assertThat(quotationStatus(v1.getId())).isEqualTo("ACCEPTED");
        assertThat(bookingStatus()).isEqualTo("PENDING_PAYMENT_OR_CLAIM");
    }

    @Test
    @DisplayName("Khách xác nhận khi Leader chưa gửi quyết toán → 8019, không đổi gì")
    void confirmBeforeSent() {
        driveToArrived();

        assertError(() -> customerSettlementService.confirm(bookingId, ownerId), ErrorCode.ERR_SETTLEMENT_NOT_SENT);

        assertThat(scheduleRow()).containsEntry("field_stage", "ARRIVED").containsEntry("handover_confirmed_at", null);
        assertThat(bookingStatus()).isEqualTo("IN_TRANSIT");
    }

    @Test
    @DisplayName("Người không phải chủ đơn xác nhận → 4004, không đổi gì")
    void confirmByOther() {
        driveToArrived();
        fieldSettlementService.send(scheduleId, new CreateSettlementRequest(), leaderUserId);
        Long otherCustomer = jdbc.queryForObject("SELECT COALESCE(MIN(id), -1) FROM customers WHERE id <> ?",
                Long.class, ownerId);

        assertError(() -> customerSettlementService.confirm(bookingId, otherCustomer), ErrorCode.ERR_BOOKING_FORBIDDEN);

        assertThat(scheduleRow()).containsEntry("field_stage", "ARRIVED");
        assertThat(bookingStatus()).isEqualTo("IN_TRANSIT");
    }

    @Test
    @DisplayName("Gửi quyết toán khi còn món chưa ghi tình trạng lúc giao → 8018")
    void settleWithoutDropoff() {
        fieldStageService.advance(scheduleId, FieldStage.WORKING, leaderUserId);
        fieldStageService.advance(scheduleId, FieldStage.MOVING, leaderUserId);
        fieldStageService.advance(scheduleId, FieldStage.ARRIVED, leaderUserId);

        assertError(() -> fieldSettlementService.send(scheduleId, new CreateSettlementRequest(), leaderUserId),
                ErrorCode.ERR_MOVING_DROPOFF_INCOMPLETE);
        assertThat(auditCount("SETTLEMENT_SENT")).isZero();
    }
}
