package com.example.house_moving_service.modules.survey.service.impl;

import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.util.SurveyAuditAction;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.quotation.service.QuotationDraftService;
import com.example.house_moving_service.modules.survey.config.SurveyClockConfig;
import com.example.house_moving_service.modules.survey.dto.request.ResurveyRequest;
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
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SurveyManagementServiceResurveyTest {

    private static final int OLD_ID = 40;
    private static final int NEW_ID = 41;
    private static final int BOOKING_ID = 7;
    private static final long ACTOR_ID = 3L;
    private static final long STAFF_ID = 8L;
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 2);
    private static final Clock CLOCK = Clock.fixed(
            ZonedDateTime.of(TODAY, LocalTime.of(9, 0), SurveyClockConfig.BUSINESS_ZONE).toInstant(),
            SurveyClockConfig.BUSINESS_ZONE);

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
        lenient().when(surveyRadiusPolicy.isOnSiteAllowed(any())).thenReturn(true);
        lenient().when(bookingWorkflowService.getRoute(any()))
                .thenReturn(com.example.house_moving_service.modules.booking.dto.response.BookingRouteResponse.builder()
                        .depotToPickupKm(new java.math.BigDecimal("4")).build());
    }

    private BookingSurvey givenOldSurvey(SurveyStatus status) {
        BookingSurvey survey = BookingSurvey.builder()
                .id(OLD_ID).booking(Booking.builder().id(BOOKING_ID).build())
                .surveyMethod(SurveyMethod.ON_SITE).status(status)
                .build();
        when(bookingSurveyRepository.findByIdForUpdate(OLD_ID)).thenReturn(Optional.of(survey));
        return survey;
    }

    private void givenLatest(int latestId) {
        when(bookingSurveyRepository.findTopByBookingIdOrderByCreatedAtDesc(BOOKING_ID))
                .thenReturn(Optional.of(BookingSurvey.builder().id(latestId).build()));
    }

    private void givenBooking(BookingStatus status) {
        when(bookingWorkflowService.lockForUpdate(BOOKING_ID))
                .thenReturn(BookingSnapshot.builder().id(BOOKING_ID).status(status).build());
    }

    // Tạo lịch mới thành công: không có lịch active, lưu thì gán id cho bản ghi mới
    private void givenNewSurveyCanBeCreated() {
        when(bookingSurveyRepository.findFirstByBookingIdAndStatusIn(BOOKING_ID, SurveyStatus.ACTIVE)).thenReturn(Optional.empty());
        when(bookingWorkflowService.getReference(BOOKING_ID)).thenReturn(Booking.builder().id(BOOKING_ID).build());
        when(bookingSurveyRepository.saveAndFlush(any(BookingSurvey.class))).thenAnswer(inv -> {
            BookingSurvey s = inv.getArgument(0);
            if (s.getId() == null) {
                s.setId(NEW_ID);
            }
            return s;
        });
        when(surveyQueryService.getDetail(NEW_ID)).thenReturn(SurveyDetailResponse.builder().id(NEW_ID).build());
    }

    private static ResurveyRequest reason(String reason) {
        return ResurveyRequest.builder().reason(reason).build();
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", expected);
    }

    private BookingSurvey capturedNewSurvey() {
        ArgumentCaptor<BookingSurvey> captor = ArgumentCaptor.forClass(BookingSurvey.class);
        // Lần cũ không đổi gì nên không lưu lại; chỉ lưu lần mới
        verify(bookingSurveyRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("Từ COMPLETED mới nhất: lịch cũ giữ SUBMITTED; nhật ký đơn SURVEY_RESURVEY; báo giá hết hiệu lực; booking → PENDING_SURVEY; trả lịch MỚI")
    void testResurvey_Success_WithoutSchedule() {
        BookingSurvey old = givenOldSurvey(SurveyStatus.SUBMITTED);
        givenLatest(OLD_ID);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        givenNewSurveyCanBeCreated();

        SurveyDetailResponse result = service.resurvey(OLD_ID, reason("  Khách mua thêm sofa  "), ACTOR_ID);

        assertThat(result.getId()).isEqualTo(NEW_ID);
        assertThat(old.getStatus()).isEqualTo(SurveyStatus.SUBMITTED);
        verify(quotationDraftService).expireOpenQuotations(BOOKING_ID, "Khảo sát lại: Khách mua thêm sofa");
        // Đơn đang chờ khảo sát: không đổi trạng thái, chỉ ghi nhật ký
        verify(bookingWorkflowService, never()).transitionStatus(any(), any(), any(), any(), any());

        BookingSurvey created = capturedNewSurvey();
        assertThat(created.getStatus()).isEqualTo(SurveyStatus.PENDING);
        assertThat(created.getSurveyMethod()).isEqualTo(SurveyMethod.ON_SITE);
        verify(bookingAuditLogger).log(BOOKING_ID, ACTOR_ID, SurveyAuditAction.SURVEY_RESURVEY,
                "Khảo sát lại từ lịch #40 (lịch mới #" + NEW_ID + ", chép 0 món đồ): Khách mua thêm sofa");
    }

    @Test
    @DisplayName("Kèm ngày + khung giờ + nhân viên + phương thức → lịch mới CONFIRMED; validator nhận excludeSurveyId = null")
    void testResurvey_WithSchedule_Confirmed() {
        givenOldSurvey(SurveyStatus.SUBMITTED);
        givenLatest(OLD_ID);
        givenBooking(BookingStatus.SURVEYED_PENDING_CONFIRM);
        givenNewSurveyCanBeCreated();
        LocalDate day = TODAY.plusDays(2);
        when(surveyScheduleValidator.validate(any())).thenReturn(SurveyTimeSlot.builder().id(1).build());
        when(bookingSurveyRepository.findSurveyorByUserId(STAFF_ID)).thenReturn(Optional.of(surveyor(STAFF_ID)));

        service.resurvey(OLD_ID, ResurveyRequest.builder().reason("Khách mua thêm sofa").surveyMethod(SurveyMethod.VIDEO_CALL)
                .surveyDate(day).timeSlotId(1).staffId(STAFF_ID).build(), ACTOR_ID);

        verify(surveyScheduleValidator).validate(new ScheduleCheck(day, 1, STAFF_ID, null, null));
        BookingSurvey created = capturedNewSurvey();
        assertThat(created.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        assertThat(created.getSurveyMethod()).isEqualTo(SurveyMethod.VIDEO_CALL);
        assertThat(created.getSurveyorUserId()).isEqualTo(STAFF_ID);
    }

    @Test
    @DisplayName("Thứ tự: báo giá hết hiệu lực → tạo lịch mới → ghi nhật ký đơn")
    void testResurvey_Order() {
        givenOldSurvey(SurveyStatus.SUBMITTED);
        givenLatest(OLD_ID);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        givenNewSurveyCanBeCreated();

        service.resurvey(OLD_ID, reason("x"), ACTOR_ID);

        InOrder order = inOrder(bookingSurveyRepository, quotationDraftService, bookingWorkflowService, surveyScheduleValidator,
                bookingAuditLogger);
        order.verify(quotationDraftService).expireOpenQuotations(any(), any());
        order.verify(surveyScheduleValidator).validate(any());
        order.verify(bookingSurveyRepository).saveAndFlush(any());
        order.verify(bookingAuditLogger).log(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Khách đã chấp nhận báo giá → ERR_QUOTATION_ALREADY_ACCEPTED, không đổi gì")
    void testResurvey_AcceptedQuotation() {
        BookingSurvey old = givenOldSurvey(SurveyStatus.SUBMITTED);
        givenLatest(OLD_ID);
        givenBooking(BookingStatus.SURVEYED_PENDING_CONFIRM);
        when(quotationDraftService.hasAcceptedQuotation(BOOKING_ID)).thenReturn(true);

        assertError(() -> service.resurvey(OLD_ID, reason("x"), ACTOR_ID), ErrorCode.ERR_QUOTATION_ALREADY_ACCEPTED);
        assertThat(old.getStatus()).isEqualTo(SurveyStatus.SUBMITTED);
        verify(quotationDraftService, never()).expireOpenQuotations(any(), any());
        verify(bookingWorkflowService, never()).transitionStatus(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Lịch COMPLETED nhưng không phải lần mới nhất → ERR_SURVEY_INVALID_STATUS")
    void testResurvey_NotLatest() {
        givenOldSurvey(SurveyStatus.SUBMITTED);
        givenLatest(99);

        assertError(() -> service.resurvey(OLD_ID, reason("x"), ACTOR_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);
        verify(bookingWorkflowService, never()).lockForUpdate(any());
    }

    @Test
    @DisplayName("Lịch chưa hoàn tất (CONFIRMED / IN_PROGRESS) → ERR_SURVEY_INVALID_STATUS")
    void testResurvey_NotCompleted() {
        for (SurveyStatus status : new SurveyStatus[]{SurveyStatus.ASSIGNED, SurveyStatus.CANCELLED}) {
            givenOldSurvey(status);

            assertError(() -> service.resurvey(OLD_ID, reason("x"), ACTOR_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        verify(quotationDraftService, never()).hasAcceptedQuotation(any());
    }

    @Test
    @DisplayName("Booking không ở SURVEYING / QUOTED (vd. đã hủy, đã duyệt) → ERR_SURVEY_BOOKING_INVALID_STATUS")
    void testResurvey_InvalidBookingStatus() {
        for (BookingStatus status : new BookingStatus[]{BookingStatus.CANCELLED, BookingStatus.QUOTED_PENDING_SCHEDULE, BookingStatus.PENDING_REVIEW}) {
            givenOldSurvey(SurveyStatus.SUBMITTED);
            givenLatest(OLD_ID);
            givenBooking(status);

            assertError(() -> service.resurvey(OLD_ID, reason("x"), ACTOR_ID), ErrorCode.ERR_SURVEY_BOOKING_INVALID_STATUS);
        }
        verify(quotationDraftService, never()).hasAcceptedQuotation(any());
    }

    @Test
    @DisplayName("Lịch mới bị validator chặn (trùng lịch MOVER) → lỗi lan ra để transaction hoàn tác các bước trước")
    void testResurvey_NewScheduleInvalid_Propagates() {
        givenOldSurvey(SurveyStatus.SUBMITTED);
        givenLatest(OLD_ID);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        when(bookingSurveyRepository.findFirstByBookingIdAndStatusIn(BOOKING_ID, SurveyStatus.ACTIVE)).thenReturn(Optional.empty());
        when(surveyScheduleValidator.validate(any())).thenThrow(new AppException(ErrorCode.ERR_SURVEY_STAFF_CONFLICT));

        assertError(() -> service.resurvey(OLD_ID, ResurveyRequest.builder().reason("x")
                .surveyDate(TODAY.plusDays(1)).timeSlotId(1).staffId(STAFF_ID).build(), ACTOR_ID), ErrorCode.ERR_SURVEY_STAFF_CONFLICT);
        verify(surveyQueryService, never()).getDetail(any());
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

    // ---------- Đơn đã có báo giá chưa cọc, chép danh sách đồ ----------

    @Test
    @DisplayName("Đơn đã có báo giá chưa cọc → về NEW_PENDING_SURVEY qua transitionStatus (ghi nhật ký SURVEY_RESURVEY); chép đồ từ lần cũ")
    void testResurvey_QuotedBooking_TransitionAndCopyItems() {
        BookingSurvey old = givenOldSurvey(SurveyStatus.SUBMITTED);
        givenLatest(OLD_ID);
        givenBooking(BookingStatus.SURVEYED_PENDING_CONFIRM);
        givenNewSurveyCanBeCreated();
        when(bookingSurveyRepository.findAllByBookingIdOrderByCreatedAtDesc(BOOKING_ID))
                .thenAnswer(inv -> List.of(BookingSurvey.builder().id(NEW_ID).build(), old));
        when(surveyItemRepository.findAllBySurveyIdOrderByIdAsc(OLD_ID)).thenReturn(List.of(
                SurveyItem.builder().id(1).survey(old).itemName("Tủ lạnh").quantity(1).isFragile(true).disassemblyRequired(false).build(),
                SurveyItem.builder().id(2).survey(old).itemName("Sofa").quantity(1).isFragile(false).disassemblyRequired(false).build()));

        service.resurvey(OLD_ID, reason("Khách mua thêm sofa"), ACTOR_ID);

        String detail = "Khảo sát lại từ lịch #40 (lịch mới #41, chép 2 món đồ): Khách mua thêm sofa";
        verify(bookingWorkflowService).transitionStatus(BOOKING_ID, BookingStatus.NEW_PENDING_SURVEY, ACTOR_ID,
                SurveyAuditAction.SURVEY_RESURVEY, detail);
        verify(bookingAuditLogger, never()).log(any(), any(), any(), any());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<SurveyItem>> copies = ArgumentCaptor.forClass(List.class);
        verify(surveyItemRepository).saveAll(copies.capture());
        assertThat(copies.getValue()).extracting(SurveyItem::getItemName).containsExactly("Tủ lạnh", "Sofa");
        assertThat(copies.getValue()).allSatisfy(item -> assertThat(item.getSurvey().getId()).isEqualTo(NEW_ID));
        assertThat(old.getStatus()).isEqualTo(SurveyStatus.SUBMITTED);
    }

    @Test
    @DisplayName("Đơn đã cọc (QUOTED_PENDING_SCHEDULE trở đi) → ERR_SURVEY_BOOKING_INVALID_STATUS, không tạo lần mới")
    void testResurvey_Deposited_Rejected() {
        givenOldSurvey(SurveyStatus.SUBMITTED);
        givenLatest(OLD_ID);
        givenBooking(BookingStatus.QUOTED_PENDING_SCHEDULE);

        assertError(() -> service.resurvey(OLD_ID, reason("x"), ACTOR_ID), ErrorCode.ERR_SURVEY_BOOKING_INVALID_STATUS);
        verify(bookingSurveyRepository, never()).saveAndFlush(any());
        verifyNoInteractions(quotationDraftService);
    }
}
