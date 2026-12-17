package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.util.SurveyAuditAction;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingRouteResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.quotation.service.QuotationDraftService;
import com.example.house_moving_service.modules.survey.config.SurveyClockConfig;
import com.example.house_moving_service.modules.survey.dto.request.AssignSurveyStaffRequest;
import com.example.house_moving_service.modules.survey.dto.request.RescheduleSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.response.SurveyDetailResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.service.SurveyQueryService;
import com.example.house_moving_service.modules.survey.service.SurveyRadiusPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SurveyManagementServiceAssignRescheduleTest {

    private static final int SURVEY_ID = 40;
    private static final int BOOKING_ID = 7;
    private static final long ACTOR_ID = 3L;
    private static final long OLD_STAFF = 5L;
    private static final long NEW_STAFF = 8L;
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 2);
    private static final LocalDate DAY = TODAY.plusDays(1);
    private static final LocalDateTime DESIRED_START = TODAY.plusDays(5).atTime(8, 0);
    private static final Clock CLOCK = Clock.fixed(
            ZonedDateTime.of(TODAY, LocalTime.of(9, 0), SurveyClockConfig.BUSINESS_ZONE).toInstant(),
            SurveyClockConfig.BUSINESS_ZONE);

    private static final SurveyTimeSlot SLOT_0800 = SurveyTimeSlot.builder().id(1)
            .startTime(LocalTime.of(8, 0)).endTime(LocalTime.of(10, 0)).isActive(true).build();
    private static final SurveyTimeSlot SLOT_1330 = SurveyTimeSlot.builder().id(3)
            .startTime(LocalTime.of(13, 30)).endTime(LocalTime.of(15, 30)).isActive(true).build();

    @Mock
    private BookingSurveyRepository bookingSurveyRepository;
    @Mock
    private BookingWorkflowService bookingWorkflowService;
    @Mock
    private SurveyScheduleValidator surveyScheduleValidator;
    @Mock
    private SurveyQueryService surveyQueryService;
    @Mock
    private QuotationDraftService quotationDraftService;
    @Mock
    private BookingAuditLogger bookingAuditLogger;
    @Mock
    private SurveyItemRepository surveyItemRepository;
    @Mock
    private SurveyRadiusPolicy surveyRadiusPolicy;

    private SurveyManagementServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SurveyManagementServiceImpl(bookingSurveyRepository, bookingWorkflowService,
                surveyScheduleValidator, surveyQueryService, quotationDraftService, bookingAuditLogger, surveyItemRepository, surveyRadiusPolicy, CLOCK);
    }

    // Hồ sơ staff giả: staff.id = 100 + users.id
    private static BookingSurveyRepository.SurveyorView surveyor(long userId) {
        return new BookingSurveyRepository.SurveyorView() {
            @Override
            public Integer getStaffId() {
                return 100 + (int) userId;
            }

            @Override
            public String getFullName() {
                return "Người khảo sát " + userId;
            }

            @Override
            public String getStaffCode() {
                return "NV-" + userId;
            }
        };
    }

    private BookingSurvey givenSurvey(SurveyStatus status, LocalDate date, SurveyTimeSlot slot, Long staffId) {
        BookingSurvey survey = BookingSurvey.builder()
                .id(SURVEY_ID).booking(Booking.builder().id(BOOKING_ID).build())
                .surveyMethod(SurveyMethod.ON_SITE).status(status)
                .surveyDate(date).timeSlot(slot).surveyStaffId(staffId != null ? 100 + staffId.intValue() : null).surveyorUserId(staffId)
                .build();
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(survey));
        return survey;
    }

    private void givenBooking(BookingStatus status) {
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(BookingSnapshot.builder()
                .id(BOOKING_ID).status(status).desiredStartAt(DESIRED_START).build());
    }

    private void givenDetailReturned() {
        when(surveyQueryService.getDetail(SURVEY_ID)).thenReturn(SurveyDetailResponse.builder().id(SURVEY_ID).build());
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", expected);
    }

    // ---------- assign ----------

    private static AssignSurveyStaffRequest assignTo(long staffId) {
        return AssignSurveyStaffRequest.builder().staffId(staffId).build();
    }

    @Test
    @DisplayName("assign: PENDING đã có ngày + khung giờ → CONFIRMED; validator chạy đủ với excludeSurveyId = id; note lần đầu '(chưa có)'")
    void testAssign_PendingWithSchedule_Confirmed() {
        BookingSurvey survey = givenSurvey(SurveyStatus.PENDING, DAY, SLOT_0800, null);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        when(bookingSurveyRepository.findSurveyorByUserId(NEW_STAFF)).thenReturn(Optional.of(surveyor(NEW_STAFF)));
        givenDetailReturned();

        SurveyDetailResponse result = service.assign(SURVEY_ID, assignTo(NEW_STAFF), ACTOR_ID);

        assertThat(result.getId()).isEqualTo(SURVEY_ID);
        assertThat(survey.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        assertThat(survey.getSurveyorUserId()).isEqualTo(NEW_STAFF);
        assertThat(survey.getAssignedBy()).isEqualTo(ACTOR_ID);
        assertThat(survey.getAssignedAt()).isEqualTo(DAY.minusDays(1).atTime(9, 0));
        verify(bookingAuditLogger).log(BOOKING_ID, ACTOR_ID, SurveyAuditAction.SURVEYOR_ASSIGNED, "Phân công: (chưa có) → user#8");
        verify(surveyScheduleValidator).validate(new ScheduleCheck(DAY, SLOT_0800.getId(), NEW_STAFF, DESIRED_START, SURVEY_ID));
        verify(bookingSurveyRepository).saveAndFlush(survey);
    }

    @Test
    @DisplayName("assign: chưa có ngày / khung giờ (qua ảnh) → vẫn ASSIGNED; validator chỉ kiểm người, không kiểm trùng lịch")
    void testAssign_WithoutSchedule_Assigned() {
        BookingSurvey survey = givenSurvey(SurveyStatus.PENDING, null, null, null);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        when(bookingSurveyRepository.findSurveyorByUserId(NEW_STAFF)).thenReturn(Optional.of(surveyor(NEW_STAFF)));
        givenDetailReturned();

        service.assign(SURVEY_ID, assignTo(NEW_STAFF), ACTOR_ID);

        assertThat(survey.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        verify(surveyScheduleValidator).validate(new ScheduleCheck(null, null, NEW_STAFF, null, SURVEY_ID));
    }

    @Test
    @DisplayName("assign: CONFIRMED đổi người → vẫn CONFIRMED; note ghi người cũ → người mới")
    void testAssign_ConfirmedChangeStaff() {
        BookingSurvey survey = givenSurvey(SurveyStatus.ASSIGNED, DAY, SLOT_0800, OLD_STAFF);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        when(bookingSurveyRepository.findSurveyorByUserId(NEW_STAFF)).thenReturn(Optional.of(surveyor(NEW_STAFF)));
        givenDetailReturned();

        service.assign(SURVEY_ID, assignTo(NEW_STAFF), ACTOR_ID);

        assertThat(survey.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        verify(bookingAuditLogger).log(BOOKING_ID, ACTOR_ID, SurveyAuditAction.SURVEYOR_ASSIGNED, "Phân công: user#5 → user#8");
    }

    @Test
    @DisplayName("assign: phân công lại đúng người đang phụ trách → không kiểm tra, không lưu, không ghi note")
    void testAssign_SameStaff_NoChange() {
        BookingSurvey survey = givenSurvey(SurveyStatus.ASSIGNED, DAY, SLOT_0800, OLD_STAFF);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        givenDetailReturned();

        service.assign(SURVEY_ID, assignTo(OLD_STAFF), ACTOR_ID);

        verifyNoInteractions(bookingAuditLogger);
        verifyNoInteractions(surveyScheduleValidator);
        verify(bookingSurveyRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("assign: lịch đã SUBMITTED / CANCELLED → ERR_SURVEY_INVALID_STATUS")
    void testAssign_InvalidStatus() {
        for (SurveyStatus status : new SurveyStatus[]{SurveyStatus.SUBMITTED, SurveyStatus.CANCELLED}) {
            givenSurvey(status, DAY, SLOT_0800, OLD_STAFF);

            assertError(() -> service.assign(SURVEY_ID, assignTo(NEW_STAFF), ACTOR_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        verifyNoInteractions(surveyScheduleValidator);
    }

    @Test
    @DisplayName("assign: lịch không tồn tại → ERR_SURVEY_NOT_FOUND")
    void testAssign_NotFound() {
        when(bookingSurveyRepository.findByIdForUpdate(99)).thenReturn(Optional.empty());

        assertError(() -> service.assign(99, assignTo(NEW_STAFF), ACTOR_ID), ErrorCode.ERR_SURVEY_NOT_FOUND);
    }

    @Test
    @DisplayName("assign: đơn đã hủy / hoàn tất → ERR_SURVEY_BOOKING_INVALID_STATUS")
    void testAssign_BookingClosed() {
        for (BookingStatus status : new BookingStatus[]{BookingStatus.CANCELLED, BookingStatus.COMPLETED}) {
            givenSurvey(SurveyStatus.ASSIGNED, DAY, SLOT_0800, OLD_STAFF);
            givenBooking(status);

            assertError(() -> service.assign(SURVEY_ID, assignTo(NEW_STAFF), ACTOR_ID), ErrorCode.ERR_SURVEY_BOOKING_INVALID_STATUS);
        }
        verifyNoInteractions(surveyScheduleValidator);
    }

    @Test
    @DisplayName("assign: validator báo trùng → lỗi lan ra, lịch giữ người cũ, không lưu")
    void testAssign_ValidatorFails() {
        BookingSurvey survey = givenSurvey(SurveyStatus.ASSIGNED, DAY, SLOT_0800, OLD_STAFF);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        when(surveyScheduleValidator.validate(any())).thenThrow(new AppException(ErrorCode.ERR_SURVEY_STAFF_CONFLICT));

        assertError(() -> service.assign(SURVEY_ID, assignTo(NEW_STAFF), ACTOR_ID), ErrorCode.ERR_SURVEY_STAFF_CONFLICT);
        assertThat(survey.getSurveyorUserId()).isEqualTo(OLD_STAFF);
        verify(bookingSurveyRepository, never()).saveAndFlush(any());
    }

    // ---------- reschedule ----------

    private static RescheduleSurveyRequest rescheduleTo(LocalDate date, int slotId, Long staffId, SurveyMethod method) {
        return RescheduleSurveyRequest.builder()
                .surveyDate(date).timeSlotId(slotId).staffId(staffId).surveyMethod(method)
                .reason("  Khách bận buổi sáng  ").build();
    }

    @Test
    @DisplayName("reschedule: dời sang ngày / khung giờ mới, giữ người và phương thức; note có lịch cũ → mới + lý do")
    void testReschedule_Success_KeepStaffAndMethod() {
        BookingSurvey survey = givenSurvey(SurveyStatus.ASSIGNED, DAY, SLOT_0800, OLD_STAFF);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        LocalDate newDay = DAY.plusDays(2);
        when(surveyScheduleValidator.validate(any())).thenReturn(SLOT_1330);
        givenDetailReturned();

        service.reschedule(SURVEY_ID, rescheduleTo(newDay, SLOT_1330.getId(), null, null), ACTOR_ID);

        verify(surveyScheduleValidator).validate(new ScheduleCheck(newDay, SLOT_1330.getId(), OLD_STAFF, DESIRED_START, SURVEY_ID));
        assertThat(survey.getSurveyDate()).isEqualTo(newDay);
        assertThat(survey.getTimeSlot()).isSameAs(SLOT_1330);
        assertThat(survey.getSurveyorUserId()).isEqualTo(OLD_STAFF);
        assertThat(survey.getSurveyMethod()).isEqualTo(SurveyMethod.ON_SITE);
        assertThat(survey.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        verify(bookingAuditLogger).log(BOOKING_ID, ACTOR_ID, SurveyAuditAction.SURVEY_RESCHEDULED,
                "2026-11-03 08:00-10:00, user#5, ON_SITE → 2026-11-05 13:30-15:30, user#5, ON_SITE. Lý do: Khách bận buổi sáng");
        verify(bookingSurveyRepository).saveAndFlush(survey);
        verify(bookingSurveyRepository, never()).findSurveyorByUserId(any());
    }

    @Test
    @DisplayName("reschedule: kèm đổi người và phương thức → validator kiểm tra người mới; lịch nhận người / phương thức mới")
    void testReschedule_ChangeStaffAndMethod() {
        BookingSurvey survey = givenSurvey(SurveyStatus.ASSIGNED, DAY, SLOT_0800, OLD_STAFF);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        when(surveyScheduleValidator.validate(any())).thenReturn(SLOT_0800);
        when(bookingSurveyRepository.findSurveyorByUserId(NEW_STAFF)).thenReturn(Optional.of(surveyor(NEW_STAFF)));
        givenDetailReturned();

        service.reschedule(SURVEY_ID, rescheduleTo(DAY.plusDays(1), SLOT_0800.getId(), NEW_STAFF, SurveyMethod.VIDEO_CALL), ACTOR_ID);

        verify(surveyScheduleValidator).validate(new ScheduleCheck(DAY.plusDays(1), SLOT_0800.getId(), NEW_STAFF, DESIRED_START, SURVEY_ID));
        assertThat(survey.getSurveyorUserId()).isEqualTo(NEW_STAFF);
        assertThat(survey.getSurveyMethod()).isEqualTo(SurveyMethod.VIDEO_CALL);
        assertThat(survey.getAssignedBy()).isEqualTo(ACTOR_ID);
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(ACTOR_ID), eq(SurveyAuditAction.SURVEY_RESCHEDULED),
                contains("→ 2026-11-04 08:00-10:00, user#8, VIDEO_CALL"));
    }

    @Test
    @DisplayName("reschedule: PENDING chưa có ai → vẫn PENDING sau khi có ngày + khung giờ; note ghi '(chưa có ngày)'")
    void testReschedule_PendingNoStaff_StaysPending() {
        BookingSurvey survey = givenSurvey(SurveyStatus.PENDING, null, null, null);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        when(surveyScheduleValidator.validate(any())).thenReturn(SLOT_0800);
        givenDetailReturned();

        service.reschedule(SURVEY_ID, rescheduleTo(DAY, SLOT_0800.getId(), null, null), ACTOR_ID);

        assertThat(survey.getStatus()).isEqualTo(SurveyStatus.PENDING);
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(ACTOR_ID), eq(SurveyAuditAction.SURVEY_RESCHEDULED),
                contains("(chưa có ngày) (chưa có khung giờ), (chưa có), ON_SITE → 2026-11-03 08:00-10:00, (chưa có), ON_SITE"));
    }

    @Test
    @DisplayName("reschedule: PENDING có người, thêm ngày + khung giờ → CONFIRMED")
    void testReschedule_PendingWithStaff_Confirmed() {
        BookingSurvey survey = givenSurvey(SurveyStatus.PENDING, null, null, OLD_STAFF);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        when(surveyScheduleValidator.validate(any())).thenReturn(SLOT_0800);
        givenDetailReturned();

        service.reschedule(SURVEY_ID, rescheduleTo(DAY, SLOT_0800.getId(), null, null), ACTOR_ID);

        assertThat(survey.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
    }

    @Test
    @DisplayName("reschedule: validator báo trùng → lỗi lan ra, lịch giữ nguyên, không lưu")
    void testReschedule_ValidatorFails() {
        BookingSurvey survey = givenSurvey(SurveyStatus.ASSIGNED, DAY, SLOT_0800, OLD_STAFF);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        when(surveyScheduleValidator.validate(any())).thenThrow(new AppException(ErrorCode.ERR_SURVEY_STAFF_CONFLICT));

        assertError(() -> service.reschedule(SURVEY_ID, rescheduleTo(DAY.plusDays(1), SLOT_1330.getId(), null, null), ACTOR_ID),
                ErrorCode.ERR_SURVEY_STAFF_CONFLICT);
        assertThat(survey.getSurveyDate()).isEqualTo(DAY);
        assertThat(survey.getTimeSlot()).isSameAs(SLOT_0800);
        verifyNoInteractions(bookingAuditLogger);
        verify(bookingSurveyRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("reschedule: đơn đã hủy → ERR_SURVEY_BOOKING_INVALID_STATUS")
    void testReschedule_BookingCancelled() {
        givenSurvey(SurveyStatus.ASSIGNED, DAY, SLOT_0800, OLD_STAFF);
        givenBooking(BookingStatus.CANCELLED);

        assertError(() -> service.reschedule(SURVEY_ID, rescheduleTo(DAY.plusDays(1), SLOT_1330.getId(), null, null), ACTOR_ID),
                ErrorCode.ERR_SURVEY_BOOKING_INVALID_STATUS);
    }

    // ---------- Ghi chú phân công, đổi hình thức ----------

    @Test
    @DisplayName("assign: kèm ghi chú → lưu assign_note (đã trim), nhật ký đơn có ghi chú")
    void testAssign_WithNote() {
        BookingSurvey survey = givenSurvey(SurveyStatus.PENDING, DAY, SLOT_0800, null);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        when(bookingSurveyRepository.findSurveyorByUserId(NEW_STAFF)).thenReturn(Optional.of(surveyor(NEW_STAFF)));
        givenDetailReturned();

        service.assign(SURVEY_ID, AssignSurveyStaffRequest.builder().staffId(NEW_STAFF).note("  Gọi trước 30 phút  ").build(), ACTOR_ID);

        assertThat(survey.getAssignNote()).isEqualTo("Gọi trước 30 phút");
        verify(bookingAuditLogger).log(BOOKING_ID, ACTOR_ID, SurveyAuditAction.SURVEYOR_ASSIGNED,
                "Phân công: (chưa có) → user#8. Ghi chú: Gọi trước 30 phút");
    }

    @Test
    @DisplayName("reschedule: đổi sang tận nơi khi điểm đi ngoài bán kính → ERR_BOOKING_SURVEY_METHOD_NOT_ALLOWED, không lưu")
    void testReschedule_ToOnSite_OutsideRadius() {
        BookingSurvey survey = givenSurvey(SurveyStatus.ASSIGNED, DAY, SLOT_0800, OLD_STAFF);
        survey.setSurveyMethod(SurveyMethod.VIDEO_CALL);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        when(bookingWorkflowService.getRoute(BOOKING_ID))
                .thenReturn(BookingRouteResponse.builder().depotToPickupKm(new BigDecimal("42.5")).build());
        when(surveyRadiusPolicy.isOnSiteAllowed(new BigDecimal("42.5"))).thenReturn(false);
        when(surveyRadiusPolicy.freeSurveyRadiusKm()).thenReturn(new BigDecimal("30"));

        assertError(() -> service.reschedule(SURVEY_ID, rescheduleTo(DAY, SLOT_0800.getId(), null, SurveyMethod.ON_SITE), ACTOR_ID),
                ErrorCode.ERR_BOOKING_SURVEY_METHOD_NOT_ALLOWED);
        assertThat(survey.getSurveyMethod()).isEqualTo(SurveyMethod.VIDEO_CALL);
        verify(bookingSurveyRepository, never()).saveAndFlush(any());
        verifyNoInteractions(surveyScheduleValidator);
    }

    @Test
    @DisplayName("reschedule: đổi sang tận nơi trong bán kính → được, giữ người, vẫn ASSIGNED")
    void testReschedule_ToOnSite_InsideRadius() {
        BookingSurvey survey = givenSurvey(SurveyStatus.ASSIGNED, DAY, SLOT_0800, OLD_STAFF);
        survey.setSurveyMethod(SurveyMethod.VIDEO_CALL);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        when(bookingWorkflowService.getRoute(BOOKING_ID))
                .thenReturn(BookingRouteResponse.builder().depotToPickupKm(new BigDecimal("8")).build());
        when(surveyRadiusPolicy.isOnSiteAllowed(new BigDecimal("8"))).thenReturn(true);
        when(surveyScheduleValidator.validate(any())).thenReturn(SLOT_0800);
        givenDetailReturned();

        service.reschedule(SURVEY_ID, rescheduleTo(DAY, SLOT_0800.getId(), null, SurveyMethod.ON_SITE), ACTOR_ID);

        assertThat(survey.getSurveyMethod()).isEqualTo(SurveyMethod.ON_SITE);
        assertThat(survey.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        verify(bookingSurveyRepository).saveAndFlush(survey);
    }

    @Test
    @DisplayName("reschedule: đổi sang qua ảnh → bỏ ngày, khung giờ; validator chỉ kiểm người; không kiểm bán kính")
    void testReschedule_ToPhoto_ClearsSchedule() {
        BookingSurvey survey = givenSurvey(SurveyStatus.ASSIGNED, DAY, SLOT_0800, OLD_STAFF);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        givenDetailReturned();

        service.reschedule(SURVEY_ID, rescheduleTo(DAY, SLOT_0800.getId(), null, SurveyMethod.PHOTO), ACTOR_ID);

        verify(surveyScheduleValidator).validate(new ScheduleCheck(null, null, OLD_STAFF, DESIRED_START, SURVEY_ID));
        assertThat(survey.getSurveyMethod()).isEqualTo(SurveyMethod.PHOTO);
        assertThat(survey.getSurveyDate()).isNull();
        assertThat(survey.getTimeSlot()).isNull();
        assertThat(survey.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        verifyNoInteractions(surveyRadiusPolicy);
    }

    @Test
    @DisplayName("reschedule: hình thức có lịch hẹn mà thiếu ngày / khung giờ → ERR_SURVEY_INVALID_DATE")
    void testReschedule_AppointmentWithoutSchedule() {
        givenSurvey(SurveyStatus.PENDING, DAY, SLOT_0800, null);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);

        assertError(() -> service.reschedule(SURVEY_ID, RescheduleSurveyRequest.builder()
                        .surveyMethod(SurveyMethod.VIDEO_CALL).reason("Khách đổi").build(), ACTOR_ID),
                ErrorCode.ERR_SURVEY_INVALID_DATE);
        verify(bookingSurveyRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("reschedule: đổi người kèm ghi chú phân công → ghi người phân, assign_note")
    void testReschedule_ChangeStaffWithNote() {
        BookingSurvey survey = givenSurvey(SurveyStatus.ASSIGNED, DAY, SLOT_0800, OLD_STAFF);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        when(surveyScheduleValidator.validate(any())).thenReturn(SLOT_0800);
        when(bookingSurveyRepository.findSurveyorByUserId(NEW_STAFF)).thenReturn(Optional.of(surveyor(NEW_STAFF)));
        givenDetailReturned();

        service.reschedule(SURVEY_ID, RescheduleSurveyRequest.builder().surveyDate(DAY).timeSlotId(SLOT_0800.getId())
                .staffId(NEW_STAFF).assignNote("Mang thước đo").reason("Người cũ bận").build(), ACTOR_ID);

        assertThat(survey.getSurveyorUserId()).isEqualTo(NEW_STAFF);
        assertThat(survey.getAssignedBy()).isEqualTo(ACTOR_ID);
        assertThat(survey.getAssignNote()).isEqualTo("Mang thước đo");
    }
}
