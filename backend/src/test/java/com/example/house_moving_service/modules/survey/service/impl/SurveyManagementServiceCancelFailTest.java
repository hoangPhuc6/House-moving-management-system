package com.example.house_moving_service.modules.survey.service.impl;

import java.util.List;
import org.mockito.ArgumentCaptor;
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
import com.example.house_moving_service.modules.survey.dto.request.CancelSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.FailSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.response.SurveyDetailResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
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

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.EnumSet;
import java.util.Optional;

import static org.mockito.Mockito.times;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SurveyManagementServiceCancelFailTest {

    private static final int SURVEY_ID = 40;
    private static final int BOOKING_ID = 7;
    private static final long ACTOR_ID = 3L;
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
    }

    private BookingSurvey givenSurvey(SurveyStatus status) {
        BookingSurvey survey = BookingSurvey.builder()
                .id(SURVEY_ID).booking(Booking.builder().id(BOOKING_ID).build())
                .surveyMethod(SurveyMethod.ON_SITE).status(status)
                .build();
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(survey));
        return survey;
    }

    private void givenBooking(BookingStatus status) {
        when(bookingWorkflowService.getSnapshot(BOOKING_ID))
                .thenReturn(BookingSnapshot.builder().id(BOOKING_ID).status(status).build());
    }

    private void givenDetailReturned() {
        when(surveyQueryService.getDetail(SURVEY_ID)).thenReturn(SurveyDetailResponse.builder().id(SURVEY_ID).build());
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", expected);
    }

    private static CancelSurveyRequest cancelReason(String reason) {
        return CancelSurveyRequest.builder().reason(reason).build();
    }

    private static FailSurveyRequest failReason(String reason) {
        return FailSurveyRequest.builder().reason(reason).build();
    }

    // ---------- cancel ----------

    @Test
    @DisplayName("cancel: PENDING / CONFIRMED → CANCELLED + nhật ký đơn SURVEY_CANCELLED; không đổi booking, không đụng báo giá")
    void testCancel_Success() {
        for (SurveyStatus status : new SurveyStatus[]{SurveyStatus.PENDING, SurveyStatus.ASSIGNED}) {
            BookingSurvey survey = givenSurvey(status);
            givenDetailReturned();

            service.cancel(SURVEY_ID, cancelReason("  Xếp nhầm lịch  "), ACTOR_ID);

            assertThat(survey.getStatus()).isEqualTo(SurveyStatus.CANCELLED);
        }
        verify(bookingAuditLogger, times(2)).log(BOOKING_ID, ACTOR_ID, SurveyAuditAction.SURVEY_CANCELLED, "Xếp nhầm lịch");
        verifyNoInteractions(quotationDraftService);
        verify(bookingWorkflowService, never()).changeStatus(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("cancel: SUBMITTED / CANCELLED → ERR_SURVEY_INVALID_STATUS, không lưu")
    void testCancel_InvalidStatus() {
        for (SurveyStatus status : new SurveyStatus[]{SurveyStatus.SUBMITTED, SurveyStatus.CANCELLED}) {
            givenSurvey(status);

            assertError(() -> service.cancel(SURVEY_ID, cancelReason("x"), ACTOR_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        verify(bookingSurveyRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("cancel: không tồn tại → ERR_SURVEY_NOT_FOUND")
    void testCancel_NotFound() {
        when(bookingSurveyRepository.findByIdForUpdate(99)).thenReturn(Optional.empty());

        assertError(() -> service.cancel(99, cancelReason("x"), ACTOR_ID), ErrorCode.ERR_SURVEY_NOT_FOUND);
    }

    // ---------- fail ----------

    private static final int NEW_ID = 41;

    // Lần mới lưu xong có id NEW_ID; đơn có [lần mới, lần cũ]
    private void givenNewSurveyCreated(BookingSurvey old) {
        when(bookingWorkflowService.getReference(BOOKING_ID)).thenReturn(Booking.builder().id(BOOKING_ID).build());
        when(bookingSurveyRepository.saveAndFlush(any(BookingSurvey.class))).thenAnswer(inv -> {
            BookingSurvey saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(NEW_ID);
            }
            return saved;
        });
        when(bookingSurveyRepository.findAllByBookingIdOrderByCreatedAtDesc(BOOKING_ID))
                .thenAnswer(inv -> List.of(BookingSurvey.builder().id(NEW_ID).build(), old));
        when(surveyQueryService.getDetail(NEW_ID)).thenReturn(SurveyDetailResponse.builder().id(NEW_ID).build());
    }

    @Test
    @DisplayName("fail: ASSIGNED → lần cũ CANCELLED, tự tạo lần mới PENDING cùng hình thức (chưa có lịch, người), chép đồ; trả lần mới")
    void testFail_CreatesNextSurvey() {
        BookingSurvey old = givenSurvey(SurveyStatus.ASSIGNED);
        old.setSurveyDate(java.time.LocalDate.of(2026, 11, 3));
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        givenNewSurveyCreated(old);
        when(surveyItemRepository.findAllBySurveyIdOrderByIdAsc(SURVEY_ID)).thenReturn(List.of(
                SurveyItem.builder().id(1).survey(old).itemName("Tủ lạnh").quantity(1).isFragile(true)
                        .disassemblyRequired(false).note("Hai cánh").pickupCondition("x").build(),
                SurveyItem.builder().id(2).survey(old).itemName("Giường").quantity(2).isFragile(false)
                        .disassemblyRequired(true).build()));

        SurveyDetailResponse result = service.fail(SURVEY_ID, failReason(" Khách vắng nhà "), ACTOR_ID);

        assertThat(result.getId()).isEqualTo(NEW_ID);
        assertThat(old.getStatus()).isEqualTo(SurveyStatus.CANCELLED);
        ArgumentCaptor<BookingSurvey> saved = ArgumentCaptor.forClass(BookingSurvey.class);
        verify(bookingSurveyRepository, times(2)).saveAndFlush(saved.capture());
        BookingSurvey next = saved.getAllValues().get(1);
        assertThat(next.getStatus()).isEqualTo(SurveyStatus.PENDING);
        assertThat(next.getSurveyMethod()).isEqualTo(SurveyMethod.ON_SITE);
        assertThat(next.getSurveyDate()).isNull();
        assertThat(next.getTimeSlot()).isNull();
        assertThat(next.hasSurveyor()).isFalse();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<SurveyItem>> copies = ArgumentCaptor.forClass(List.class);
        verify(surveyItemRepository).saveAll(copies.capture());
        assertThat(copies.getValue()).extracting(SurveyItem::getItemName).containsExactly("Tủ lạnh", "Giường");
        assertThat(copies.getValue()).allSatisfy(item -> {
            assertThat(item.getSurvey()).isSameAs(next);
            assertThat(item.getId()).isNull();
            assertThat(item.getPickupCondition()).isNull();
        });
        assertThat(copies.getValue().get(0).getNote()).isEqualTo("Hai cánh");
        assertThat(copies.getValue().get(1).getDisassemblyRequired()).isTrue();
        verify(bookingAuditLogger).log(BOOKING_ID, ACTOR_ID, SurveyAuditAction.SURVEY_FAILED,
                "Lịch #40 (lịch mới #41, chép 2 món đồ): Khách vắng nhà");
        verify(quotationDraftService).expireDraft(BOOKING_ID, "Khảo sát thất bại: Khách vắng nhà");
        // Đơn không đổi trạng thái khi khảo sát thất bại
        verify(bookingWorkflowService, never()).changeStatus(any(), any(), any(), any(), any());
        verify(bookingWorkflowService, never()).transitionStatus(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("fail: lần cũ chưa có đồ → chép từ lần gần nhất có đồ trước đó; không lần nào có đồ → không chép")
    void testFail_CopyFromLatestWithItems() {
        BookingSurvey old = givenSurvey(SurveyStatus.ASSIGNED);
        givenBooking(BookingStatus.NEW_PENDING_SURVEY);
        givenNewSurveyCreated(old);
        BookingSurvey older = BookingSurvey.builder().id(30).build();
        when(bookingSurveyRepository.findAllByBookingIdOrderByCreatedAtDesc(BOOKING_ID))
                .thenAnswer(inv -> List.of(BookingSurvey.builder().id(NEW_ID).build(), old, older));
        when(surveyItemRepository.findAllBySurveyIdOrderByIdAsc(SURVEY_ID)).thenReturn(List.of());
        when(surveyItemRepository.findAllBySurveyIdOrderByIdAsc(30)).thenReturn(List.of(
                SurveyItem.builder().id(9).survey(older).itemName("Sofa").quantity(1).build()));

        service.fail(SURVEY_ID, failReason("Không vào được chung cư"), ACTOR_ID);

        verify(bookingAuditLogger).log(BOOKING_ID, ACTOR_ID, SurveyAuditAction.SURVEY_FAILED,
                "Lịch #40 (lịch mới #41, chép 1 món đồ): Không vào được chung cư");
    }

    @Test
    @DisplayName("fail: PENDING / SUBMITTED / CANCELLED → ERR_SURVEY_INVALID_STATUS, không tạo lần mới, không đụng booking / báo giá")
    void testFail_InvalidStatus() {
        for (SurveyStatus status : new SurveyStatus[]{SurveyStatus.PENDING, SurveyStatus.SUBMITTED, SurveyStatus.CANCELLED}) {
            givenSurvey(status);

            assertError(() -> service.fail(SURVEY_ID, failReason("x"), ACTOR_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        verifyNoInteractions(quotationDraftService, bookingWorkflowService, surveyItemRepository);
        verify(bookingSurveyRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("fail: đơn đã hủy → ERR_SURVEY_BOOKING_INVALID_STATUS, không tạo lần mới")
    void testFail_BookingCancelled() {
        givenSurvey(SurveyStatus.ASSIGNED);
        givenBooking(BookingStatus.CANCELLED);

        assertError(() -> service.fail(SURVEY_ID, failReason("x"), ACTOR_ID), ErrorCode.ERR_SURVEY_BOOKING_INVALID_STATUS);
        verifyNoInteractions(quotationDraftService);
        verify(bookingSurveyRepository, never()).saveAndFlush(any());
    }
}
