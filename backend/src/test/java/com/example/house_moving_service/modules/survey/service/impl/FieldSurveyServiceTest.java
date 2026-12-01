package com.example.house_moving_service.modules.survey.service.impl;

import org.mockito.ArgumentCaptor;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.modules.survey.util.SurveyAuditAction;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.RouteAccessInfo;
import com.example.house_moving_service.modules.booking.dto.response.BookingItemSnapshot;
import com.example.house_moving_service.modules.booking.dto.response.BookingRouteResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.quotation.dto.request.DraftItemSeed;
import com.example.house_moving_service.modules.quotation.service.QuotationDraftService;
import com.example.house_moving_service.modules.survey.config.SurveyClockConfig;
import com.example.house_moving_service.modules.survey.config.SurveyProperties;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.dto.request.CompleteSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.FailSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.LocationAccessRequest;
import com.example.house_moving_service.modules.survey.dto.request.RouteAccessRequest;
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

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.endsWith;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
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
    private QuotationDraftService quotationDraftService;
    @Mock
    private SurveyItemRepository surveyItemRepository;
    @Mock
    private SurveyManagementService surveyManagementService;
    @Mock
    private BookingAuditLogger bookingAuditLogger;

    private FieldSurveyServiceImpl service;
    private SurveyProperties surveyProperties;

    @BeforeEach
    void setUp() {
        surveyProperties = new SurveyProperties();
        service = new FieldSurveyServiceImpl(bookingSurveyRepository, bookingWorkflowService, quotationDraftService,
                surveyItemRepository, surveyManagementService, new SurveyMapper(), surveyProperties, bookingAuditLogger, CLOCK);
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
        verifyNoInteractions(quotationDraftService);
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

        verifyNoInteractions(bookingWorkflowService, quotationDraftService);
    }

    @Test
    @DisplayName("getMySurvey: không tồn tại → ERR_SURVEY_NOT_FOUND")
    void testGetMySurvey_NotFound() {
        when(bookingSurveyRepository.findById(99)).thenReturn(Optional.empty());

        assertError(() -> service.getMySurvey(99, MOVER_ID), ErrorCode.ERR_SURVEY_NOT_FOUND);
    }

    // ---------- start (bây giờ = 2026-11-02 09:00, cho phép sớm 60 phút) ----------

    private BookingSurvey givenConfirmedSurveyAt(LocalDate date, String slotStart, Long staffId) {
        BookingSurvey s = survey(SurveyStatus.ASSIGNED, staffId);
        s.setSurveyDate(date);
        s.setTimeSlot(SurveyTimeSlot.builder().id(1)
                .startTime(LocalTime.parse(slotStart)).endTime(LocalTime.parse(slotStart).plusHours(2)).build());
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(s));
        return s;
    }

    private void givenBookingStatus(BookingStatus status) {
        when(bookingWorkflowService.getSnapshot(BOOKING_ID))
                .thenReturn(BookingSnapshot.builder().id(BOOKING_ID).bookingCode("BK-0007").status(status).build());
    }

    // Phần dựng response sau khi bắt đầu: tuyến đường, đồ khách khai (để mở bản nháp báo giá)
    private void givenResponseData() {
        when(bookingWorkflowService.getRoute(BOOKING_ID)).thenReturn(BookingRouteResponse.builder().build());
        when(bookingWorkflowService.getItems(BOOKING_ID)).thenReturn(List.of(
                BookingItemSnapshot.builder().id(11).itemName("Tủ lạnh").quantity(1)
                        .estimatedVolumeM3(new BigDecimal("1.20")).isFragile(true).packingRequired(false)
                        .disassemblyRequired(false).note("Hàng Samsung").build()));
    }

    @Test
    @DisplayName("start: đúng người, đúng ngày → giữ ASSIGNED; đơn không đổi trạng thái; mở bản nháp với seed từ đồ khách khai")
    void testStart_Success() {
        BookingSurvey s = givenConfirmedSurveyAt(TODAY, "09:30", MOVER_ID);
        givenBookingStatus(BookingStatus.NEW_PENDING_SURVEY);
        givenResponseData();

        FieldSurveyResponse result = service.start(SURVEY_ID, MOVER_ID);

        assertThat(s.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        verify(bookingSurveyRepository).saveAndFlush(s);
        // Đơn không đổi trạng thái khi bắt đầu khảo sát
        verify(bookingWorkflowService, never()).changeStatus(any(), any(), any(), any(), any());
        verify(bookingWorkflowService, never()).transitionStatus(any(), any(), any(), any(), any());
        verify(quotationDraftService).openDraftForSurvey(BOOKING_ID, SURVEY_ID, MOVER_ID, List.of(new DraftItemSeed(
                11, "Tủ lạnh", 1, new BigDecimal("1.20"), true, false, false, "Hàng Samsung")));
        assertThat(result.getItems()).isEmpty();
    }

    @Test
    @DisplayName("start: sớm đúng 60 phút (khung 10:00) → được; sớm 61 phút (khung 10:01) → ERR_SURVEY_INVALID_DATE")
    void testStart_EarlyLimit() {
        BookingSurvey ok = givenConfirmedSurveyAt(TODAY, "10:00", MOVER_ID);
        givenBookingStatus(BookingStatus.NEW_PENDING_SURVEY);
        givenResponseData();
        service.start(SURVEY_ID, MOVER_ID);
        assertThat(ok.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);

        givenConfirmedSurveyAt(TODAY, "10:01", MOVER_ID);
        assertError(() -> service.start(SURVEY_ID, MOVER_ID), ErrorCode.ERR_SURVEY_INVALID_DATE);
    }

    @Test
    @DisplayName("start: cấu hình 0 phút → khung 09:30 lúc 09:00 bị coi là quá sớm")
    void testStart_ConfigZeroMinutes() {
        surveyProperties.setEarlyStartMinutes(0);
        givenConfirmedSurveyAt(TODAY, "09:30", MOVER_ID);
        givenBookingStatus(BookingStatus.NEW_PENDING_SURVEY);

        assertError(() -> service.start(SURVEY_ID, MOVER_ID), ErrorCode.ERR_SURVEY_INVALID_DATE);
    }

    @Test
    @DisplayName("start: bắt đầu muộn 2 tiếng (khung 07:00) → vẫn được")
    void testStart_LateAllowed() {
        BookingSurvey s = givenConfirmedSurveyAt(TODAY, "07:00", MOVER_ID);
        givenBookingStatus(BookingStatus.NEW_PENDING_SURVEY);
        givenResponseData();

        service.start(SURVEY_ID, MOVER_ID);

        assertThat(s.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
    }

    @Test
    @DisplayName("start: khác ngày khảo sát (hôm qua / ngày mai) → ERR_SURVEY_INVALID_DATE, không đổi gì")
    void testStart_WrongDay() {
        for (LocalDate day : List.of(TODAY.minusDays(1), TODAY.plusDays(1))) {
            BookingSurvey s = givenConfirmedSurveyAt(day, "08:00", MOVER_ID);
            givenBookingStatus(BookingStatus.NEW_PENDING_SURVEY);

            assertError(() -> service.start(SURVEY_ID, MOVER_ID), ErrorCode.ERR_SURVEY_INVALID_DATE);
            assertThat(s.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        }
        verify(quotationDraftService, never()).openDraftForSurvey(any(), any(), any(), anyList());
    }

    @Test
    @DisplayName("start: lịch của MOVER khác → ERR_SURVEY_FORBIDDEN")
    void testStart_NotOwner() {
        givenConfirmedSurveyAt(TODAY, "09:30", OTHER_MOVER_ID);

        assertError(() -> service.start(SURVEY_ID, MOVER_ID), ErrorCode.ERR_SURVEY_FORBIDDEN);
        verifyNoInteractions(bookingWorkflowService, quotationDraftService);
    }

    @Test
    @DisplayName("start: lịch PENDING / SUBMITTED → ERR_SURVEY_INVALID_STATUS")
    void testStart_InvalidStatus() {
        for (SurveyStatus status : new SurveyStatus[]{SurveyStatus.PENDING, SurveyStatus.SUBMITTED}) {
            BookingSurvey s = givenConfirmedSurveyAt(TODAY, "09:30", MOVER_ID);
            s.setStatus(status);

            assertError(() -> service.start(SURVEY_ID, MOVER_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        verifyNoInteractions(bookingWorkflowService, quotationDraftService);
    }

    @Test
    @DisplayName("start: đơn đã hủy → ERR_SURVEY_BOOKING_INVALID_STATUS")
    void testStart_BookingCancelled() {
        givenConfirmedSurveyAt(TODAY, "09:30", MOVER_ID);
        givenBookingStatus(BookingStatus.CANCELLED);

        assertError(() -> service.start(SURVEY_ID, MOVER_ID), ErrorCode.ERR_SURVEY_BOOKING_INVALID_STATUS);
    }

    @Test
    @DisplayName("start: mở bản nháp lỗi (vd. đã có báo giá được chấp nhận) → lỗi lan ra để transaction hoàn tác")
    void testStart_OpenDraftFails() {
        givenConfirmedSurveyAt(TODAY, "09:30", MOVER_ID);
        givenBookingStatus(BookingStatus.NEW_PENDING_SURVEY);
        when(bookingWorkflowService.getItems(BOOKING_ID)).thenReturn(List.of());
        doThrow(new AppException(ErrorCode.ERR_QUOTATION_ALREADY_ACCEPTED))
                .when(quotationDraftService).openDraftForSurvey(any(), any(), any(), anyList());

        assertError(() -> service.start(SURVEY_ID, MOVER_ID), ErrorCode.ERR_QUOTATION_ALREADY_ACCEPTED);
        verify(bookingWorkflowService, never()).getRoute(any());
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
        verifyNoInteractions(quotationDraftService);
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

    // ---------- updateRouteAccess (bây giờ = 2026-11-02 09:00) ----------

    private static final RouteAccessInfo OLD_PICKUP = new RouteAccessInfo(3, true, 20, null);
    private static final RouteAccessInfo OLD_DROPOFF = new RouteAccessInfo(1, false, 0, null);

    private static LocationAccessRequest access(int floor, boolean elevator, int walking, String extra) {
        return LocationAccessRequest.builder().floorNumber(floor).hasElevator(elevator)
                .walkingDistanceMeters(walking).extraNote(extra).build();
    }

    private static RouteAccessRequest routeRequest(LocationAccessRequest pickup, LocationAccessRequest dropoff) {
        return RouteAccessRequest.builder().pickup(pickup).dropoff(dropoff).build();
    }

    // Lịch IN_PROGRESS của mình + tuyến đường hiện tại; phần dựng response sau khi cập nhật để mock trả rỗng
    private BookingSurvey givenRouteEditing(RouteAccessInfo pickup, RouteAccessInfo dropoff) {
        BookingSurvey s = survey(SurveyStatus.ASSIGNED, MOVER_ID);
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(s));
        when(bookingWorkflowService.getRoute(BOOKING_ID))
                .thenReturn(BookingRouteResponse.builder().pickupAccess(pickup).dropoffAccess(dropoff).build());
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(BookingSnapshot.builder().id(BOOKING_ID).build());
        return s;
    }

    @Test
    @DisplayName("updateRouteAccess: đổi cả hai đầu → ghi xuống booking; nhật ký đơn ghi cũ → mới; extraNote được trim")
    void testUpdateRouteAccess_BothChanged() {
        BookingSurvey s = givenRouteEditing(OLD_PICKUP, OLD_DROPOFF);

        service.updateRouteAccess(SURVEY_ID, routeRequest(access(5, false, 50, "  Hẻm xe máy  "), access(2, true, 10, " ")), MOVER_ID);

        verify(bookingWorkflowService).updateRouteAccess(BOOKING_ID,
                new RouteAccessInfo(5, false, 50, "Hẻm xe máy"), new RouteAccessInfo(2, true, 10, null));
        verify(bookingAuditLogger).log(BOOKING_ID, MOVER_ID, SurveyAuditAction.SURVEY_ROUTE_UPDATED,
                "Lấy hàng: Tầng 3, có thang máy, hẻm 20m → Tầng 5, không thang máy, hẻm 50m (Hẻm xe máy); "
                        + "Giao hàng: Tầng 1, không thang máy, hẻm 0m → Tầng 2, có thang máy, hẻm 10m");
    }

    @Test
    @DisplayName("updateRouteAccess: chỉ đổi điểm lấy → điểm giao truyền null (giữ nguyên), nhật ký đơn ghi '(không đổi)'")
    void testUpdateRouteAccess_OnlyPickupChanged() {
        BookingSurvey s = givenRouteEditing(OLD_PICKUP, OLD_DROPOFF);

        service.updateRouteAccess(SURVEY_ID, routeRequest(access(4, true, 20, null), access(1, false, 0, null)), MOVER_ID);

        verify(bookingWorkflowService).updateRouteAccess(eq(BOOKING_ID), eq(new RouteAccessInfo(4, true, 20, null)), isNull());
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(MOVER_ID), eq(SurveyAuditAction.SURVEY_ROUTE_UPDATED),
                endsWith("; Giao hàng: (không đổi)"));
    }

    @Test
    @DisplayName("updateRouteAccess: giống hệt giá trị cũ → không ghi booking, không ghi nhật ký, không lưu")
    void testUpdateRouteAccess_NoChange() {
        BookingSurvey s = givenRouteEditing(OLD_PICKUP, OLD_DROPOFF);

        service.updateRouteAccess(SURVEY_ID, routeRequest(access(3, true, 20, null), access(1, false, 0, null)), MOVER_ID);

        verify(bookingWorkflowService, never()).updateRouteAccess(any(), any(), any());
        verify(bookingSurveyRepository, never()).saveAndFlush(any());
        verifyNoInteractions(bookingAuditLogger);
    }

    @Test
    @DisplayName("updateRouteAccess: ghi chú cũ khách gõ tự do / chưa có → nhật ký đơn giữ lại nguyên văn chữ cũ / ghi '(chưa có)'")
    void testUpdateRouteAccess_OldFreeTextAndEmpty() {
        RouteAccessInfo freeText = new RouteAccessInfo(0, false, 0, "Nhà trong hẻm sâu, gọi trước");
        BookingSurvey s = givenRouteEditing(freeText, RouteAccessInfo.EMPTY);

        service.updateRouteAccess(SURVEY_ID, routeRequest(access(2, false, 80, null), access(1, false, 0, null)), MOVER_ID);

        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(MOVER_ID), eq(SurveyAuditAction.SURVEY_ROUTE_UPDATED), eq(
                "Lấy hàng: Tầng 0, không thang máy, hẻm 0m (Nhà trong hẻm sâu, gọi trước) → Tầng 2, không thang máy, hẻm 80m; "
                        + "Giao hàng: (chưa có) → Tầng 1, không thang máy, hẻm 0m"));
    }

    @Test
    @DisplayName("updateRouteAccess: lịch không ASSIGNED → ERR_SURVEY_INVALID_STATUS; lịch người khác → ERR_SURVEY_FORBIDDEN")
    void testUpdateRouteAccess_InvalidStatusAndNotOwner() {
        RouteAccessRequest request = routeRequest(access(2, false, 0, null), access(1, false, 0, null));
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(survey(SurveyStatus.PENDING, MOVER_ID)));
        assertError(() -> service.updateRouteAccess(SURVEY_ID, request, MOVER_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);

        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(survey(SurveyStatus.ASSIGNED, OTHER_MOVER_ID)));
        assertError(() -> service.updateRouteAccess(SURVEY_ID, request, MOVER_ID), ErrorCode.ERR_SURVEY_FORBIDDEN);

        verifyNoInteractions(bookingWorkflowService);
    }

    // ---------- complete / fail (bây giờ = 2026-11-02 09:00) ----------

    // Lịch ASSIGNED của mình có itemCount món đồ trong survey_items
    private BookingSurvey givenInProgressWithItems(long itemCount) {
        BookingSurvey s = survey(SurveyStatus.ASSIGNED, MOVER_ID);
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(s));
        when(surveyItemRepository.countBySurveyId(SURVEY_ID)).thenReturn(itemCount);
        return s;
    }

    private void givenResponseAfterFinish(BookingSurvey s) {
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(BookingSnapshot.builder().id(BOOKING_ID).build());
        when(bookingWorkflowService.getRoute(BOOKING_ID)).thenReturn(BookingRouteResponse.builder().build());
    }

    @Test
    @DisplayName("complete: có đồ → SUBMITTED + nhật ký đơn SURVEY_SUBMITTED kèm nhận xét; booking không đổi trạng thái")
    void testComplete_Success() {
        BookingSurvey s = givenInProgressWithItems(3);
        givenResponseAfterFinish(s);

        FieldSurveyResponse result = service.complete(SURVEY_ID,
                CompleteSurveyRequest.builder().resultNote("  Cầu thang hẹp, phải tháo cửa tủ lạnh  ").build(), MOVER_ID);

        assertThat(s.getStatus()).isEqualTo(SurveyStatus.SUBMITTED);
        verify(bookingAuditLogger).log(BOOKING_ID, MOVER_ID, SurveyAuditAction.SURVEY_SUBMITTED,
                "Lịch #40: Cầu thang hẹp, phải tháo cửa tủ lạnh");
        assertThat(result.getStatus()).isEqualTo(SurveyStatus.SUBMITTED);
        verify(bookingSurveyRepository).saveAndFlush(s);
        verify(bookingWorkflowService, never()).changeStatus(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("complete: không gửi body / nhận xét rỗng → vẫn hoàn tất, nhật ký đơn chỉ ghi số lịch")
    void testComplete_NoNote() {
        BookingSurvey s = givenInProgressWithItems(1);
        givenResponseAfterFinish(s);

        service.complete(SURVEY_ID, null, MOVER_ID);

        assertThat(s.getStatus()).isEqualTo(SurveyStatus.SUBMITTED);
        verify(bookingAuditLogger).log(BOOKING_ID, MOVER_ID, SurveyAuditAction.SURVEY_SUBMITTED, "Lịch #40");
    }

    @Test
    @DisplayName("complete: chưa có món đồ nào → ERR_SURVEY_RESULT_INCOMPLETE, lịch giữ ASSIGNED")
    void testComplete_NoItems() {
        BookingSurvey s = givenInProgressWithItems(0);

        assertError(() -> service.complete(SURVEY_ID, null, MOVER_ID), ErrorCode.ERR_SURVEY_RESULT_INCOMPLETE);
        assertThat(s.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
        verifyNoInteractions(bookingAuditLogger);
        verify(bookingSurveyRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("complete: lịch PENDING (chưa phân) → ERR_SURVEY_INVALID_STATUS; lịch người khác → ERR_SURVEY_FORBIDDEN")
    void testComplete_InvalidStatusAndNotOwner() {
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(survey(SurveyStatus.PENDING, MOVER_ID)));
        assertError(() -> service.complete(SURVEY_ID, null, MOVER_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);

        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(survey(SurveyStatus.ASSIGNED, OTHER_MOVER_ID)));
        assertError(() -> service.complete(SURVEY_ID, null, MOVER_ID), ErrorCode.ERR_SURVEY_FORBIDDEN);

        verifyNoInteractions(quotationDraftService);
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
