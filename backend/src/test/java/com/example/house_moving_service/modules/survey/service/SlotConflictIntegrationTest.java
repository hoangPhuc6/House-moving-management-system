package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.payment.service.PaymentService;
import com.example.house_moving_service.modules.quotation.dto.request.CreateQuoteRequest;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.dto.response.TripNeeds;
import com.example.house_moving_service.modules.quotation.service.QuoteDepositService;
import com.example.house_moving_service.modules.quotation.service.QuoteService;
import com.example.house_moving_service.modules.scheduling.dto.request.CustomerRescheduleMovingRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.ManagementRescheduleBookingRequest;
import com.example.house_moving_service.modules.scheduling.service.CustomerRescheduleService;
import com.example.house_moving_service.modules.scheduling.service.RescheduleRequestService;
import com.example.house_moving_service.modules.survey.SurveyDbFixture;
import com.example.house_moving_service.modules.survey.dto.response.ResourceAvailabilityResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveySlotCheckResponse;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Trùng lịch bị phát hiện từ lúc khảo sát, trên DB thật (Flyway + seed: một xe 1,25 tấn). Đơn A đã cọc giữ xe lúc 8:00,
 * đơn B của khách khác xin đúng giờ đó. Rollback sau mỗi test.
 */
@SpringBootTest
@Transactional
class SlotConflictIntegrationTest {

    private static final LocalDateTime EIGHT = LocalDateTime.of(2030, 3, 5, 8, 0);

    @Autowired private SurveyMovingTimeService surveyMovingTimeService;
    @Autowired private SurveyResourceAvailabilityService availabilityService;
    @Autowired private QuoteService quoteService;
    @Autowired private QuoteDepositService quoteDepositService;
    @Autowired private PaymentService paymentService;
    @Autowired private CustomerRescheduleService rescheduleService;
    @Autowired private RescheduleRequestService rescheduleRequestService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingRouteRepository bookingRouteRepository;
    @Autowired private BookingSurveyRepository bookingSurveyRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    private SurveyDbFixture fixture;
    private Integer smallTruck;
    private Long hung;
    private Long customer;
    private Booking b;
    private BookingSurvey surveyB;

    @BeforeEach
    void setUp() {
        fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository, bookingSurveyRepository);
        smallTruck = jdbc.queryForObject("SELECT id FROM vehicle_types WHERE capacity_tons = 1.25", Integer.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM vehicles WHERE vehicle_type_id = ? AND status = 'ACTIVE'",
                Integer.class, smallTruck)).isEqualTo(1);
        // Có hai tài xế để chỉ còn xe là thứ bị thiếu
        jdbc.update("UPDATE staff SET license_class = 'C', license_expires_at = DATE '2035-01-01' WHERE staff_code = 'NV-015'");
        hung = fixture.userId(SurveyDbFixture.HUNG);
        customer = fixture.userId(SurveyDbFixture.CUSTOMER_EMAIL);
        b = fixture.booking("BK-SLOT-B", EIGHT);
        jdbc.update("UPDATE booking_routes SET estimated_distance_km = 5, depot_to_dropoff_km = 5 WHERE booking_id = ?", b.getId());
        surveyB = fixture.survey(b, SurveyMethod.PHOTO, SurveyStatus.ASSIGNED, null, null, SurveyDbFixture.HUNG);
        jdbc.update("INSERT INTO survey_items (survey_id, item_name, quantity) VALUES (?, 'Tủ lạnh', 1)", surveyB.getId());
        clear();
    }

    private void clear() {
        entityManager.flush();
        entityManager.clear();
    }

    /** Đơn đã cọc, có báo giá được chấp nhận, chưa ai xếp xe. */
    private Integer depositedOrder(String code, LocalDateTime start, String hours) {
        Integer id = fixture.booking(code, start, BookingStatus.QUOTED_PENDING_SCHEDULE).getId();
        Integer quote = jdbc.queryForObject("""
                INSERT INTO quotations (booking_id, version, status, workers, estimated_hours, amount, discount_amount,
                                        final_amount, deposit_required, valid_until, created_at)
                VALUES (?, 1, 'ACCEPTED', 1, ?, 1000000, 0, 1000000, 200000, now(), now()) RETURNING id""",
                Integer.class, id, new BigDecimal(hours));
        jdbc.update("""
                INSERT INTO quotation_items (quotation_id, category, vehicle_type_id, item_name, unit, quantity, unit_price, line_amount)
                VALUES (?, 'VEHICLE', ?, 'Xe 1,25 tấn', 'chuyến', 1, 1000000, 1000000)""", quote, smallTruck);
        clear();
        return id;
    }

    private TripNeeds needs(String hours) {
        return new TripNeeds(Map.of(smallTruck, 1), 1, new BigDecimal(hours));
    }

    private CreateQuoteRequest quote() {
        return CreateQuoteRequest.builder().vehicles(List.of(new CreateQuoteRequest.VehicleLine(smallTruck, 1)))
                .workers(1).estimatedHours(new BigDecimal("2")).floorsFrom(0).floorsTo(0).build();
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(expected);
    }

    @Test
    @DisplayName("Đơn A đã cọc chưa xếp xe: người khảo sát đơn B thấy hết xe, gợi ý giờ trống, không gửi được báo giá; đổi giờ thì gửi được")
    void depositedOrderHoldsTruck() {
        SurveySlotCheckResponse before = surveyMovingTimeService.check(surveyB.getId(), hung, needs("2"), null);
        assertThat(before.shortages()).isEmpty();

        depositedOrder("BK-SLOT-A", EIGHT, "3");
        SurveySlotCheckResponse check = surveyMovingTimeService.check(surveyB.getId(), hung, needs("2"), null);
        assertThat(check.shortages()).singleElement().asString().contains("cần 1, còn 0");
        // A giữ xe 8:00–11:00: chuyến 2 giờ đi được lúc 6:00 và từ 11:00
        assertThat(check.freeStartTimes()).startsWith(LocalTime.of(6, 0), LocalTime.of(11, 0)).doesNotContain(LocalTime.of(7, 0),
                LocalTime.of(8, 0), LocalTime.of(10, 0)).contains(LocalTime.of(20, 0));
        ResourceAvailabilityResponse.Day day = availabilityService.getAvailability(surveyB.getId(), hung, EIGHT.toLocalDate(),
                EIGHT.toLocalDate(), LocalTime.of(8, 0), LocalTime.of(10, 0)).days().getFirst();
        assertThat(day.vehicles()).extracting("vehicleTypeId").doesNotContain(smallTruck);
        assertThat(day.availableStaff()).isEqualTo(day.totalStaff() - 1);

        assertError(() -> quoteService.createQuote(b.getId(), quote(), hung), ErrorCode.ERR_BOOKING_CAPACITY_SHORTAGE);
        assertThat(jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, b.getId())).isEqualTo("NEW_PENDING_SURVEY");

        surveyMovingTimeService.changeMovingTime(surveyB.getId(), hung,
                new ManagementRescheduleBookingRequest(EIGHT.withHour(11), "Khách đồng ý dời sang 11:00"));
        clear();
        assertThat(jdbc.queryForObject("SELECT detail FROM booking_audit_logs WHERE booking_id = ? AND action = 'SCHEDULE_RESCHEDULED'",
                String.class, b.getId())).startsWith("Nhân viên khảo sát dời lịch: 08:00 05/03/2030 → 11:00 05/03/2030");
        assertThat(quoteService.createQuote(b.getId(), quote(), hung).getId()).isNotNull();
    }

    @Test
    @DisplayName("Hai khách cùng có báo giá một xe: người kia cọc trước thì B không chấp nhận, không lấy được QR; dời giờ thì cọc tiếp được")
    void otherCustomerDepositsFirst() {
        QuotationResponse sent = quoteService.createQuote(b.getId(), quote(), hung);
        clear();
        assertThat(paymentService.getDepositInfo(b.getId(), customer).getDepositAmount()).isPositive();

        depositedOrder("BK-SLOT-A", EIGHT.plusHours(1), "3");
        // Đơn mới gửi báo giá, chưa cọc: Điều phối xem trước giờ mới vẫn thấy thiếu
        assertThat(rescheduleService.findShortagesAt(b.getId(), EIGHT.plusHours(2))).isNotEmpty();
        assertThat(rescheduleService.findShortagesAt(b.getId(), EIGHT.withHour(13))).isEmpty();
        assertError(() -> paymentService.getDepositInfo(b.getId(), customer), ErrorCode.ERR_BOOKING_SLOT_FULL);
        assertError(() -> quoteService.acceptQuotation(b.getId(), sent.getId(), customer), ErrorCode.ERR_BOOKING_SLOT_FULL);

        // Tiền đã chuyển rồi mới tới (quét QR trước đó) thì vẫn nhận, để dấu cho Điều phối
        quoteDepositService.acceptOnDeposit(b.getId(), sent.getId(), null);
        clear();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM booking_audit_logs WHERE booking_id = ? AND action = 'SLOT_FULL'",
                Integer.class, b.getId())).isEqualTo(1);

        rescheduleService.rescheduleByManagement(b.getId(), new ManagementRescheduleBookingRequest(EIGHT.withHour(13), "Khách xin dời"),
                fixture.userId(SurveyDbFixture.COORDINATOR));
        clear();
        assertThat(paymentService.getDepositInfo(b.getId(), customer).getDepositAmount()).isPositive();
    }

    @Test
    @DisplayName("Khách đã cọc xin dời sang giờ hết xe: gửi được yêu cầu, duyệt thì báo thiếu → 4010, lịch giữ nguyên")
    void depositedCustomerCannotMoveOntoFullSlot() {
        Integer a = depositedOrder("BK-SLOT-A", EIGHT, "3");
        Integer c = depositedOrder("BK-SLOT-C", EIGHT.withHour(14), "3");
        Integer requestId = rescheduleRequestService.requestMoving(c, new CustomerRescheduleMovingRequest(EIGHT.plusHours(2), null), customer).id();
        assertError(() -> rescheduleRequestService.approve(requestId, null, fixture.userId(SurveyDbFixture.COORDINATOR)),
                ErrorCode.ERR_BOOKING_CAPACITY_SHORTAGE);
        assertThat(jdbc.queryForObject("SELECT desired_start_at FROM bookings WHERE id = ?", LocalDateTime.class, c)).isEqualTo(EIGHT.withHour(14));
        assertThat(rescheduleService.findShortagesAt(c, EIGHT.plusHours(2))).isNotEmpty();
        // Nối giờ nhau thì dùng chung xe; phần xe của chính đơn không tính là bận
        assertThat(rescheduleService.findShortagesAt(c, EIGHT.withHour(11))).isEmpty();
        assertThat(rescheduleService.findShortagesAt(a, EIGHT.plusMinutes(30))).isEmpty();
    }

    @Test
    @DisplayName("Đơn đã cọc xếp dở (có xe, chưa có người): xe không bị tính hai lần, người vẫn được chừa")
    void partlyAssignedTripIsNotCountedTwice() {
        Integer bigTruck = jdbc.queryForObject("SELECT id FROM vehicle_types WHERE capacity_tons = 2.00", Integer.class);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM vehicles WHERE vehicle_type_id = ? AND status = 'ACTIVE'", Integer.class, bigTruck);
        Integer a = depositedOrder("BK-SLOT-A", EIGHT, "3");
        jdbc.update("UPDATE quotation_items SET vehicle_type_id = ? WHERE quotation_id IN (SELECT id FROM quotations WHERE booking_id = ?)", bigTruck, a);
        Integer trip = jdbc.queryForObject("""
                INSERT INTO moving_schedules (booking_id, scheduled_start_at, scheduled_end_at, created_at)
                VALUES (?, ?, ?, now()) RETURNING id""", Integer.class, a, EIGHT, EIGHT.plusHours(3));
        jdbc.update("""
                INSERT INTO schedule_vehicle_assignments (moving_schedule_id, vehicle_id, status, created_at)
                SELECT ?, MIN(id), 'ASSIGNED', now() FROM vehicles WHERE vehicle_type_id = ? AND status = 'ACTIVE'""", trip, bigTruck);
        clear();

        ResourceAvailabilityResponse.Day day = availabilityService.getAvailability(surveyB.getId(), hung, EIGHT.toLocalDate(),
                EIGHT.toLocalDate(), LocalTime.of(8, 0), LocalTime.of(10, 0)).days().getFirst();
        int left = day.vehicles().stream().filter(v -> v.vehicleTypeId().equals(bigTruck)).mapToInt(v -> v.available()).sum();
        assertThat(left).isEqualTo(total - 1);
        assertThat(day.availableStaff()).isEqualTo(day.totalStaff() - 1);
    }

    @Test
    @DisplayName("Chỉ người khảo sát của lịch, và chỉ khi chưa gửi báo giá; giờ mới phải trong giờ hoạt động")
    void changeMovingTime_Guards() {
        var request = new ManagementRescheduleBookingRequest(EIGHT.withHour(11), "Khách đồng ý");
        assertError(() -> surveyMovingTimeService.changeMovingTime(surveyB.getId(), fixture.userId(SurveyDbFixture.THINH), request),
                ErrorCode.ERR_SURVEY_FORBIDDEN);
        assertError(() -> surveyMovingTimeService.changeMovingTime(surveyB.getId(), hung,
                new ManagementRescheduleBookingRequest(EIGHT.withHour(22), "Khách đồng ý")), ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME);
        quoteService.createQuote(b.getId(), quote(), hung);
        clear();
        assertError(() -> surveyMovingTimeService.changeMovingTime(surveyB.getId(), hung, request), ErrorCode.ERR_SURVEY_INVALID_STATUS);
    }
}
