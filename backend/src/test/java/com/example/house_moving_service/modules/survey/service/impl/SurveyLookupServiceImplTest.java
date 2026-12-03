package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.survey.dto.response.SurveyAttachmentResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveySnapshot;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.mapper.SurveyMapper;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.service.SurveyAttachmentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SurveyLookupServiceImplTest {

    private static final int BOOKING_ID = 7;

    @Mock
    private BookingSurveyRepository bookingSurveyRepository;
    @Mock
    private SurveyItemRepository surveyItemRepository;
    @Mock
    private SurveyAttachmentService surveyAttachmentService;

    private SurveyLookupServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SurveyLookupServiceImpl(bookingSurveyRepository, surveyItemRepository, surveyAttachmentService, new SurveyMapper());
    }

    private static BookingSurvey survey(int id, SurveyStatus status) {
        return BookingSurvey.builder().id(id).booking(Booking.builder().id(BOOKING_ID).build())
                .surveyMethod(SurveyMethod.ON_SITE).status(status).build();
    }

    @Test
    @DisplayName("findLatestSurvey: lần mới nhất kèm ngày, khung giờ, người khảo sát, số món đồ; chưa có lần nào → rỗng")
    void testFindLatestSurvey() {
        BookingSurvey latest = survey(41, SurveyStatus.ASSIGNED);
        latest.setSurveyDate(LocalDate.of(2026, 11, 5));
        latest.setTimeSlot(SurveyTimeSlot.builder().id(1).label("Sáng").startTime(LocalTime.of(8, 30)).endTime(LocalTime.of(11, 30)).build());
        latest.assignSurveyor(108, 8L, "Trần Văn Hùng", "NV-014");
        when(bookingSurveyRepository.findTopByBookingIdOrderByCreatedAtDesc(BOOKING_ID)).thenReturn(Optional.of(latest));
        when(surveyItemRepository.countBySurveyId(41)).thenReturn(3L);

        SurveySnapshot snapshot = service.findLatestSurvey(BOOKING_ID).orElseThrow();

        assertThat(snapshot.id()).isEqualTo(41);
        assertThat(snapshot.bookingId()).isEqualTo(BOOKING_ID);
        assertThat(snapshot.status()).isEqualTo(SurveyStatus.ASSIGNED);
        assertThat(snapshot.timeSlotLabel()).isEqualTo("Sáng (08:30 - 11:30)");
        assertThat(snapshot.surveyorUserId()).isEqualTo(8L);
        assertThat(snapshot.surveyorName()).isEqualTo("Trần Văn Hùng");
        assertThat(snapshot.itemCount()).isEqualTo(3);

        when(bookingSurveyRepository.findTopByBookingIdOrderByCreatedAtDesc(99)).thenReturn(Optional.empty());
        assertThat(service.findLatestSurvey(99)).isEmpty();
    }

    @Test
    @DisplayName("findLatestSubmittedSurvey: bỏ qua lần mới chưa nộp, lấy lần SUBMITTED gần nhất; không có → rỗng")
    void testFindLatestSubmittedSurvey() {
        when(bookingSurveyRepository.findAllByBookingIdOrderByCreatedAtDesc(BOOKING_ID)).thenReturn(List.of(
                survey(42, SurveyStatus.PENDING), survey(41, SurveyStatus.SUBMITTED), survey(40, SurveyStatus.SUBMITTED)));

        assertThat(service.findLatestSubmittedSurvey(BOOKING_ID)).map(SurveySnapshot::id).contains(41);

        when(bookingSurveyRepository.findAllByBookingIdOrderByCreatedAtDesc(8)).thenReturn(List.of(survey(50, SurveyStatus.CANCELLED)));
        assertThat(service.findLatestSubmittedSurvey(8)).isEmpty();
    }

    @Test
    @DisplayName("getItems: danh sách đồ theo thứ tự ghi; lần khảo sát không tồn tại → ERR_SURVEY_NOT_FOUND")
    void testGetItems() {
        BookingSurvey s = survey(41, SurveyStatus.SUBMITTED);
        when(bookingSurveyRepository.findById(41)).thenReturn(Optional.of(s));
        when(surveyItemRepository.findAllBySurveyIdOrderByIdAsc(41)).thenReturn(List.of(
                SurveyItem.builder().id(1).survey(s).itemName("Tủ lạnh").quantity(1).isFragile(true).disassemblyRequired(false).build(),
                SurveyItem.builder().id(2).survey(s).itemName("Giường").quantity(2).isFragile(false).disassemblyRequired(true).build()));

        assertThat(service.getItems(41)).extracting(SurveyItemResponse::getItemName).containsExactly("Tủ lạnh", "Giường");

        when(bookingSurveyRepository.findById(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getItems(99))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_SURVEY_NOT_FOUND);
    }

    @Test
    @DisplayName("getAttachments: đọc như phía quản lý (mọi tệp của lần khảo sát)")
    void testGetAttachments() {
        List<SurveyAttachmentResponse> files = List.of(SurveyAttachmentResponse.builder().id(100).build());
        when(surveyAttachmentService.list(41, null, true)).thenReturn(files);

        assertThat(service.getAttachments(41)).isSameAs(files);
        verifyNoInteractions(surveyItemRepository);
    }

    @Test
    @DisplayName("getSurvey: không tồn tại → ERR_SURVEY_NOT_FOUND")
    void testGetSurvey_NotFound() {
        when(bookingSurveyRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getSurvey(99))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_SURVEY_NOT_FOUND);
    }
}
