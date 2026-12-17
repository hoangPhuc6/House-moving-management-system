package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.modules.survey.util.SurveyAuditAction;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.quotation.service.QuotationDraftService;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingCancelledSurveyListenerTest {

    private static final int BOOKING_ID = 7;
    private static final int SURVEY_ID = 40;
    private static final long ACTOR_ID = 12L;

    @Mock
    private BookingSurveyRepository bookingSurveyRepository;
    @Mock
    private QuotationDraftService quotationDraftService;
    @Mock
    private BookingAuditLogger bookingAuditLogger;

    private BookingCancelledSurveyListener listener;

    @BeforeEach
    void setUp() {
        listener = new BookingCancelledSurveyListener(bookingSurveyRepository, quotationDraftService, bookingAuditLogger);
    }

    private BookingSurvey survey(SurveyStatus status) {
        return BookingSurvey.builder().id(SURVEY_ID).booking(Booking.builder().id(BOOKING_ID).build())
                .surveyMethod(SurveyMethod.ON_SITE).status(status).build();
    }

    // Lần tìm đầu thấy lịch đang hoạt động; lần đọc có khóa trả trạng thái mới nhất (lockedState)
    private BookingSurvey givenActiveSurvey(SurveyStatus foundState, SurveyStatus lockedState) {
        when(bookingSurveyRepository.findFirstByBookingIdAndStatusIn(BOOKING_ID, SurveyStatus.ACTIVE))
                .thenReturn(Optional.of(survey(foundState)));
        BookingSurvey locked = survey(lockedState);
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(locked));
        return locked;
    }

    @Test
    @DisplayName("Có lịch CONFIRMED → CANCELLED, nhật ký đơn 'Đơn hàng bị hủy: lý do'; báo giá đang mở (DRAFT + SENT) hết hiệu lực")
    void testConfirmedSurvey_Cancelled() {
        BookingSurvey locked = givenActiveSurvey(SurveyStatus.ASSIGNED, SurveyStatus.ASSIGNED);

        listener.onBookingCancelled(new BookingCancelledEvent(BOOKING_ID, ACTOR_ID, " Khách đổi ý "));

        assertThat(locked.getStatus()).isEqualTo(SurveyStatus.CANCELLED);
        verify(bookingAuditLogger).log(BOOKING_ID, ACTOR_ID, SurveyAuditAction.SURVEY_CANCELLED,
                "Lịch #40: Đơn hàng bị hủy: Khách đổi ý");
        verify(bookingSurveyRepository).save(locked);
        verify(quotationDraftService).expireOpenQuotations(BOOKING_ID, "Đơn hàng bị hủy: Khách đổi ý");
    }

    @Test
    @DisplayName("Không có lịch đang hoạt động → không lỗi, không khóa; vẫn cho báo giá hết hiệu lực")
    void testNoActiveSurvey() {
        when(bookingSurveyRepository.findFirstByBookingIdAndStatusIn(BOOKING_ID, SurveyStatus.ACTIVE))
                .thenReturn(Optional.empty());

        listener.onBookingCancelled(new BookingCancelledEvent(BOOKING_ID, ACTOR_ID, "Khách đổi ý"));

        verify(bookingSurveyRepository, never()).findByIdForUpdate(any());
        verify(bookingSurveyRepository, never()).save(any());
        verify(quotationDraftService).expireOpenQuotations(BOOKING_ID, "Đơn hàng bị hủy: Khách đổi ý");
    }

    @Test
    @DisplayName("Lịch vừa được hoàn tất ngay trước khi khóa → không ghi đè trạng thái COMPLETED")
    void testSurveyFinishedBeforeLock_NotOverwritten() {
        BookingSurvey locked = givenActiveSurvey(SurveyStatus.ASSIGNED, SurveyStatus.SUBMITTED);

        listener.onBookingCancelled(new BookingCancelledEvent(BOOKING_ID, ACTOR_ID, "Khách đổi ý"));

        assertThat(locked.getStatus()).isEqualTo(SurveyStatus.SUBMITTED);
        verifyNoInteractions(bookingAuditLogger);
        verify(bookingSurveyRepository, never()).save(any());
    }

    @Test
    @DisplayName("Event không có lý do → nhật ký đơn chỉ ghi 'Đơn hàng bị hủy'")
    void testNoReason() {
        BookingSurvey locked = givenActiveSurvey(SurveyStatus.PENDING, SurveyStatus.PENDING);

        listener.onBookingCancelled(new BookingCancelledEvent(BOOKING_ID, ACTOR_ID, null));

        verify(bookingAuditLogger).log(BOOKING_ID, ACTOR_ID, SurveyAuditAction.SURVEY_CANCELLED, "Lịch #40: Đơn hàng bị hủy");
        verify(quotationDraftService).expireOpenQuotations(BOOKING_ID, "Đơn hàng bị hủy");
    }
}
