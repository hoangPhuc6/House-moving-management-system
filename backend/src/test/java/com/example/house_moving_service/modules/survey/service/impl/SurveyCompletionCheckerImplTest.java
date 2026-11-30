package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SurveyCompletionCheckerImplTest {

    private static final int BOOKING_ID = 7;
    private static final int SURVEY_ID = 40;

    @Mock
    private BookingSurveyRepository bookingSurveyRepository;
    @Mock
    private SurveyItemRepository surveyItemRepository;

    private SurveyCompletionCheckerImpl checker;

    @BeforeEach
    void setUp() {
        checker = new SurveyCompletionCheckerImpl(bookingSurveyRepository, surveyItemRepository);
    }

    private void givenLatest(SurveyStatus status, SurveyMethod method, long itemCount) {
        when(bookingSurveyRepository.findTopByBookingIdOrderByCreatedAtDesc(BOOKING_ID))
                .thenReturn(Optional.of(BookingSurvey.builder().id(SURVEY_ID).status(status).surveyMethod(method).build()));
        lenient().when(surveyItemRepository.countBySurveyId(SURVEY_ID)).thenReturn(itemCount);
    }

    @Test
    @DisplayName("Đơn chưa có lần khảo sát nào → false")
    void testNoSurvey() {
        when(bookingSurveyRepository.findTopByBookingIdOrderByCreatedAtDesc(BOOKING_ID)).thenReturn(Optional.empty());

        assertThat(checker.isLatestSurveyCompleted(BOOKING_ID)).isFalse();
    }

    @Test
    @DisplayName("ASSIGNED có đồ → true; ASSIGNED chưa có đồ → false")
    void testAssigned() {
        givenLatest(SurveyStatus.ASSIGNED, SurveyMethod.ON_SITE, 3);
        assertThat(checker.isLatestSurveyCompleted(BOOKING_ID)).isTrue();

        givenLatest(SurveyStatus.ASSIGNED, SurveyMethod.ON_SITE, 0);
        assertThat(checker.isLatestSurveyCompleted(BOOKING_ID)).isFalse();
    }

    @Test
    @DisplayName("PENDING qua ảnh có đồ → true; PENDING gọi video / tận nơi → false dù có đồ")
    void testPending() {
        givenLatest(SurveyStatus.PENDING, SurveyMethod.PHOTO, 2);
        assertThat(checker.isLatestSurveyCompleted(BOOKING_ID)).isTrue();

        for (SurveyMethod method : new SurveyMethod[]{SurveyMethod.VIDEO_CALL, SurveyMethod.ON_SITE}) {
            givenLatest(SurveyStatus.PENDING, method, 2);
            assertThat(checker.isLatestSurveyCompleted(BOOKING_ID)).as("method %s", method).isFalse();
        }
    }

    @Test
    @DisplayName("SUBMITTED → true (báo giá phiên bản sau), không cần đếm đồ")
    void testSubmitted() {
        when(bookingSurveyRepository.findTopByBookingIdOrderByCreatedAtDesc(BOOKING_ID)).thenReturn(Optional.of(
                BookingSurvey.builder().id(SURVEY_ID).status(SurveyStatus.SUBMITTED).surveyMethod(SurveyMethod.ON_SITE).build()));

        assertThat(checker.isLatestSurveyCompleted(BOOKING_ID)).isTrue();
        verify(surveyItemRepository, never()).countBySurveyId(any());
    }

    @Test
    @DisplayName("CANCELLED → false (lần khảo sát đã bỏ)")
    void testCancelled() {
        givenLatest(SurveyStatus.CANCELLED, SurveyMethod.PHOTO, 5);

        assertThat(checker.isLatestSurveyCompleted(BOOKING_ID)).isFalse();
    }
}
