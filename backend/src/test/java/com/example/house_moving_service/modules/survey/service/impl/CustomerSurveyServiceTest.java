package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.modules.survey.service.SurveyRadiusPolicy;
import com.example.house_moving_service.modules.survey.repository.SurveyAttachmentRepository;
import java.util.Optional;
import java.time.LocalDateTime;
import com.example.house_moving_service.modules.survey.dto.request.CustomerRescheduleSurveyRequest;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.survey.dto.response.CustomerSurveyResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.mapper.SurveyMapper;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.any;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerSurveyServiceTest {

    private static final int BOOKING_ID = 7;
    private static final long OWNER_ID = 21L;
    private static final long OTHER_CUSTOMER_ID = 22L;

    @Mock
    private BookingWorkflowService bookingWorkflowService;
    @Mock
    private BookingSurveyRepository bookingSurveyRepository;
    @Mock
    private SurveyScheduleValidator surveyScheduleValidator;
    @Mock
    private SurveyAttachmentRepository surveyAttachmentRepository;
    @Mock
    private SurveyRadiusPolicy surveyRadiusPolicy;

    @Mock
    private com.example.house_moving_service.modules.survey.repository.SurveyItemRepository surveyItemRepository;

    private CustomerSurveyServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CustomerSurveyServiceImpl(bookingWorkflowService, bookingSurveyRepository, new SurveyMapper(),
                surveyScheduleValidator, surveyAttachmentRepository, surveyRadiusPolicy,
                surveyItemRepository);
    }

    private void givenBookingOwnedBy(Long customerUserId) {
        when(bookingWorkflowService.getSnapshot(BOOKING_ID))
                .thenReturn(BookingSnapshot.builder().id(BOOKING_ID).customerUserId(customerUserId).build());
    }

    private static BookingSurvey confirmedSurvey() {
        return BookingSurvey.builder()
                .id(40).surveyMethod(SurveyMethod.ON_SITE).status(SurveyStatus.ASSIGNED)
                .surveyDate(LocalDate.of(2026, 11, 3))
                .timeSlot(SurveyTimeSlot.builder().id(1).label("Sáng").startTime(LocalTime.of(8, 0)).endTime(LocalTime.of(10, 0)).build())
                .surveyStaffId(108).surveyorUserId(8L).surveyorCode("MV001").surveyorName("Trần Mover")
                .assignNote("Khách dặn gọi trước")
                .build();
    }

    @Test
    @DisplayName("Chủ đơn xem được: ngày, khung giờ dạng chữ, tên nhân viên, trạng thái; theo thứ tự repository (mới nhất trước)")
    void testOwnerSeesSurveys() {
        givenBookingOwnedBy(OWNER_ID);
        BookingSurvey pending = BookingSurvey.builder().id(41).surveyMethod(SurveyMethod.VIDEO_CALL).status(SurveyStatus.PENDING).build();
        when(bookingSurveyRepository.findAllByBookingIdOrderByCreatedAtDesc(BOOKING_ID)).thenReturn(List.of(pending, confirmedSurvey()));
        when(surveyAttachmentRepository.countBySurveyId(41)).thenReturn(3L);

        List<CustomerSurveyResponse> result = service.getByBooking(BOOKING_ID, OWNER_ID);

        assertThat(result).extracting(CustomerSurveyResponse::getId).containsExactly(41, 40);
        CustomerSurveyResponse confirmed = result.get(1);
        assertThat(confirmed.getTimeSlotLabel()).isEqualTo("Sáng (08:00 - 10:00)");
        assertThat(confirmed.getStaffName()).isEqualTo("Trần Mover");
        assertThat(confirmed.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        CustomerSurveyResponse notScheduled = result.get(0);
        assertThat(notScheduled.getSurveyDate()).isNull();
        assertThat(notScheduled.getTimeSlotLabel()).isNull();
        assertThat(notScheduled.getStaffName()).isNull();
        // Số ảnh; cờ thao tác theo quy tắc: gọi video PENDING → đổi lịch, gửi ảnh được; tận nơi ASSIGNED → xin đổi lịch được
        assertThat(notScheduled.getAttachmentCount()).isEqualTo(3);
        assertThat(notScheduled.isCanReschedule()).isTrue();
        assertThat(notScheduled.isCanUploadPhotos()).isTrue();
        assertThat(confirmed.getAttachmentCount()).isZero();
        assertThat(confirmed.isCanReschedule()).isTrue();
        assertThat(confirmed.isCanUploadPhotos()).isFalse();
    }

    @Test
    @DisplayName("Cờ thao tác: qua ảnh PENDING → gửi ảnh được, không đổi lịch; đã nộp → không gì cả")
    void testFlags_PhotoAndSubmitted() {
        givenBookingOwnedBy(OWNER_ID);
        when(bookingSurveyRepository.findAllByBookingIdOrderByCreatedAtDesc(BOOKING_ID)).thenReturn(List.of(
                BookingSurvey.builder().id(42).surveyMethod(SurveyMethod.PHOTO).status(SurveyStatus.PENDING).build(),
                BookingSurvey.builder().id(43).surveyMethod(SurveyMethod.PHOTO).status(SurveyStatus.SUBMITTED).build()));

        List<CustomerSurveyResponse> result = service.getByBooking(BOOKING_ID, OWNER_ID);

        assertThat(result.get(0).isCanReschedule()).isFalse();
        assertThat(result.get(0).isCanUploadPhotos()).isTrue();
        assertThat(result.get(1).isCanReschedule()).isFalse();
        assertThat(result.get(1).isCanUploadPhotos()).isFalse();
    }

    @Test
    @DisplayName("Khách khác / đơn không có khách → ERR_BOOKING_FORBIDDEN, không truy vấn lịch khảo sát")
    void testNotOwner_Forbidden() {
        givenBookingOwnedBy(OTHER_CUSTOMER_ID);
        assertThatThrownBy(() -> service.getByBooking(BOOKING_ID, OWNER_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_FORBIDDEN);

        givenBookingOwnedBy(null);
        assertThatThrownBy(() -> service.getByBooking(BOOKING_ID, OWNER_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_FORBIDDEN);

        verifyNoInteractions(bookingSurveyRepository);
    }

    @Test
    @DisplayName("Đơn không tồn tại → lỗi ERR_BOOKING_NOT_FOUND từ booking lan ra")
    void testBookingNotFound() {
        when(bookingWorkflowService.getSnapshot(404)).thenThrow(new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, 404));

        assertThatThrownBy(() -> service.getByBooking(404, OWNER_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_NOT_FOUND);
    }

    @Test
    @DisplayName("DTO trả cho khách không có trường ghi chú nội bộ, tệp đính kèm, mã / id / SĐT nhân viên")
    void testNoInternalFields() {
        List<String> fields = Arrays.stream(CustomerSurveyResponse.class.getDeclaredFields()).map(Field::getName).toList();

        assertThat(fields).doesNotContain("note", "attachments", "staffCode", "staffId", "staffPhone", "staff");
        assertThat(fields).contains("staffName", "timeSlotLabel", "status");
    }

    // ---------- Kiểm yêu cầu đổi lịch của khách ----------

    private static final int SURVEY_ID = 40;
    private static final LocalDate OLD_DAY = LocalDate.of(2026, 11, 3);
    private static final LocalDate NEW_DAY = LocalDate.of(2026, 11, 5);
    private static final LocalDateTime DESIRED_START = LocalDateTime.of(2026, 11, 10, 8, 0);
    private static final SurveyTimeSlot MORNING = SurveyTimeSlot.builder().id(1).label("Sáng")
            .startTime(LocalTime.of(8, 30)).endTime(LocalTime.of(11, 30)).isActive(true).build();

    private void givenOpenBookingOwnedBy(Long customerUserId, BookingStatus status) {
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(BookingSnapshot.builder().id(BOOKING_ID)
                .customerUserId(customerUserId).status(status).desiredStartAt(DESIRED_START).build());
    }

    private BookingSurvey givenSurvey(SurveyStatus status, SurveyMethod method, int bookingId) {
        BookingSurvey survey = BookingSurvey.builder().id(SURVEY_ID).booking(Booking.builder().id(bookingId).build())
                .surveyMethod(method).status(status).surveyDate(OLD_DAY).timeSlot(MORNING).build();
        when(bookingSurveyRepository.findById(SURVEY_ID)).thenReturn(Optional.of(survey));
        return survey;
    }

    private static CustomerRescheduleSurveyRequest moveTo(LocalDate day, int slotId, String reason) {
        return CustomerRescheduleSurveyRequest.builder().surveyDate(day).timeSlotId(slotId).reason(reason).build();
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class).hasFieldOrPropertyWithValue("errorCode", expected);
    }

    @Test
    @DisplayName("checkReschedule: PENDING hay đã phân người đều xin được; kiểm lịch theo giờ chuyển nhà, chưa đổi gì")
    void testReschedule_Open_Allowed() {
        for (SurveyStatus status : List.of(SurveyStatus.PENDING, SurveyStatus.ASSIGNED)) {
            givenOpenBookingOwnedBy(OWNER_ID, BookingStatus.NEW_PENDING_SURVEY);
            BookingSurvey survey = givenSurvey(status, SurveyMethod.VIDEO_CALL, BOOKING_ID);

            assertThat(service.checkReschedule(BOOKING_ID, SURVEY_ID, moveTo(NEW_DAY, 2, null), OWNER_ID)).isEqualTo(SurveyMethod.VIDEO_CALL);

            assertThat(survey.getSurveyDate()).isEqualTo(OLD_DAY);
            assertThat(survey.getTimeSlot()).isSameAs(MORNING);
        }
        verify(surveyScheduleValidator, times(2)).validate(new ScheduleCheck(NEW_DAY, 2, null, DESIRED_START, SURVEY_ID));
        verify(bookingSurveyRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("checkReschedule: đã nộp kết quả → ERR_SURVEY_INVALID_STATUS")
    void testReschedule_Submitted_Rejected() {
        givenOpenBookingOwnedBy(OWNER_ID, BookingStatus.SURVEYED_PENDING_CONFIRM);
        givenSurvey(SurveyStatus.SUBMITTED, SurveyMethod.ON_SITE, BOOKING_ID);

        assertError(() -> service.checkReschedule(BOOKING_ID, SURVEY_ID, moveTo(NEW_DAY, 2, null), OWNER_ID),
                ErrorCode.ERR_SURVEY_INVALID_STATUS);
        verifyNoInteractions(surveyScheduleValidator);
    }

    @Test
    @DisplayName("checkReschedule: khảo sát qua ảnh (không có lịch hẹn) → ERR_SURVEY_INVALID_STATUS")
    void testReschedule_Photo_Rejected() {
        givenOpenBookingOwnedBy(OWNER_ID, BookingStatus.NEW_PENDING_SURVEY);
        givenSurvey(SurveyStatus.PENDING, SurveyMethod.PHOTO, BOOKING_ID);

        assertError(() -> service.checkReschedule(BOOKING_ID, SURVEY_ID, moveTo(NEW_DAY, 2, null), OWNER_ID),
                ErrorCode.ERR_SURVEY_INVALID_STATUS);
        verifyNoInteractions(surveyScheduleValidator);
    }

    @Test
    @DisplayName("checkReschedule: đơn của khách khác → ERR_BOOKING_FORBIDDEN, không đọc khảo sát")
    void testReschedule_NotOwner() {
        givenOpenBookingOwnedBy(OWNER_ID, BookingStatus.NEW_PENDING_SURVEY);

        assertError(() -> service.checkReschedule(BOOKING_ID, SURVEY_ID, moveTo(NEW_DAY, 2, null), OTHER_CUSTOMER_ID),
                ErrorCode.ERR_BOOKING_FORBIDDEN);
        verifyNoInteractions(bookingSurveyRepository, surveyScheduleValidator);
    }

    @Test
    @DisplayName("checkReschedule: khảo sát của đơn khác / không tồn tại → ERR_SURVEY_NOT_FOUND")
    void testReschedule_SurveyOfOtherBooking() {
        givenOpenBookingOwnedBy(OWNER_ID, BookingStatus.NEW_PENDING_SURVEY);
        givenSurvey(SurveyStatus.PENDING, SurveyMethod.VIDEO_CALL, 99);

        assertError(() -> service.checkReschedule(BOOKING_ID, SURVEY_ID, moveTo(NEW_DAY, 2, null), OWNER_ID),
                ErrorCode.ERR_SURVEY_NOT_FOUND);
        verifyNoInteractions(surveyScheduleValidator);
    }

    @Test
    @DisplayName("checkReschedule: đơn đã hủy → ERR_SURVEY_BOOKING_INVALID_STATUS")
    void testReschedule_BookingClosed() {
        givenOpenBookingOwnedBy(OWNER_ID, BookingStatus.CANCELLED);
        givenSurvey(SurveyStatus.PENDING, SurveyMethod.VIDEO_CALL, BOOKING_ID);

        assertError(() -> service.checkReschedule(BOOKING_ID, SURVEY_ID, moveTo(NEW_DAY, 2, null), OWNER_ID),
                ErrorCode.ERR_SURVEY_BOOKING_INVALID_STATUS);
    }

    @Test
    @DisplayName("checkReschedule: lịch không hợp lệ (ngày đã qua...) → lỗi của phần kiểm lịch, lịch cũ giữ nguyên")
    void testReschedule_InvalidSchedule() {
        givenOpenBookingOwnedBy(OWNER_ID, BookingStatus.NEW_PENDING_SURVEY);
        BookingSurvey survey = givenSurvey(SurveyStatus.PENDING, SurveyMethod.ON_SITE, BOOKING_ID);
        when(surveyScheduleValidator.validate(any())).thenThrow(new AppException(ErrorCode.ERR_SURVEY_INVALID_DATE, "ngày khảo sát đã qua"));

        assertError(() -> service.checkReschedule(BOOKING_ID, SURVEY_ID, moveTo(NEW_DAY, 2, null), OWNER_ID),
                ErrorCode.ERR_SURVEY_INVALID_DATE);
        assertThat(survey.getSurveyDate()).isEqualTo(OLD_DAY);
        assertThat(survey.getTimeSlot()).isSameAs(MORNING);
    }
}
