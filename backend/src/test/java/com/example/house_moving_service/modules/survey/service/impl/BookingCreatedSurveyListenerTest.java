package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.event.BookingCreatedEvent;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingCreatedSurveyListenerTest {

    private static final int BOOKING_ID = 7;
    private static final int SLOT_ID = 1;
    private static final LocalDate DAY = LocalDate.of(2030, 3, 3);
    private static final LocalDateTime DESIRED_START = LocalDateTime.of(2030, 3, 10, 8, 0);
    private static final SurveyTimeSlot SLOT = SurveyTimeSlot.builder().id(SLOT_ID).label("Sáng").build();

    @Mock
    private BookingSurveyRepository bookingSurveyRepository;
    @Mock
    private BookingWorkflowService bookingWorkflowService;
    @Mock
    private SurveyScheduleValidator surveyScheduleValidator;

    private BookingCreatedSurveyListener listener;

    @BeforeEach
    void setUp() {
        listener = new BookingCreatedSurveyListener(bookingSurveyRepository, bookingWorkflowService, surveyScheduleValidator);
    }

    private BookingCreatedEvent event(ServiceMode mode, SurveyMethod method, LocalDate date, Integer slotId) {
        return BookingCreatedEvent.builder().bookingId(BOOKING_ID).customerUserId(10L).serviceMode(mode)
                .desiredStartAt(DESIRED_START).surveyMethod(method).surveyDate(date).surveyTimeSlotId(slotId).build();
    }

    private BookingSurvey captureSaved() {
        ArgumentCaptor<BookingSurvey> captor = ArgumentCaptor.forClass(BookingSurvey.class);
        verify(bookingSurveyRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("Tận nơi có ngày + khung giờ → kiểm lịch theo giờ chuyển nhà trong event, lưu PENDING đúng hình thức, ngày, khung giờ")
    void testOnSite_Created() {
        when(surveyScheduleValidator.validate(any())).thenReturn(SLOT);
        when(bookingWorkflowService.getReference(BOOKING_ID)).thenReturn(Booking.builder().id(BOOKING_ID).build());
        when(bookingSurveyRepository.save(any(BookingSurvey.class))).thenAnswer(inv -> inv.getArgument(0));

        listener.onBookingCreated(event(ServiceMode.FULL_PACKAGE, SurveyMethod.ON_SITE, DAY, SLOT_ID));

        verify(surveyScheduleValidator).validate(new ScheduleCheck(DAY, SLOT_ID, null, DESIRED_START, null));
        BookingSurvey saved = captureSaved();
        assertThat(saved.getBooking().getId()).isEqualTo(BOOKING_ID);
        assertThat(saved.getSurveyMethod()).isEqualTo(SurveyMethod.ON_SITE);
        assertThat(saved.getStatus()).isEqualTo(SurveyStatus.PENDING);
        assertThat(saved.getSurveyDate()).isEqualTo(DAY);
        assertThat(saved.getTimeSlot()).isSameAs(SLOT);
        assertThat(saved.getSurveyStaffId()).isNull();
    }

    @Test
    @DisplayName("Qua ảnh → không kiểm lịch, lưu PENDING không ngày, không khung giờ (bỏ qua nếu khách gửi kèm)")
    void testPhoto_NoSchedule() {
        when(bookingWorkflowService.getReference(BOOKING_ID)).thenReturn(Booking.builder().id(BOOKING_ID).build());
        when(bookingSurveyRepository.save(any(BookingSurvey.class))).thenAnswer(inv -> inv.getArgument(0));

        listener.onBookingCreated(event(ServiceMode.FULL_PACKAGE, SurveyMethod.PHOTO, DAY, SLOT_ID));

        verifyNoInteractions(surveyScheduleValidator);
        BookingSurvey saved = captureSaved();
        assertThat(saved.getSurveyMethod()).isEqualTo(SurveyMethod.PHOTO);
        assertThat(saved.getSurveyDate()).isNull();
        assertThat(saved.getTimeSlot()).isNull();
    }

    @Test
    @DisplayName("Gọi video / tận nơi thiếu ngày hoặc khung giờ → ERR_SURVEY_INVALID_DATE, không lưu")
    void testAppointmentWithoutSchedule_Rejected() {
        for (BookingCreatedEvent e : new BookingCreatedEvent[]{
                event(ServiceMode.FULL_PACKAGE, SurveyMethod.VIDEO_CALL, null, SLOT_ID),
                event(ServiceMode.FULL_PACKAGE, SurveyMethod.ON_SITE, DAY, null)}) {
            assertThatThrownBy(() -> listener.onBookingCreated(e))
                    .isInstanceOf(AppException.class)
                    .extracting(ex -> ((AppException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.ERR_SURVEY_INVALID_DATE);
        }
        verify(bookingSurveyRepository, never()).save(any());
    }

    @Test
    @DisplayName("Lịch không hợp lệ (validator báo lỗi) → lỗi lan ra để đơn không được lưu")
    void testValidatorFails_Propagates() {
        when(surveyScheduleValidator.validate(any())).thenThrow(new AppException(ErrorCode.ERR_SURVEY_TIME_SLOT_INACTIVE));

        assertThatThrownBy(() -> listener.onBookingCreated(event(ServiceMode.FULL_PACKAGE, SurveyMethod.VIDEO_CALL, DAY, SLOT_ID)))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.ERR_SURVEY_TIME_SLOT_INACTIVE);
        verify(bookingSurveyRepository, never()).save(any());
    }

    @Test
    @DisplayName("Đơn chỉ thuê xe (không có hình thức khảo sát) → bỏ qua, không tạo khảo sát")
    void testTruckOnly_Skipped() {
        listener.onBookingCreated(event(ServiceMode.TRUCK_ONLY, null, null, null));

        verifyNoInteractions(bookingSurveyRepository, bookingWorkflowService, surveyScheduleValidator);
    }
}
