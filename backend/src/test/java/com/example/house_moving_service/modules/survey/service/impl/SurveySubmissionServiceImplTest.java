package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.util.SurveyAuditAction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SurveySubmissionServiceImplTest {

    private static final int BOOKING_ID = 7;
    private static final int SURVEY_ID = 40;
    private static final long ACTOR_ID = 8L;

    @Mock
    private BookingSurveyRepository bookingSurveyRepository;
    @Mock
    private SurveyItemRepository surveyItemRepository;
    @Mock
    private BookingAuditLogger bookingAuditLogger;

    private SurveySubmissionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SurveySubmissionServiceImpl(bookingSurveyRepository, surveyItemRepository, bookingAuditLogger);
    }

    private BookingSurvey givenSurvey(SurveyStatus status, SurveyMethod method) {
        BookingSurvey survey = BookingSurvey.builder().id(SURVEY_ID).booking(Booking.builder().id(BOOKING_ID).build())
                .status(status).surveyMethod(method).build();
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(survey));
        return survey;
    }

    private void givenLatestIs(BookingSurvey latest) {
        when(bookingSurveyRepository.findTopByBookingIdOrderByCreatedAtDesc(BOOKING_ID)).thenReturn(Optional.of(latest));
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class).hasFieldOrPropertyWithValue("errorCode", expected);
    }

    @Test
    @DisplayName("ASSIGNED, mới nhất, có đồ → SUBMITTED, lưu, ghi nhật ký SURVEY_SUBMITTED kèm số món")
    void testMarkSubmitted_Assigned() {
        BookingSurvey survey = givenSurvey(SurveyStatus.ASSIGNED, SurveyMethod.ON_SITE);
        givenLatestIs(survey);
        when(surveyItemRepository.countBySurveyId(SURVEY_ID)).thenReturn(3L);

        service.markSubmitted(SURVEY_ID, ACTOR_ID);

        assertThat(survey.getStatus()).isEqualTo(SurveyStatus.SUBMITTED);
        verify(bookingSurveyRepository).saveAndFlush(survey);
        verify(bookingAuditLogger).log(BOOKING_ID, ACTOR_ID, SurveyAuditAction.SURVEY_SUBMITTED, "Lịch #40: 3 món đồ");
    }

    @Test
    @DisplayName("Qua ảnh, PENDING (chưa phân người), có đồ → SUBMITTED")
    void testMarkSubmitted_PhotoPending() {
        BookingSurvey survey = givenSurvey(SurveyStatus.PENDING, SurveyMethod.PHOTO);
        givenLatestIs(survey);
        when(surveyItemRepository.countBySurveyId(SURVEY_ID)).thenReturn(1L);

        service.markSubmitted(SURVEY_ID, ACTOR_ID);

        assertThat(survey.getStatus()).isEqualTo(SurveyStatus.SUBMITTED);
    }

    @Test
    @DisplayName("Chưa có món đồ nào → ERR_SURVEY_RESULT_INCOMPLETE, giữ trạng thái, không ghi nhật ký")
    void testMarkSubmitted_NoItems() {
        BookingSurvey survey = givenSurvey(SurveyStatus.ASSIGNED, SurveyMethod.VIDEO_CALL);
        givenLatestIs(survey);
        when(surveyItemRepository.countBySurveyId(SURVEY_ID)).thenReturn(0L);

        assertError(() -> service.markSubmitted(SURVEY_ID, ACTOR_ID), ErrorCode.ERR_SURVEY_RESULT_INCOMPLETE);
        assertThat(survey.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        verify(bookingSurveyRepository, never()).saveAndFlush(any());
        verifyNoInteractions(bookingAuditLogger);
    }

    @Test
    @DisplayName("Đã SUBMITTED → không làm gì (gửi báo giá phiên bản sau)")
    void testMarkSubmitted_AlreadySubmitted() {
        givenSurvey(SurveyStatus.SUBMITTED, SurveyMethod.ON_SITE);

        service.markSubmitted(SURVEY_ID, ACTOR_ID);

        verify(bookingSurveyRepository, never()).saveAndFlush(any());
        verifyNoInteractions(surveyItemRepository, bookingAuditLogger);
    }

    @Test
    @DisplayName("CANCELLED, hoặc PENDING gọi video / tận nơi → ERR_SURVEY_INVALID_STATUS")
    void testMarkSubmitted_InvalidStatus() {
        givenSurvey(SurveyStatus.CANCELLED, SurveyMethod.PHOTO);
        assertError(() -> service.markSubmitted(SURVEY_ID, ACTOR_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);

        for (SurveyMethod method : new SurveyMethod[]{SurveyMethod.VIDEO_CALL, SurveyMethod.ON_SITE}) {
            givenSurvey(SurveyStatus.PENDING, method);
            assertError(() -> service.markSubmitted(SURVEY_ID, ACTOR_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        verifyNoInteractions(surveyItemRepository, bookingAuditLogger);
    }

    @Test
    @DisplayName("Không phải lần khảo sát mới nhất của đơn → ERR_SURVEY_INVALID_STATUS")
    void testMarkSubmitted_NotLatest() {
        givenSurvey(SurveyStatus.ASSIGNED, SurveyMethod.ON_SITE);
        givenLatestIs(BookingSurvey.builder().id(41).build());

        assertError(() -> service.markSubmitted(SURVEY_ID, ACTOR_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);
        verifyNoInteractions(surveyItemRepository);
    }

    @Test
    @DisplayName("Không tồn tại → ERR_SURVEY_NOT_FOUND")
    void testMarkSubmitted_NotFound() {
        when(bookingSurveyRepository.findByIdForUpdate(99)).thenReturn(Optional.empty());

        assertError(() -> service.markSubmitted(99, ACTOR_ID), ErrorCode.ERR_SURVEY_NOT_FOUND);
    }
}
