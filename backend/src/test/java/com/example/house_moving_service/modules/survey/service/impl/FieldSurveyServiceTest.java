package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.modules.survey.repository.SurveyAttachmentRepository;
import org.mockito.ArgumentCaptor;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingRouteResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.survey.config.SurveyClockConfig;
import com.example.house_moving_service.modules.survey.config.SurveyProperties;
import com.example.house_moving_service.modules.survey.dto.request.FailSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.SurveyItemRequest;
import com.example.house_moving_service.modules.survey.dto.response.FieldSurveyResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.mapper.SurveyMapper;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.service.SurveyManagementService;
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
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FieldSurveyServiceTest {

    private static final long MOVER_ID = 8L;
    private static final long OTHER_MOVER_ID = 9L;
    private static final int SURVEY_ID = 40;
    private static final int BOOKING_ID = 7;
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 2);
    private static final Clock CLOCK = Clock.fixed(
            ZonedDateTime.of(TODAY, LocalTime.of(9, 0), SurveyClockConfig.BUSINESS_ZONE).toInstant(),
            SurveyClockConfig.BUSINESS_ZONE);

    @Mock
    private BookingSurveyRepository bookingSurveyRepository;
    @Mock
    private BookingWorkflowService bookingWorkflowService;
    @Mock
    private SurveyItemRepository surveyItemRepository;
    @Mock
    private SurveyAttachmentRepository surveyAttachmentRepository;
    @Mock
    private SurveyManagementService surveyManagementService;

    private FieldSurveyServiceImpl service;
    private SurveyProperties surveyProperties;

    @BeforeEach
    void setUp() {
        surveyProperties = new SurveyProperties();
        service = new FieldSurveyServiceImpl(bookingSurveyRepository, bookingWorkflowService,
                surveyItemRepository, surveyManagementService, new SurveyMapper(),
                new SurveySummaryEnricher(surveyAttachmentRepository, surveyProperties, CLOCK), CLOCK);
    }

    private static BookingSurvey survey(SurveyStatus status, Long staffId) {
        return BookingSurvey.builder()
                .id(SURVEY_ID)
                .booking(Booking.builder().id(BOOKING_ID).bookingCode("BK-0007").build())
                .surveyMethod(SurveyMethod.ON_SITE).status(status).surveyDate(TODAY)
                .surveyStaffId(staffId != null ? 100 + (int) (long) staffId : null).surveyorUserId(staffId)
                .build();
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", expected);
    }

    // ---------- getMySurveys ----------

    @Test
    @DisplayName("getMySurveys: không truyền ngày → hôm nay đến 7 ngày sau, mọi trạng thái, chỉ lịch của người gọi")
    void testGetMySurveys_Defaults() {
        when(bookingSurveyRepository.findByStaffAndDateRange(MOVER_ID, TODAY, TODAY.plusDays(7), EnumSet.allOf(SurveyStatus.class)))
                .thenReturn(List.of(survey(SurveyStatus.ASSIGNED, MOVER_ID)));

        assertThat(service.getMySurveys(MOVER_ID, null, null, null))
                .singleElement()
                .satisfies(s -> assertThat(s.getBookingCode()).isEqualTo("BK-0007"));
    }

    @Test
    @DisplayName("getMySurveys: chỉ truyền from → to = from + 7; lọc theo một trạng thái")
    void testGetMySurveys_FromAndStatus() {
        LocalDate from = TODAY.plusDays(3);
        when(bookingSurveyRepository.findByStaffAndDateRange(MOVER_ID, from, from.plusDays(7), EnumSet.of(SurveyStatus.SUBMITTED)))
                .thenReturn(List.of());

        assertThat(service.getMySurveys(MOVER_ID, from, null, SurveyStatus.SUBMITTED)).isEmpty();
    }

    @Test
    @DisplayName("getMySurveys: to trước from → ERR_INVALID_INPUT; khoảng hơn 31 ngày → ERR_INVALID_INPUT")
    void testGetMySurveys_InvalidRange() {
        assertError(() -> service.getMySurveys(MOVER_ID, TODAY, TODAY.minusDays(1), null), ErrorCode.ERR_INVALID_INPUT);
        assertError(() -> service.getMySurveys(MOVER_ID, TODAY, TODAY.plusDays(32), null), ErrorCode.ERR_INVALID_INPUT);
        verifyNoInteractions(bookingSurveyRepository);
    }

    @Test
    @DisplayName("getMySurveys: đúng 31 ngày vẫn được")
    void testGetMySurveys_MaxRangeAllowed() {
        when(bookingSurveyRepository.findByStaffAndDateRange(any(), any(), any(), any())).thenReturn(List.of());

        assertThat(service.getMySurveys(MOVER_ID, TODAY, TODAY.plusDays(31), null)).isEmpty();
    }

    // ---------- getMySurvey ----------

    private void givenBookingData() {
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(BookingSnapshot.builder()
                .id(BOOKING_ID).bookingCode("BK-0007").contactName("Nguyễn Văn A").contactPhone("0901234567")
                .desiredStartAt(TODAY.plusDays(6).atTime(8, 0)).note("Gọi trước 30 phút").build());
        when(bookingWorkflowService.getRoute(BOOKING_ID))
                .thenReturn(BookingRouteResponse.builder().pickupAddress("12 Lê Lợi, Q1").build());
    }

    @Test
    @DisplayName("getMySurvey: lịch ASSIGNED của mình → có liên hệ, tuyến đường, danh sách đồ của lịch theo thứ tự ghi")
    void testGetMySurvey_WithItems() {
        BookingSurvey s = survey(SurveyStatus.ASSIGNED, MOVER_ID);
        when(bookingSurveyRepository.findById(SURVEY_ID)).thenReturn(Optional.of(s));
        givenBookingData();
        when(surveyItemRepository.findAllBySurveyIdOrderByIdAsc(SURVEY_ID)).thenReturn(List.of(
                SurveyItem.builder().id(1).survey(s).itemName("Tủ lạnh").quantity(1).isFragile(true).build(),
                SurveyItem.builder().id(2).survey(s).itemName("Sofa").quantity(1).build()));

        FieldSurveyResponse result = service.getMySurvey(SURVEY_ID, MOVER_ID);

        assertThat(result.getBooking().getContactPhone()).isEqualTo("0901234567");
        assertThat(result.getBooking().getNote()).isEqualTo("Gọi trước 30 phút");
        assertThat(result.getRoute().getPickupAddress()).isEqualTo("12 Lê Lợi, Q1");
        assertThat(result.getItems()).extracting(SurveyItemResponse::getItemName).containsExactly("Tủ lạnh", "Sofa");
        assertThat(result.getItems().get(0).getIsFragile()).isTrue();
    }

    @Test
    @DisplayName("getMySurvey: lịch đã nộp (SUBMITTED) vẫn xem được danh sách đồ của chính nó")
    void testGetMySurvey_Submitted_OwnItems() {
        BookingSurvey s = survey(SurveyStatus.SUBMITTED, MOVER_ID);
        when(bookingSurveyRepository.findById(SURVEY_ID)).thenReturn(Optional.of(s));
        givenBookingData();
        when(surveyItemRepository.findAllBySurveyIdOrderByIdAsc(SURVEY_ID)).thenReturn(List.of(
                SurveyItem.builder().id(3).survey(s).itemName("Bàn học").quantity(2).build()));

        assertThat(service.getMySurvey(SURVEY_ID, MOVER_ID).getItems())
                .extracting(SurveyItemResponse::getItemName).containsExactly("Bàn học");
    }

    @Test
    @DisplayName("getMySurvey: lịch của MOVER khác / chưa phân công → ERR_SURVEY_FORBIDDEN, không lộ dữ liệu đơn")
    void testGetMySurvey_NotOwner() {
        when(bookingSurveyRepository.findById(SURVEY_ID)).thenReturn(Optional.of(survey(SurveyStatus.ASSIGNED, OTHER_MOVER_ID)));
        assertError(() -> service.getMySurvey(SURVEY_ID, MOVER_ID), ErrorCode.ERR_SURVEY_FORBIDDEN);

        when(bookingSurveyRepository.findById(SURVEY_ID)).thenReturn(Optional.of(survey(SurveyStatus.PENDING, null)));
        assertError(() -> service.getMySurvey(SURVEY_ID, MOVER_ID), ErrorCode.ERR_SURVEY_FORBIDDEN);

        verifyNoInteractions(bookingWorkflowService);
    }

    @Test
    @DisplayName("getMySurvey: không tồn tại → ERR_SURVEY_NOT_FOUND")
    void testGetMySurvey_NotFound() {
        when(bookingSurveyRepository.findById(99)).thenReturn(Optional.empty());

        assertError(() -> service.getMySurvey(99, MOVER_ID), ErrorCode.ERR_SURVEY_NOT_FOUND);
    }

    // ---------- addItem / updateItem / deleteItem ----------

    private BookingSurvey givenSurveyForEditing(SurveyStatus status, Long staffId) {
        BookingSurvey s = survey(status, staffId);
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(s));
        return s;
    }

    private static SurveyItemRequest sofa() {
        return SurveyItemRequest.builder().itemName("  Sofa góc  ").quantity(1).isFragile(null)
                .disassemblyRequired(true).note("  Da thật  ").build();
    }

    @Test
    @DisplayName("addItem: lịch ASSIGNED của mình → lưu vào survey_items của lịch; tên, ghi chú trim; boolean null → false")
    void testAddItem_Success() {
        BookingSurvey s = givenSurveyForEditing(SurveyStatus.ASSIGNED, MOVER_ID);
        when(surveyItemRepository.saveAndFlush(any(SurveyItem.class))).thenAnswer(inv -> {
            SurveyItem item = inv.getArgument(0);
            item.setId(5);
            return item;
        });

        SurveyItemResponse result = service.addItem(SURVEY_ID, sofa(), MOVER_ID);

        ArgumentCaptor<SurveyItem> saved = ArgumentCaptor.forClass(SurveyItem.class);
        verify(surveyItemRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getSurvey()).isSameAs(s);
        assertThat(saved.getValue().getItemName()).isEqualTo("Sofa góc");
        assertThat(saved.getValue().getQuantity()).isEqualTo(1);
        assertThat(saved.getValue().getIsFragile()).isFalse();
        assertThat(saved.getValue().getDisassemblyRequired()).isTrue();
        assertThat(saved.getValue().getNote()).isEqualTo("Da thật");
        assertThat(result.getId()).isEqualTo(5);
        assertThat(result.getItemName()).isEqualTo("Sofa góc");
    }

    @Test
    @DisplayName("updateItem: món đồ của lịch → ghi đè các trường; deleteItem: xóa đúng món")
    void testUpdateAndDeleteItem() {
        BookingSurvey s = givenSurveyForEditing(SurveyStatus.ASSIGNED, MOVER_ID);
        SurveyItem existing = SurveyItem.builder().id(5).survey(s).itemName("Ghế").quantity(4).isFragile(true).build();
        SurveyItem other = SurveyItem.builder().id(6).survey(s).itemName("Bàn").quantity(1).build();
        when(surveyItemRepository.findByIdAndSurveyId(5, SURVEY_ID)).thenReturn(Optional.of(existing));
        when(surveyItemRepository.findByIdAndSurveyId(6, SURVEY_ID)).thenReturn(Optional.of(other));
        when(surveyItemRepository.saveAndFlush(existing)).thenReturn(existing);

        SurveyItemResponse updated = service.updateItem(SURVEY_ID, 5, sofa(), MOVER_ID);
        service.deleteItem(SURVEY_ID, 6, MOVER_ID);

        assertThat(existing.getItemName()).isEqualTo("Sofa góc");
        assertThat(existing.getQuantity()).isEqualTo(1);
        assertThat(existing.getIsFragile()).isFalse();
        assertThat(updated.getId()).isEqualTo(5);
        verify(surveyItemRepository).delete(other);
    }

    @Test
    @DisplayName("Sửa đồ khi lịch PENDING / SUBMITTED / CANCELLED → ERR_SURVEY_INVALID_STATUS, không đụng danh sách đồ")
    void testItems_InvalidStatus() {
        for (SurveyStatus status : new SurveyStatus[]{SurveyStatus.PENDING, SurveyStatus.SUBMITTED, SurveyStatus.CANCELLED}) {
            givenSurveyForEditing(status, MOVER_ID);

            assertError(() -> service.addItem(SURVEY_ID, sofa(), MOVER_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);
            assertError(() -> service.updateItem(SURVEY_ID, 5, sofa(), MOVER_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);
            assertError(() -> service.deleteItem(SURVEY_ID, 5, MOVER_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        verifyNoInteractions(surveyItemRepository);
    }

    @Test
    @DisplayName("Sửa đồ trên lịch của MOVER khác → ERR_SURVEY_FORBIDDEN")
    void testItems_NotOwner() {
        givenSurveyForEditing(SurveyStatus.ASSIGNED, OTHER_MOVER_ID);

        assertError(() -> service.updateItem(SURVEY_ID, 5, sofa(), MOVER_ID), ErrorCode.ERR_SURVEY_FORBIDDEN);
        verifyNoInteractions(surveyItemRepository);
    }

    @Test
    @DisplayName("Món đồ không thuộc lịch (của lịch khác / không tồn tại) → ERR_SURVEY_ITEM_NOT_FOUND")
    void testItems_ItemNotInSurvey() {
        givenSurveyForEditing(SurveyStatus.ASSIGNED, MOVER_ID);
        when(surveyItemRepository.findByIdAndSurveyId(999, SURVEY_ID)).thenReturn(Optional.empty());

        assertError(() -> service.updateItem(SURVEY_ID, 999, sofa(), MOVER_ID), ErrorCode.ERR_SURVEY_ITEM_NOT_FOUND);
        assertError(() -> service.deleteItem(SURVEY_ID, 999, MOVER_ID), ErrorCode.ERR_SURVEY_ITEM_NOT_FOUND);
        verify(surveyItemRepository, never()).delete(any());
    }

    // ---------- fail ----------

    private void givenResponseAfterFinish(BookingSurvey s) {
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(BookingSnapshot.builder().id(BOOKING_ID).build());
        when(bookingWorkflowService.getRoute(BOOKING_ID)).thenReturn(BookingRouteResponse.builder().build());
    }

    @Test
    @DisplayName("fail: đúng người → khóa lịch rồi gọi SurveyManagementService.fail với đúng tham số")
    void testFail_DelegatesWithLock() {
        BookingSurvey s = survey(SurveyStatus.ASSIGNED, MOVER_ID);
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(s));
        givenResponseAfterFinish(s);
        FailSurveyRequest request = FailSurveyRequest.builder().reason("Khách vắng nhà").build();

        service.fail(SURVEY_ID, request, MOVER_ID);

        verify(surveyManagementService).fail(SURVEY_ID, request, MOVER_ID);
        verify(bookingSurveyRepository, never()).findById(any());
    }

    @Test
    @DisplayName("fail: lịch của MOVER khác → ERR_SURVEY_FORBIDDEN, không gọi SurveyManagementService")
    void testFail_NotOwner() {
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(survey(SurveyStatus.ASSIGNED, OTHER_MOVER_ID)));

        assertError(() -> service.fail(SURVEY_ID, FailSurveyRequest.builder().reason("x").build(), MOVER_ID),
                ErrorCode.ERR_SURVEY_FORBIDDEN);
        verifyNoInteractions(surveyManagementService);
    }
}
