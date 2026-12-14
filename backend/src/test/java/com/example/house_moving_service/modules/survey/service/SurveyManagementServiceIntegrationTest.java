package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.modules.survey.service.StaffExternalScheduleChecker;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.quotation.service.QuotationDraftService;
import com.example.house_moving_service.modules.survey.SurveyDbFixture;
import com.example.house_moving_service.modules.survey.dto.request.AssignSurveyStaffRequest;
import com.example.house_moving_service.modules.survey.dto.request.CancelSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.CreateSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.FailSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.RescheduleSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.ResurveyRequest;
import com.example.house_moving_service.modules.survey.dto.response.SurveyDetailResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyTimeSlotRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * Luồng Điều phối trên PostgreSQL thật, qua bean thật: tạo, phân người, đổi lịch, hủy, thất bại, khảo sát lại, chặn trùng
 * lịch. Phần báo giá giả lập (bảng báo giá còn theo schema cũ). Seed: xem SurveyDbFixture.
 */
@SpringBootTest
@Transactional
class SurveyManagementServiceIntegrationTest {

    private static final LocalDate DAY = LocalDate.now().plusDays(5);
    private static final LocalDateTime DEPARTURE = LocalDate.now().plusDays(20).atTime(8, 0);

    @Autowired
    private SurveyManagementService managementService;
    @Autowired
    private BookingSurveyRepository bookingSurveyRepository;
    @Autowired
    private SurveyItemRepository surveyItemRepository;
    @Autowired
    private SurveyTimeSlotRepository surveyTimeSlotRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private BookingRouteRepository bookingRouteRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    @MockitoBean
    private QuotationDraftService quotationDraftService;
    // Lịch bận bên vận chuyển (phần xếp lịch cài đặt) còn truy vấn theo schema cũ: giả lập "không bận"
    @MockitoBean
    private StaffExternalScheduleChecker staffExternalScheduleChecker;

    private SurveyDbFixture fixture;
    private Booking booking1;
    private Booking booking2;
    private Long hung;
    private Long thinh;
    private Long coordinator;
    private SurveyTimeSlot morning;
    private SurveyTimeSlot afternoon;

    @BeforeEach
    void setUp() {
        fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository, bookingSurveyRepository);
        booking1 = fixture.booking("BK-MGMT-SV-01", DEPARTURE);
        booking2 = fixture.booking("BK-MGMT-SV-02", DEPARTURE);
        hung = fixture.userId(SurveyDbFixture.HUNG);
        thinh = fixture.userId(SurveyDbFixture.THINH);
        coordinator = fixture.userId(SurveyDbFixture.COORDINATOR);
        List<SurveyTimeSlot> slots = surveyTimeSlotRepository.findAllByIsActiveTrueOrderByStartTimeAsc();
        morning = slots.get(0);
        afternoon = slots.get(1);
    }

    private SurveyDetailResponse createOnSite(Booking booking, SurveyTimeSlot slot, Long staffId) {
        return managementService.create(CreateSurveyRequest.builder()
                .bookingId(booking.getId()).surveyMethod(SurveyMethod.ON_SITE)
                .surveyDate(DAY).timeSlotId(slot.getId()).staffId(staffId).note("Khách dặn gọi trước").build(), coordinator);
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class).hasFieldOrPropertyWithValue("errorCode", expected);
    }

    private String auditActions(Integer bookingId) {
        return String.join(",", jdbc.queryForList(
                "SELECT action FROM booking_audit_logs WHERE booking_id = ? ORDER BY id", String.class, bookingId));
    }

    private SurveyStatus statusOf(Integer surveyId) {
        return SurveyStatus.valueOf(jdbc.queryForObject("SELECT status FROM booking_surveys WHERE id = ?", String.class, surveyId));
    }

    // ---------- Tạo, phân người ----------

    @Test
    @DisplayName("Tạo lịch đủ ngày, khung giờ, người → ASSIGNED; chi tiết có mã đơn, khung giờ, người, lộ trình; nhật ký SURVEY_CREATED")
    void testCreate_Assigned() {
        SurveyDetailResponse detail = createOnSite(booking1, morning, hung);

        assertThat(detail.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        assertThat(detail.getBookingCode()).isEqualTo("BK-MGMT-SV-01");
        assertThat(detail.getTimeSlot().getId()).isEqualTo(morning.getId());
        assertThat(detail.getStaff().getUserId()).isEqualTo(hung);
        assertThat(detail.getAssignedBy()).isEqualTo(coordinator);
        assertThat(detail.getRoute()).isNotNull();
        assertThat(auditActions(booking1.getId())).contains("SURVEY_CREATED");
    }

    @Test
    @DisplayName("Cùng người, cùng ngày, cùng khung giờ cho đơn thứ hai → ERR_SURVEY_STAFF_CONFLICT, đơn thứ hai không có lịch")
    void testCreate_SameStaffSlot_Conflict() {
        createOnSite(booking1, morning, hung);

        assertError(() -> createOnSite(booking2, morning, hung), ErrorCode.ERR_SURVEY_STAFF_CONFLICT);
        assertThat(bookingSurveyRepository.findAllByBookingIdOrderByCreatedAtDesc(booking2.getId())).isEmpty();
    }

    @Test
    @DisplayName("Đơn đã có lần khảo sát đang mở → ERR_SURVEY_ACTIVE_EXISTS")
    void testCreate_ActiveExists() {
        createOnSite(booking1, morning, hung);

        assertError(() -> createOnSite(booking1, afternoon, thinh), ErrorCode.ERR_SURVEY_ACTIVE_EXISTS);
    }

    @Test
    @DisplayName("Phân người cho lần PENDING (qua ảnh, không lịch) → ASSIGNED, ghi người phân, ghi chú phân công")
    void testAssign_PhotoPending() {
        BookingSurvey photo = fixture.survey(booking1, SurveyMethod.PHOTO, SurveyStatus.PENDING, null, null, null);

        SurveyDetailResponse detail = managementService.assign(photo.getId(),
                AssignSurveyStaffRequest.builder().staffId(thinh).note("Xem kỹ ảnh tủ lạnh").build(), coordinator);

        assertThat(detail.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        assertThat(detail.getStaff().getUserId()).isEqualTo(thinh);
        assertThat(detail.getAssignNote()).isEqualTo("Xem kỹ ảnh tủ lạnh");
        assertThat(auditActions(booking1.getId())).contains("SURVEYOR_ASSIGNED");
    }

    @Test
    @DisplayName("Phân người không phải nhân viên khảo sát (Điều phối) → ERR_SURVEY_STAFF_INVALID")
    void testAssign_NotSurveyor() {
        BookingSurvey photo = fixture.survey(booking1, SurveyMethod.PHOTO, SurveyStatus.PENDING, null, null, null);

        assertError(() -> managementService.assign(photo.getId(),
                AssignSurveyStaffRequest.builder().staffId(coordinator).build(), coordinator), ErrorCode.ERR_SURVEY_STAFF_INVALID);
    }

    // ---------- Đổi lịch ----------

    @Test
    @DisplayName("Đổi lịch sang đúng khung đang giữ (chỉ đổi hình thức) → không bị báo trùng với chính nó")
    void testReschedule_SameSlotItself() {
        SurveyDetailResponse created = createOnSite(booking1, morning, hung);

        SurveyDetailResponse moved = managementService.reschedule(created.getId(), RescheduleSurveyRequest.builder()
                .surveyDate(DAY).timeSlotId(morning.getId()).surveyMethod(SurveyMethod.VIDEO_CALL).reason("Khách muốn gọi video").build(),
                coordinator);

        assertThat(moved.getSurveyMethod()).isEqualTo(SurveyMethod.VIDEO_CALL);
        assertThat(moved.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        assertThat(auditActions(booking1.getId())).contains("SURVEY_RESCHEDULED");
    }

    @Test
    @DisplayName("Đổi lịch sang khung người đó đã có lịch khác → ERR_SURVEY_STAFF_CONFLICT, lịch giữ nguyên")
    void testReschedule_IntoOccupiedSlot() {
        createOnSite(booking1, morning, hung);
        SurveyDetailResponse second = createOnSite(booking2, afternoon, hung);

        assertError(() -> managementService.reschedule(second.getId(), RescheduleSurveyRequest.builder()
                .surveyDate(DAY).timeSlotId(morning.getId()).reason("Khách đổi giờ").build(), coordinator), ErrorCode.ERR_SURVEY_STAFF_CONFLICT);
        assertThat(jdbc.queryForObject("SELECT survey_time_slot_id FROM booking_surveys WHERE id = ?", Integer.class, second.getId()))
                .isEqualTo(afternoon.getId());
    }

    @Test
    @DisplayName("Đổi lịch sang khung khác → khung cũ của người đó trống, đơn khác nhận được khung cũ")
    void testReschedule_FreesOldSlot() {
        SurveyDetailResponse first = createOnSite(booking1, morning, hung);

        managementService.reschedule(first.getId(), RescheduleSurveyRequest.builder()
                .surveyDate(DAY).timeSlotId(afternoon.getId()).reason("Khách bận buổi sáng").build(), coordinator);
        SurveyDetailResponse other = createOnSite(booking2, morning, hung);

        assertThat(other.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
    }

    // ---------- Hủy, thất bại ----------

    @Test
    @DisplayName("Hủy lần khảo sát → CANCELLED; khung giờ của người đó trống cho đơn khác; tạo được lần mới cho cùng đơn")
    void testCancel_FreesSlotAndAllowsNewSurvey() {
        SurveyDetailResponse first = createOnSite(booking1, morning, hung);

        managementService.cancel(first.getId(), CancelSurveyRequest.builder().reason("Xếp nhầm lịch").build(), coordinator);

        assertThat(statusOf(first.getId())).isEqualTo(SurveyStatus.CANCELLED);
        assertThat(createOnSite(booking2, morning, hung).getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        assertThat(createOnSite(booking1, afternoon, hung).getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        assertThat(auditActions(booking1.getId())).contains("SURVEY_CANCELLED");
    }

    @Test
    @DisplayName("Thất bại → lần cũ CANCELLED, tự tạo lần mới PENDING cùng hình thức, chép danh sách đồ; nhật ký SURVEY_FAILED")
    void testFail_CreatesNextSurvey() {
        SurveyDetailResponse first = createOnSite(booking1, morning, hung);
        BookingSurvey firstEntity = bookingSurveyRepository.findById(first.getId()).orElseThrow();
        surveyItemRepository.saveAndFlush(SurveyItem.builder().survey(firstEntity).itemName("Tủ lạnh").build());

        SurveyDetailResponse next = managementService.fail(first.getId(), FailSurveyRequest.builder().reason("Khách vắng nhà").build(), coordinator);

        assertThat(statusOf(first.getId())).isEqualTo(SurveyStatus.CANCELLED);
        assertThat(next.getId()).isNotEqualTo(first.getId());
        assertThat(next.getStatus()).isEqualTo(SurveyStatus.PENDING);
        assertThat(next.getSurveyMethod()).isEqualTo(SurveyMethod.ON_SITE);
        assertThat(next.getStaff()).isNull();
        assertThat(next.getItems()).extracting(i -> i.getItemName()).containsExactly("Tủ lạnh");
        assertThat(bookingRepository.findById(booking1.getId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.NEW_PENDING_SURVEY);
        assertThat(auditActions(booking1.getId())).contains("SURVEY_FAILED");
    }

    // ---------- Khảo sát lại ----------

    @Test
    @DisplayName("Khảo sát lại khi đơn đã có báo giá chưa cọc: lần cũ giữ SUBMITTED, đơn về NEW_PENDING_SURVEY, lần mới chép đồ")
    void testResurvey_QuotedBooking() {
        Booking quoted = fixture.booking("BK-MGMT-SV-03", DEPARTURE, BookingStatus.SURVEYED_PENDING_CONFIRM);
        BookingSurvey submitted = fixture.survey(quoted, SurveyMethod.ON_SITE, SurveyStatus.SUBMITTED, DAY.minusDays(2), morning,
                SurveyDbFixture.HUNG);
        surveyItemRepository.saveAndFlush(SurveyItem.builder().survey(submitted).itemName("Sofa").build());
        entityManager.clear();

        SurveyDetailResponse next = managementService.resurvey(submitted.getId(),
                ResurveyRequest.builder().reason("Khách mua thêm đồ").build(), coordinator);

        assertThat(statusOf(submitted.getId())).isEqualTo(SurveyStatus.SUBMITTED);
        assertThat(next.getStatus()).isEqualTo(SurveyStatus.PENDING);
        assertThat(next.getItems()).extracting(i -> i.getItemName()).containsExactly("Sofa");
        assertThat(next.getPreviousSurveys()).extracting(s -> s.getId()).containsExactly(submitted.getId());
        assertThat(bookingRepository.findById(quoted.getId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.NEW_PENDING_SURVEY);
        assertThat(auditActions(quoted.getId())).contains("SURVEY_RESURVEY");
    }

    @Test
    @DisplayName("Khách đã chấp nhận báo giá → không khảo sát lại được (ERR_QUOTATION_ALREADY_ACCEPTED), không tạo lần mới")
    void testResurvey_AcceptedQuotation() {
        Booking quoted = fixture.booking("BK-MGMT-SV-04", DEPARTURE, BookingStatus.SURVEYED_PENDING_CONFIRM);
        BookingSurvey submitted = fixture.survey(quoted, SurveyMethod.ON_SITE, SurveyStatus.SUBMITTED, DAY.minusDays(2), morning,
                SurveyDbFixture.HUNG);
        when(quotationDraftService.hasAcceptedQuotation(quoted.getId())).thenReturn(true);

        assertError(() -> managementService.resurvey(submitted.getId(), ResurveyRequest.builder().reason("x").build(), coordinator),
                ErrorCode.ERR_QUOTATION_ALREADY_ACCEPTED);
        assertThat(bookingSurveyRepository.findAllByBookingIdOrderByCreatedAtDesc(quoted.getId())).hasSize(1);
    }

    @Test
    @DisplayName("Khảo sát lại từ lần chưa nộp → ERR_SURVEY_INVALID_STATUS")
    void testResurvey_NotSubmitted() {
        SurveyDetailResponse open = createOnSite(booking1, morning, hung);

        assertError(() -> managementService.resurvey(open.getId(), ResurveyRequest.builder().reason("x").build(), coordinator),
                ErrorCode.ERR_SURVEY_INVALID_STATUS);
    }
}
